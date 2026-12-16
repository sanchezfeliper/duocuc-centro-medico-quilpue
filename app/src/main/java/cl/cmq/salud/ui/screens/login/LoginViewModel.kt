package cl.cmq.salud.ui.screens.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.cmq.salud.di.AppContainer
import cl.cmq.salud.data.remote.AuthLoginResult
import cl.cmq.salud.data.remote.RetrofitAuthRemoteDataSource
import cl.cmq.salud.data.remote.LocalAccountSyncDto
import cl.cmq.salud.domain.session.SesionActual
import cl.cmq.salud.domain.validation.CatalogoCuentasDemo
import cl.cmq.salud.domain.validation.ValidadorRut
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Autenticación simulada del MVP (supuesto S-01).
 *
 * En vez de marcar la sesión como abierta sin más, resuelve las credenciales
 * contra [CatalogoCuentasDemo] (cuentas ficticias, RN-03) y, si coinciden,
 * deja la sesión en [AppContainer] para que el resto de la app sepa quién
 * entró y con qué perfil.
 *
 * Las dependencias se inyectan por constructor para poder probar el flujo sin
 * tocar el singleton global.
 */
class LoginViewModel(
    private val catalogo: CatalogoCuentasDemo = CatalogoCuentasDemo,
    private val abrirSesion: (SesionActual) -> Unit = AppContainer::iniciarSesion,
    private val remoteAuth: RetrofitAuthRemoteDataSource? = AppContainer.authRemoteOrNull,
    private val guardarToken: (String?) -> Unit = AppContainer::setApiAccessToken
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onRutChange(value: String) {
        _uiState.update { it.copy(rut = value, errorMessage = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun onLocalNetworkPermissionDenied() {
        _uiState.update {
            it.copy(
                isAuthenticating = false,
                errorMessage = "Permite el acceso a la red local para conectarte al backend de desarrollo."
            )
        }
    }

    fun login() {
        val state = _uiState.value
        if (state.rut.isBlank() || state.password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Ingrese RUT y contraseña") }
            return
        }
        // Meta 5: la regla de formato vive en el dominio compartido.
        // Solo formato: la autenticación es simulada (S-01) y la identidad
        // real vendrá del backend, por eso aqui no se exige dígito verificador.
        if (!ValidadorRut.esFormatoValido(state.rut)) {
            _uiState.update { it.copy(errorMessage = "Formato de RUT inválido (ej: 18.765.432-7)") }
            return
        }
        _uiState.update { it.copy(isAuthenticating = true, errorMessage = null) }
        viewModelScope.launch {
            if (remoteAuth != null) {
                when (val result = remoteAuth.login(state.rut, state.password)) {
                    is AuthLoginResult.Success -> {
                        val perfil = runCatching { cl.cmq.salud.domain.model.Perfil.valueOf(result.session.profile) }.getOrNull()
                        if (perfil == null) {
                            guardarToken(null)
                            _uiState.update { it.copy(isAuthenticating = false, errorMessage = "El servidor devolvió un perfil desconocido.") }
                            return@launch
                        }
                        guardarToken(result.session.accessToken)
                        if (perfil == cl.cmq.salud.domain.model.Perfil.SYS) {
                            sincronizarCuentasAlIniciar(result.session.accessToken)
                        }
                        val sesion = SesionActual(
                            rut = result.session.rut,
                            nombreCompleto = result.session.fullName,
                            perfil = perfil,
                            correoInstitucional = result.session.email,
                            centroAsignado = result.session.assignedCenter
                        )
                        abrirSesion(sesion)
                        _uiState.update { it.copy(isAuthenticating = false, isAuthenticated = true) }
                    }
                    AuthLoginResult.Rejected -> _uiState.update {
                        it.copy(isAuthenticating = false, errorMessage = "Credenciales incorrectas. Verifica tu RUT y contraseña.")
                    }
                    AuthLoginResult.TransportFailure -> _uiState.update {
                        it.copy(isAuthenticating = false, errorMessage = "No se pudo conectar con el servidor de autenticación.")
                    }
                    AuthLoginResult.InvalidResponse -> _uiState.update {
                        it.copy(isAuthenticating = false, errorMessage = "El servidor devolvió una respuesta de inicio de sesión inválida.")
                    }
                }
                return@launch
            }
            if (AppContainer.cuentaRepository.accesoBloqueado()) {
                _uiState.update {
                    it.copy(isAuthenticating = false, errorMessage = "Acceso bloqueado temporalmente por seguridad. Inténtalo en unos minutos.")
                }
                return@launch
            }
            delay(800) // Simulación de autenticación (datos ficticios)
            val sesion = AppContainer.cuentaRepository.autenticar(
                state.rut,
                state.password,
                catalogo::resolver
            )
            if (sesion == null) {
                val bloqueado = AppContainer.cuentaRepository.registrarFalloAcceso()
                runCatching {
                    AppContainer.documentRepository.registrarAuditoria(
                        actorRut = state.rut.trim(),
                        accion = "LOGIN_FALLIDO",
                        recurso = "SESION",
                        detalle = "Intento fallido de inicio de sesión"
                    )
                }
                // Formato correcto pero sin cuenta que coincida: no se abre sesión.
                _uiState.update {
                    it.copy(
                        isAuthenticating = false,
                        errorMessage = if (bloqueado) {
                            "Se alcanzaron 5 intentos fallidos. El acceso queda bloqueado por 5 minutos."
                        } else {
                            "Credenciales incorrectas. Verifica tu RUT y contraseña."
                        }
                    )
                }
                return@launch
            }
            AppContainer.cuentaRepository.limpiarFallosAcceso()
            AppContainer.documentRepository.registrarAuditoria(
                actorRut = sesion.rut,
                accion = "LOGIN",
                recurso = "SESION",
                detalle = "Inicio de sesión"
            )
            abrirSesion(sesion)
            _uiState.update {
                it.copy(isAuthenticating = false, isAuthenticated = true)
            }
        }
    }

    private suspend fun sincronizarCuentasAlIniciar(accessToken: String) {
        val remote = AppContainer.accountSyncRemoteOrNull ?: return
        // AppContainer inicia esta semilla en segundo plano. Esperar aquí evita
        // enviar un lote vacío o incompleto durante el primer login SYS.
        AppContainer.cuentaRepository.sembrarCuentasDemo()
        val cuentas = AppContainer.cuentaRepository.listar().map { cuenta ->
            LocalAccountSyncDto(
                rut = cuenta.rut,
                fullName = cuenta.nombreCompleto,
                email = cuenta.correo,
                profile = cuenta.perfil,
                assignedCenter = cuenta.centroAsignado,
                contractType = cuenta.tipoContrato,
                passwordHash = cuenta.passwordHash,
                passwordSalt = cuenta.passwordSalt,
                active = cuenta.activa
            )
        }
        remote.synchronize(accessToken, cuentas)
    }
}

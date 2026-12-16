package cl.cmq.salud.ui.screens.cuentas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.cmq.salud.data.CuentaRepository
import cl.cmq.salud.data.DocumentRepository
import cl.cmq.salud.data.room.entities.CuentaEntity
import cl.cmq.salud.data.remote.AccountSyncResult
import cl.cmq.salud.data.remote.LocalAccountSyncDto
import cl.cmq.salud.data.remote.RetrofitAccountSyncRemoteDataSource
import cl.cmq.salud.di.AppContainer
import cl.cmq.salud.domain.model.Perfil
import cl.cmq.salud.domain.session.SesionActual
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch

data class CuentasUiState(
    val cuentas: List<CuentaEntity> = emptyList(),
    val rut: String = "",
    val nombre: String = "",
    val correo: String = "",
    val centro: String = "",
    val password: String = "",
    val perfil: Perfil = Perfil.FUN,
    val contrato: String = "Plazo fijo",
    val cuentaEditadaRut: String? = null,
    val error: String? = null,
    val mensaje: String? = null,
    val cargando: Boolean = true,
    val permitido: Boolean = false,
    val sincronizando: Boolean = false
)

class CuentasViewModel(
    private val cuentasRepo: CuentaRepository = AppContainer.cuentaRepository,
    private val repo: DocumentRepository = AppContainer.documentRepository,
    private val sesion: SesionActual? = AppContainer.sesionActual.value,
    private val accountSyncRemote: RetrofitAccountSyncRemoteDataSource? = AppContainer.accountSyncRemoteOrNull,
    private val apiToken: () -> String? = { AppContainer.apiAccessToken() }
) : ViewModel() {
    private val _uiState = MutableStateFlow(CuentasUiState(permitido = sesion?.perfil == Perfil.SYS))
    val uiState: StateFlow<CuentasUiState> = _uiState.asStateFlow()
    private val sincronizacionMutex = Mutex()

    init {
        cargar()
        sincronizar()
    }

    fun editar(campo: String, valor: String) {
        _uiState.value = when (campo) {
            "rut" -> _uiState.value.copy(rut = valor, error = null)
            "nombre" -> _uiState.value.copy(nombre = valor, error = null)
            "correo" -> _uiState.value.copy(correo = valor, error = null)
            "centro" -> _uiState.value.copy(centro = valor, error = null)
            "password" -> _uiState.value.copy(password = valor, error = null)
            else -> _uiState.value
        }
    }

    fun elegirPerfil(perfil: Perfil) { _uiState.value = _uiState.value.copy(perfil = perfil) }
    fun elegirContrato(contrato: String) { _uiState.value = _uiState.value.copy(contrato = contrato) }

    fun editarCuenta(cuenta: CuentaEntity) {
        _uiState.value = _uiState.value.copy(
            rut = cuenta.rut, nombre = cuenta.nombreCompleto, correo = cuenta.correo,
            centro = cuenta.centroAsignado.orEmpty(), perfil = runCatching { Perfil.valueOf(cuenta.perfil) }.getOrDefault(Perfil.FUN),
            contrato = cuenta.tipoContrato, cuentaEditadaRut = cuenta.rut, error = null, mensaje = null
        )
    }

    fun cancelarEdicion() { _uiState.value = CuentasUiState(cuentas = _uiState.value.cuentas, cargando = false, permitido = true) }

    fun cargar() {
        if (sesion?.perfil != Perfil.SYS) {
            _uiState.value = _uiState.value.copy(cargando = false, permitido = false)
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(cuentas = cuentasRepo.listar(), cargando = false)
        }
    }

    fun crear() {
        val state = _uiState.value
        val actor = sesion ?: return
        if (actor.perfil != Perfil.SYS) return
        viewModelScope.launch {
            val error = cuentasRepo.crear(
                actor = actor.perfil,
                rut = state.rut,
                nombre = state.nombre,
                correo = state.correo,
                perfil = state.perfil,
                centro = state.centro,
                tipoContrato = state.contrato,
                password = state.password
            )
            if (error != null) {
                _uiState.value = _uiState.value.copy(error = error, mensaje = null)
            } else {
                repo.asegurarFuncionario(state.rut, state.nombre, state.centro, state.contrato, state.correo)
                repo.registrarAuditoria(actor.rut, "CREACION_CUENTA", "CUENTA", detalle = "Cuenta creada para ${state.rut}")
                _uiState.value = _uiState.value.copy(
                    rut = "", nombre = "", correo = "", centro = "", password = "",
                    error = null, mensaje = "Cuenta creada.", cuentas = cuentasRepo.listar()
                )
                sincronizar()
            }
        }
    }

    fun guardarAsignacion() {
        val actor = sesion ?: return
        val state = _uiState.value
        val rut = state.cuentaEditadaRut ?: return
        viewModelScope.launch {
            val error = cuentasRepo.actualizarAsignacion(actor.perfil, rut, state.nombre, state.correo, state.perfil, state.centro, state.contrato)
            if (error == null) {
                val funcionario = repo.asegurarFuncionario(rut, state.nombre, state.centro, state.contrato, state.correo)
                repo.actualizarFuncionario(
                    funcionario.copy(
                        nombreCompleto = state.nombre.trim(),
                        centroSalud = state.centro.trim().ifBlank { funcionario.centroSalud },
                        tipoContrato = state.contrato
                    ),
                    actor.rut
                )
                repo.registrarAuditoria(actor.rut, "ACTUALIZACION_PERMISOS", "CUENTA", detalle = "$rut: ${state.perfil} / ${state.centro}")
            }
            _uiState.value = _uiState.value.copy(
                error = error, mensaje = if (error == null) "Perfil y ámbito actualizados." else null,
                cuentaEditadaRut = if (error == null) null else rut,
                cuentas = cuentasRepo.listar()
            )
            if (error == null) sincronizar()
        }
    }

    fun cambiarEstado(cuenta: CuentaEntity) {
        val actor = sesion ?: return
        if (cuenta.rut == actor.rut) {
            _uiState.value = _uiState.value.copy(error = "No puedes desactivar la cuenta con la que iniciaste sesión.")
            return
        }
        viewModelScope.launch {
            val activa = !cuenta.activa
            if (cuentasRepo.cambiarEstado(actor.perfil, cuenta.rut, activa)) {
                repo.registrarAuditoria(actor.rut, if (activa) "ACTIVACION_CUENTA" else "DESACTIVACION_CUENTA", "CUENTA", detalle = cuenta.rut)
                _uiState.value = _uiState.value.copy(
                    cuentas = cuentasRepo.listar(),
                    error = null,
                    mensaje = if (activa) "Cuenta activada." else "Cuenta desactivada."
                )
                sincronizar()
            }
        }
    }

    fun sincronizar() {
        if (sesion?.perfil != Perfil.SYS) return
        val remote = accountSyncRemote
        val token = apiToken()?.takeIf(String::isNotBlank)
        if (remote == null) {
            _uiState.value = _uiState.value.copy(error = "La URL HTTPS del backend no está configurada.", mensaje = null)
            return
        }
        if (token == null) {
            _uiState.value = _uiState.value.copy(error = "Inicia sesión con una cuenta SYS del backend para sincronizar.", mensaje = null)
            return
        }
        viewModelScope.launch {
            sincronizacionMutex.withLock {
                _uiState.value = _uiState.value.copy(sincronizando = true, error = null)
                // Garantiza que las cuentas demo ya estén en Room antes de armar el lote.
                cuentasRepo.sembrarCuentasDemo()
                val cuentas = cuentasRepo.listar()
                val carga = cuentas.map { cuenta ->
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
                val result = remote.synchronize(token, carga)
                val current = _uiState.value
                _uiState.value = when (result) {
                    is AccountSyncResult.Success -> {
                        val summary = result.result
                        current.copy(
                            cuentas = cuentasRepo.listar(),
                            mensaje = "Sincronización automática lista: ${summary.totalReceived} cuentas; ${summary.created} nuevas y ${summary.updated} permisos/datos actualizados.",
                            error = null,
                            sincronizando = false
                        )
                    }
                    is AccountSyncResult.HttpFailure -> current.copy(
                        error = when (result.code) {
                            401 -> "La sesión del backend venció. Vuelve a iniciar sesión en la app."
                            403 -> "El servidor solo permite sincronizar a SYS."
                            else -> "El backend rechazó la sincronización (HTTP ${result.code})."
                        }, mensaje = null, sincronizando = false
                    )
                    AccountSyncResult.TransportFailure -> current.copy(
                        error = "No se pudo conectar con el backend. Revisa la URL y la conexión.", mensaje = null, sincronizando = false
                    )
                    AccountSyncResult.InvalidResponse -> current.copy(
                        error = "El backend devolvió una respuesta de sincronización inválida.", mensaje = null, sincronizando = false
                    )
                }
            }
        }
    }
}

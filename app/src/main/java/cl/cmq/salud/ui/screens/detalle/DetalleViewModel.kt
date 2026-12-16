// ui/screens/detalle/DetalleViewModel.kt
package cl.cmq.salud.ui.screens.detalle

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cl.cmq.salud.data.DocumentRepository
import cl.cmq.salud.di.AppContainer
import cl.cmq.salud.data.remote.RemoteResult
import cl.cmq.salud.domain.model.Perfil
import cl.cmq.salud.domain.model.Documento
import cl.cmq.salud.domain.permissions.PermisosPorPerfil
import cl.cmq.salud.domain.session.SesionActual
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Meta 6: ViewModel del destino P04 Detalle. Recibe el ID del documento
 * como argumento de navegacion y resuelve el dato contra la fuente unica
 * (DocumentRepository), no via objetos transportados entre pantallas.
 *
 * Separacion de perfiles: la sesion determina si el perfil puede editar o
 * eliminar ESTE documento (RF-07 / minimo privilegio). Los permisos se
 * calculan al cargar el documento y se vuelven a exigir antes de cada accion
 * (defensa en profundidad: ocultar el boton no basta).
 */
class DetalleViewModel(
    private val repo: DocumentRepository,
    private val idDocumento: Int,
    private val sesion: SesionActual? = AppContainer.sesionActual.value
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetalleUiState())
    val uiState: StateFlow<DetalleUiState> = _uiState.asStateFlow()

    init {
        cargarDetalle()
    }

    fun cargarDetalle() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            val documento = repo.buscarPorId(idDocumento)
            if (documento == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = "No se encontró el documento #$idDocumento. Puede haber sido eliminado o el vínculo es inválido."
                    )
                }
            } else if (!puedeVer(documento)) {
                sesion?.let {
                    repo.registrarAuditoria(
                        actorRut = it.rut,
                        accion = "ACCESO_DENEGADO",
                        recurso = "DOCUMENTO",
                        idDocumento = idDocumento,
                        detalle = "Intento de acceso fuera del alcance del perfil"
                    )
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = "Tu perfil no tiene acceso a este expediente o documento."
                    )
                }
            } else {
                var documentoVisible = documento
                if (documento.idRemoto != null && AppContainer.documentoApiRemoteOrNull != null) {
                    val token = AppContainer.apiAccessToken()
                    if (token.isNullOrBlank()) {
                        _uiState.update { it.copy(isLoading = false, error = "Inicia sesión en el backend para descargar este archivo.") }
                        return@launch
                    }
                    when (val resultado = AppContainer.documentoApiRemoteOrNull!!.descargar(token, documento.idRemoto)) {
                        is RemoteResult.Success -> {
                            val ruta = runCatching {
                                withContext(Dispatchers.IO) {
                                    AppContainer.almacenFotos.guardarDescargaRemota(documento.idRemoto, documento.nombreArchivo, resultado.value)
                                }
                            }.getOrNull()
                            if (ruta == null) {
                                _uiState.update { it.copy(isLoading = false, error = "No se pudo guardar el archivo descargado.") }
                                return@launch
                            }
                            documentoVisible = documento.copy(rutaLocal = ruta)
                            repo.actualizarDocumento(documentoVisible, actorRut = sesion?.rut ?: "Sistema")
                        }
                        is RemoteResult.HttpFailure -> {
                            _uiState.update {
                                it.copy(isLoading = false, error = when (resultado.statusCode) {
                                    401 -> "La sesión del backend venció. Vuelve a iniciar sesión."
                                    403 -> "El backend denegó la descarga para este perfil o centro."
                                    else -> "El backend rechazó la descarga (HTTP ${resultado.statusCode})."
                                })
                            }
                            return@launch
                        }
                        RemoteResult.TransportFailure -> {
                            _uiState.update { it.copy(isLoading = false, error = "No se pudo conectar al backend para descargar el archivo.") }
                            return@launch
                        }
                        RemoteResult.InvalidResponse, RemoteResult.ContractUnavailable -> {
                            _uiState.update { it.copy(isLoading = false, error = "La respuesta de descarga del backend no es válida.") }
                            return@launch
                        }
                    }
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        documento = documentoVisible,
                        puedeVer = true,
                        puedeEditar = (sesion?.perfil == Perfil.ADM || sesion?.perfil == Perfil.RRHH) &&
                            puedeEditar(documento),
                        puedeEnviarCorreccion = sesion?.perfil == Perfil.FUN && puedeEditar(documento),
                        puedeEliminar = puedeEliminar(documento)
                    )
                }
                sesion?.let { actual ->
                    val excepcional = actual.perfil in setOf(Perfil.TIC, Perfil.SUP)
                    repo.registrarAuditoria(
                        actorRut = actual.rut,
                        accion = if (excepcional) "ACCESO_EXCEPCIONAL_DOCUMENTO" else "CONSULTA_DOCUMENTO",
                        recurso = "DOCUMENTO",
                        idDocumento = idDocumento,
                        detalle = if (excepcional) "Consulta autorizada temporalmente" else "Visualización del documento"
                    )
                }
            }
        }
    }

    private suspend fun puedeVer(documento: Documento): Boolean {
        val actual = sesion ?: return false
        val centroDocumento = repo.buscarFuncionario(documento.rutFuncionario)?.centroSalud
        val accesoExcepcional = actual.perfil in setOf(Perfil.TIC, Perfil.SUP) &&
            AppContainer.seguridadRepository.tieneAcceso(actual.rut, documento.idDocumento)
        return PermisosPorPerfil.puedeVerDocumento(
            perfil = actual.perfil,
            rutDocumento = documento.rutFuncionario,
            rutSesion = actual.rut,
            centroDocumento = centroDocumento,
            centroSesion = actual.centroAsignado,
            categoria = "${documento.categoriaDocumento.orEmpty()} ${documento.nombreArchivo}",
            accesoExcepcionalAutorizado = accesoExcepcional
        )
    }

    /** ¿El perfil activo puede modificar este documento, segun su estado y dueno? (RF-07) */
    private fun puedeEditar(documento: Documento): Boolean {
        val s = sesion ?: return false
        return PermisosPorPerfil.puedeEditarDocumento(
            perfil = s.perfil,
            estado = documento.estado,
            rutDocumento = documento.rutFuncionario,
            rutSesion = s.rut
        )
    }

    private fun puedeEliminar(documento: Documento): Boolean {
        val s = sesion ?: return false
        return PermisosPorPerfil.puedeEliminarDocumento(
            perfil = s.perfil,
            estado = documento.estado,
            rutDocumento = documento.rutFuncionario,
            rutSesion = s.rut
        )
    }

    // ------------------------------------------------------------------
    // Semana 10: eliminar el documento (operación D del CRUD).
    // Flujo de dos pasos: abrir el diálogo de confirmación y, solo si el usuario
    // confirma, borrar en el almacenamiento local y marcar el estado de éxito.
    // ------------------------------------------------------------------

    fun abrirConfirmacionEliminar() {
        // Defensa en profundidad (RF-07): aunque la View oculte el boton, el
        // ViewModel revalida el permiso sobre el documento cargado antes de
        // habilitar el dialogo de borrado.
        val documento = _uiState.value.documento
        if (documento == null || !puedeEliminar(documento)) {
            _uiState.update {
                it.copy(
                    errorEliminar = "Tu perfil no tiene permiso para eliminar este documento."
                )
            }
            return
        }
        _uiState.update { it.copy(showConfirmarEliminar = true, errorEliminar = null) }
    }

    fun cancelarEliminar() {
        _uiState.update { it.copy(showConfirmarEliminar = false, errorEliminar = null) }
    }

    fun eliminarDocumento() {
        _uiState.update { it.copy(showConfirmarEliminar = false) }
        viewModelScope.launch {
            // Revalida el permiso contra el estado vigente en el repositorio:
            // entre abrir el dialogo y confirmar, otro perfil pudo cambiar el
            // estado del documento (p. ej. aprobarlo) y retirar el permiso.
            val actual = repo.buscarPorId(idDocumento)
            if (actual == null) {
                _uiState.update {
                    it.copy(
                        errorEliminar = "No se pudo eliminar el documento #$idDocumento: ya no existe en el almacenamiento local."
                    )
                }
                return@launch
            }
            if (!puedeEliminar(actual)) {
                _uiState.update {
                    it.copy(
                        errorEliminar = "Tu perfil no tiene permiso para eliminar este documento: " +
                            "solo se pueden retirar los propios y mientras sigan pendientes."
                    )
                }
                return@launch
            }
            val borrado = repo.eliminarDocumento(idDocumento, actorRut = sesion?.rut ?: "Sistema")
            if (borrado) {
                _uiState.update { it.copy(documentoEliminado = true) }
            } else {
                _uiState.update {
                    it.copy(
                        errorEliminar = "No se pudo eliminar el documento #$idDocumento: ya no existe en el almacenamiento local."
                    )
                }
            }
        }
    }

    /** Factory para crear el ViewModel con el argumento de navegacion (sin Hilt aun). */
    companion object {
        fun factory(
            idDocumento: Int,
            repo: DocumentRepository = AppContainer.documentRepository,
            sesion: SesionActual? = AppContainer.sesionActual.value
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    DetalleViewModel(repo, idDocumento, sesion) as T
            }
    }
}

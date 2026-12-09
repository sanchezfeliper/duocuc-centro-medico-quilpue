package cl.cmq.salud.ui.screens.solicitudes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.cmq.salud.data.SolicitudCambioRepository
import cl.cmq.salud.data.DocumentRepository
import cl.cmq.salud.data.room.entities.SolicitudCambioEntity
import cl.cmq.salud.di.AppContainer
import cl.cmq.salud.domain.model.Perfil
import cl.cmq.salud.domain.session.SesionActual
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SolicitudesUiState(
    val propias: List<SolicitudCambioEntity> = emptyList(),
    val historial: List<SolicitudCambioEntity> = emptyList(),
    val pendientes: List<SolicitudCambioEntity> = emptyList(),
    val campo: String = "CARGO",
    val valor: String = "",
    val motivo: String = "",
    val correoContacto: String = "",
    val motivoDecision: String = "",
    val error: String? = null,
    val mensaje: String? = null,
    val permitido: Boolean = false
)

class SolicitudesViewModel(
    private val solicitudes: SolicitudCambioRepository = AppContainer.solicitudCambioRepository,
    private val documentos: DocumentRepository = AppContainer.documentRepository,
    private val sesion: SesionActual? = AppContainer.sesionActual.value
) : ViewModel() {
    private val _uiState = MutableStateFlow(SolicitudesUiState(permitido = sesion != null))
    val uiState: StateFlow<SolicitudesUiState> = _uiState.asStateFlow()

    init { cargar() }

    fun editar(campo: String, valor: String) {
        _uiState.value = when (campo) {
            "valor" -> _uiState.value.copy(valor = valor, error = null)
            "motivo" -> _uiState.value.copy(motivo = valor, error = null)
            "correo" -> _uiState.value.copy(correoContacto = valor, error = null)
            "decision" -> _uiState.value.copy(motivoDecision = valor, error = null)
            else -> _uiState.value
        }
    }

    fun elegirCampo(campo: String) { _uiState.value = _uiState.value.copy(campo = campo) }

    fun cargar() {
        val actual = sesion ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                propias = solicitudes.propias(actual.rut),
                pendientes = solicitudes.pendientes(actual.perfil),
                historial = solicitudes.historial(actual.perfil, actual.rut),
                correoContacto = documentos.buscarFuncionario(actual.rut)?.correo.orEmpty()
            )
        }
    }

    fun solicitar() {
        val actual = sesion ?: return
        val state = _uiState.value
        viewModelScope.launch {
            val persona = documentos.asegurarFuncionario(
                actual.rut, actual.nombreCompleto, actual.centroAsignado, correo = actual.correoInstitucional
            )
            val anterior = when (state.campo) {
                "NOMBRE" -> persona?.nombreCompleto
                "CARGO" -> persona?.cargo
                "CENTRO" -> persona?.centroSalud
                "CONTRATO" -> persona?.tipoContrato
                else -> persona?.situacionContractual
            }
            val error = solicitudes.solicitar(actual.rut, actual.rut, state.campo, anterior, state.valor, state.motivo)
            _uiState.value = _uiState.value.copy(
                error = error,
                mensaje = if (error == null) "Solicitud enviada a Recursos Humanos." else null,
                valor = if (error == null) "" else state.valor,
                motivo = if (error == null) "" else state.motivo,
                propias = solicitudes.propias(actual.rut),
                historial = solicitudes.historial(actual.perfil, actual.rut)
            )
        }
    }

    /** RF-16: el correo de contacto sí se guarda inmediatamente y queda auditado. */
    fun guardarContacto() {
        val actual = sesion ?: return
        val correo = _uiState.value.correoContacto.trim()
        if (!correo.matches(Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$"))) {
            _uiState.value = _uiState.value.copy(error = "Ingresa un correo de contacto válido.")
            return
        }
        viewModelScope.launch {
            val ok = documentos.actualizarCorreoContacto(
                rut = actual.rut,
                nombre = actual.nombreCompleto,
                centro = actual.centroAsignado,
                correo = correo,
                actorRut = actual.rut
            )
            if (ok) {
                _uiState.value = _uiState.value.copy(error = null, mensaje = "Correo de contacto actualizado.")
            } else _uiState.value = _uiState.value.copy(error = "No se pudo guardar el correo.")
        }
    }

    fun decidir(solicitud: SolicitudCambioEntity, aprobar: Boolean) {
        val actual = sesion ?: return
        if (actual.perfil != Perfil.RRHH) return
        viewModelScope.launch {
            val error = solicitudes.decidir(solicitud, actual.perfil, actual.rut, aprobar, _uiState.value.motivoDecision)
            _uiState.value = _uiState.value.copy(
                error = error,
                mensaje = if (error == null) "Decisión registrada y notificada." else null,
                motivoDecision = if (error == null) "" else _uiState.value.motivoDecision,
                propias = solicitudes.propias(actual.rut),
                pendientes = solicitudes.pendientes(actual.perfil),
                historial = solicitudes.historial(actual.perfil, actual.rut)
            )
        }
    }
}

package cl.cmq.salud.ui.screens.seguridad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.cmq.salud.data.SeguridadRepository
import cl.cmq.salud.data.room.entities.AccesoExcepcionalEntity
import cl.cmq.salud.data.room.entities.IncidenteEntity
import cl.cmq.salud.di.AppContainer
import cl.cmq.salud.domain.model.Perfil
import cl.cmq.salud.domain.session.SesionActual
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SeguridadUiState(
    val solicitudes: List<AccesoExcepcionalEntity> = emptyList(),
    val incidentes: List<IncidenteEntity> = emptyList(),
    val idDocumento: String = "",
    val justificacion: String = "",
    val categoria: String = SeguridadRepository.CATEGORIAS.first(),
    val severidad: String = SeguridadRepository.SEVERIDADES[1],
    val descripcionIncidente: String = "",
    val notaDecision: String = "",
    val error: String? = null,
    val mensaje: String? = null,
    val cargando: Boolean = true
)

class SeguridadViewModel(
    private val repo: SeguridadRepository = AppContainer.seguridadRepository,
    private val sesion: SesionActual? = AppContainer.sesionActual.value
) : ViewModel() {
    private val _uiState = MutableStateFlow(SeguridadUiState())
    val uiState: StateFlow<SeguridadUiState> = _uiState.asStateFlow()
    val perfil get() = sesion?.perfil
    val rut get() = sesion?.rut.orEmpty()

    init { cargar() }

    fun editar(campo: String, valor: String) {
        _uiState.value = when (campo) {
            "documento" -> _uiState.value.copy(idDocumento = valor.filter(Char::isDigit).take(9), error = null)
            "justificacion" -> _uiState.value.copy(justificacion = valor, error = null)
            "categoria" -> _uiState.value.copy(categoria = valor)
            "severidad" -> _uiState.value.copy(severidad = valor)
            "descripcion" -> _uiState.value.copy(descripcionIncidente = valor, error = null)
            "nota" -> _uiState.value.copy(notaDecision = valor, error = null)
            else -> _uiState.value
        }
    }

    fun cargar() = viewModelScope.launch {
        val actual = sesion ?: return@launch
        val solicitudes = if (actual.perfil == Perfil.SYS) repo.listarSolicitudes() else repo.solicitudesDe(actual.rut)
        val incidentes = if (actual.perfil in setOf(Perfil.SYS, Perfil.TIC)) repo.listarIncidentes() else emptyList()
        _uiState.value = _uiState.value.copy(solicitudes = solicitudes, incidentes = incidentes, cargando = false)
    }

    fun solicitarAcceso() = ejecutar {
        val s = _uiState.value
        repo.solicitarAcceso(perfil ?: return@ejecutar "Debes iniciar sesión.", rut, s.idDocumento.toIntOrNull() ?: 0, s.justificacion)
    }.also { /* refresh runs from ejecutar */ }

    fun registrarIncidente() = ejecutar {
        val s = _uiState.value
        repo.registrarIncidente(perfil ?: return@ejecutar "Debes iniciar sesión.", rut, s.categoria, s.descripcionIncidente, s.severidad)
    }

    fun decidir(solicitud: AccesoExcepcionalEntity, aprobar: Boolean) = ejecutar {
        val s = _uiState.value
        repo.decidirAcceso(perfil ?: return@ejecutar "Debes iniciar sesión.", rut, solicitud.id, aprobar, s.notaDecision)
    }

    fun cambiarEstado(incidente: IncidenteEntity, estado: String) = ejecutar {
        val s = _uiState.value
        repo.actualizarIncidente(perfil ?: return@ejecutar "Debes iniciar sesión.", rut, incidente.id, estado, s.notaDecision)
    }

    private fun ejecutar(accion: suspend () -> String?) {
        viewModelScope.launch {
            val error = accion()
            _uiState.value = _uiState.value.copy(
                error = error,
                mensaje = if (error == null) "Cambios guardados." else null,
                idDocumento = if (error == null) "" else _uiState.value.idDocumento,
                justificacion = if (error == null) "" else _uiState.value.justificacion,
                descripcionIncidente = if (error == null) "" else _uiState.value.descripcionIncidente,
                notaDecision = if (error == null) "" else _uiState.value.notaDecision
            )
            if (error == null) cargar()
        }
    }
}

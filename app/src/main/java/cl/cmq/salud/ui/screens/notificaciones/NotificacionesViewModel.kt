package cl.cmq.salud.ui.screens.notificaciones

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.cmq.salud.data.DocumentRepository
import cl.cmq.salud.data.room.entities.NotificacionEntity
import cl.cmq.salud.di.AppContainer
import cl.cmq.salud.domain.session.SesionActual
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class NotificacionesUiState(val items: List<NotificacionEntity> = emptyList(), val cargando: Boolean = true)

class NotificacionesViewModel(
    private val repo: DocumentRepository = AppContainer.documentRepository,
    private val sesion: SesionActual? = AppContainer.sesionActual.value
) : ViewModel() {
    private val _uiState = MutableStateFlow(NotificacionesUiState())
    val uiState: StateFlow<NotificacionesUiState> = _uiState.asStateFlow()

    init { cargar() }

    fun cargar() {
        val rut = sesion?.rut ?: run {
            _uiState.value = NotificacionesUiState(cargando = false)
            return
        }
        viewModelScope.launch {
            _uiState.value = NotificacionesUiState(repo.listarNotificaciones(rut), cargando = false)
        }
    }

    fun marcarLeida(id: Long) {
        val rut = sesion?.rut ?: return
        viewModelScope.launch {
            repo.marcarNotificacionLeida(id, rut)
            cargar()
        }
    }
}

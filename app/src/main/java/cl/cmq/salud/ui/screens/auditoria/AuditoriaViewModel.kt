package cl.cmq.salud.ui.screens.auditoria

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.cmq.salud.data.DocumentRepository
import cl.cmq.salud.data.room.entities.AuditoriaEntity
import cl.cmq.salud.di.AppContainer
import cl.cmq.salud.domain.permissions.PermisosPorPerfil
import cl.cmq.salud.domain.session.SesionActual
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AuditoriaUiState(
    val registros: List<AuditoriaEntity> = emptyList(),
    val filtro: String = "",
    val cargando: Boolean = true,
    val accesoDenegado: Boolean = false
) {
    val filtrados: List<AuditoriaEntity>
        get() = registros.filter {
            "${it.actorRut} ${it.accion} ${it.recurso} ${it.detalle}"
                .lowercase().contains(filtro.trim().lowercase())
        }
}

class AuditoriaViewModel(
    private val repo: DocumentRepository = AppContainer.documentRepository,
    private val sesion: SesionActual? = AppContainer.sesionActual.value
) : ViewModel() {
    private val _uiState = MutableStateFlow(AuditoriaUiState())
    val uiState: StateFlow<AuditoriaUiState> = _uiState.asStateFlow()

    init { cargar() }

    fun onFiltroChange(value: String) {
        _uiState.value = _uiState.value.copy(filtro = value)
    }

    fun cargar() {
        if (sesion == null || !PermisosPorPerfil.veBitacora(sesion.perfil)) {
            _uiState.value = AuditoriaUiState(cargando = false, accesoDenegado = true)
            return
        }
        viewModelScope.launch {
            val registros = repo.listarAuditoria()
            repo.registrarAuditoria(sesion.rut, "CONSULTA", "AUDITORIA", detalle = "Consulta de bitácora")
            _uiState.value = AuditoriaUiState(registros = registros, cargando = false)
        }
    }
}

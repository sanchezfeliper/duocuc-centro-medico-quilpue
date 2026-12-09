package cl.cmq.salud.ui.screens.tipos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.cmq.salud.data.DocumentRepository
import cl.cmq.salud.data.TipoDocumentoRepository
import cl.cmq.salud.data.room.entities.TipoDocumentoEntity
import cl.cmq.salud.di.AppContainer
import cl.cmq.salud.domain.model.Perfil
import cl.cmq.salud.domain.session.SesionActual
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TiposUiState(
    val items: List<TipoDocumentoEntity> = emptyList(),
    val nombre: String = "",
    val descripcion: String = "",
    val diasVigencia: String = "",
    val error: String? = null,
    val mensaje: String? = null,
    val permitido: Boolean = false,
    val cargando: Boolean = true
)

class TiposViewModel(
    private val catalogo: TipoDocumentoRepository = AppContainer.tipoDocumentoRepository,
    private val repo: DocumentRepository = AppContainer.documentRepository,
    private val sesion: SesionActual? = AppContainer.sesionActual.value
) : ViewModel() {
    private val _uiState = MutableStateFlow(TiposUiState(permitido = sesion?.perfil == Perfil.SYS))
    val uiState: StateFlow<TiposUiState> = _uiState.asStateFlow()

    init { cargar() }

    fun editar(campo: String, valor: String) {
        _uiState.value = when (campo) {
            "nombre" -> _uiState.value.copy(nombre = valor, error = null)
            "descripcion" -> _uiState.value.copy(descripcion = valor, error = null)
            "dias" -> _uiState.value.copy(diasVigencia = valor.filter(Char::isDigit).take(4), error = null)
            else -> _uiState.value
        }
    }

    fun cargar() {
        if (sesion?.perfil != Perfil.SYS) {
            _uiState.value = _uiState.value.copy(permitido = false, cargando = false)
            return
        }
        viewModelScope.launch {
            catalogo.sembrarCatalogoInicial()
            _uiState.value = _uiState.value.copy(items = catalogo.listarTodos(), cargando = false)
        }
    }

    fun crear() {
        val state = _uiState.value
        val dias = state.diasVigencia.toIntOrNull()
        viewModelScope.launch {
            val error = catalogo.crear(state.nombre, state.descripcion, dias)
            if (error != null) {
                _uiState.value = _uiState.value.copy(error = error, mensaje = null)
            } else {
                val actor = sesion ?: return@launch
                repo.registrarAuditoria(actor.rut, "CONFIG_TIPO_DOCUMENTAL", "CONFIGURACION", detalle = "Creó ${state.nombre}")
                _uiState.value = _uiState.value.copy(
                    nombre = "", descripcion = "", diasVigencia = "", error = null,
                    mensaje = "Tipo documental agregado.", items = catalogo.listarTodos()
                )
            }
        }
    }

    fun cambiarEstado(item: TipoDocumentoEntity) {
        if (sesion?.perfil != Perfil.SYS) return
        viewModelScope.launch {
            val activo = !item.activo
            if (catalogo.cambiarEstado(item.id, activo)) {
                sesion?.let {
                    repo.registrarAuditoria(it.rut, "CONFIG_TIPO_DOCUMENTAL", "CONFIGURACION", detalle = "${item.nombre}: ${if (activo) "activado" else "desactivado"}")
                }
                _uiState.value = _uiState.value.copy(
                    items = catalogo.listarTodos(),
                    mensaje = if (activo) "Tipo documental activado." else "Tipo documental desactivado."
                )
            }
        }
    }
}

package cl.cmq.salud.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.cmq.salud.data.DocumentRepository
import cl.cmq.salud.di.AppContainer
import cl.cmq.salud.domain.model.EstadoDocumento
import cl.cmq.salud.domain.session.SesionActual
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Home por rol (separación de perfiles).
 *
 * La identidad ya no está hardcodeada: sale de la sesión activa y los
 * contadores que se muestran dependen del perfil. Administración ve la
 * bandeja de revisión global (RF-15); el funcionario ve el estado de su
 * propio expediente y no recibe datos de terceros (mínimo privilegio).
 */
class HomeViewModel(
    private val repo: DocumentRepository = AppContainer.documentRepository,
    private val sesion: SesionActual? = AppContainer.sesionActual.value
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HomeUiState(
            rut = sesion?.rut.orEmpty(),
            nombreUsuario = sesion?.nombreCompleto.orEmpty(),
            perfil = sesion?.perfil ?: HomeUiState().perfil
        )
    )
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init { cargarResumen() }

    /** Carga el resumen que corresponde al perfil activo, desde el repositorio. */
    private fun cargarResumen() {
        val sesionActiva = sesion ?: return
        viewModelScope.launch {
            val base = HomeUiState(
                rut = sesionActiva.rut,
                nombreUsuario = sesionActiva.nombreCompleto,
                perfil = sesionActiva.perfil,
                centroSalud = repo.buscarFuncionario(sesionActiva.rut)?.centroSalud.orEmpty(),
                documentosEnAlmacenamiento = repo.contarDocumentos()
            )
            _uiState.value = base.copy(
                validacionesPendientes = if (base.puedeRevisar) pendientesPermitidos(sesionActiva).size else 0,
                misDocumentos = if (base.puedeRevisar) 0 else repo.buscarPorRut(sesionActiva.rut).size,
                documentosPorVencer = documentosPorVencer(sesionActiva)
            )
        }
    }

    /** Refresca los contadores al volver a Home (ej: tras cargar o validar documentos). */
    fun refrescarContador() {
        val sesionActiva = sesion ?: return
        viewModelScope.launch {
            val estado = _uiState.value
            _uiState.value = estado.copy(
                validacionesPendientes = if (estado.puedeRevisar) pendientesPermitidos(sesionActiva).size else 0,
                documentosEnAlmacenamiento = repo.contarDocumentos(),
                misDocumentos = if (estado.puedeRevisar) 0 else repo.buscarPorRut(sesionActiva.rut).size,
                documentosPorVencer = documentosPorVencer(sesionActiva)
            )
        }
    }

    /** Documentos del expediente propio que vencen dentro de los próximos 15 días. */
    private suspend fun documentosPorVencer(sesionActiva: SesionActual): Int {
        val propios = repo.buscarPorRut(sesionActiva.rut)
        val hoy = java.time.LocalDate.now()
        val limite = hoy.plusDays(15)
        return propios.count {
            val vencimiento = it.fechaVencimiento?.let { fecha ->
                runCatching { java.time.LocalDate.parse(fecha) }.getOrNull()
            }
            it.estado != EstadoDocumento.VENCIDO && vencimiento != null &&
                !vencimiento.isBefore(hoy) && !vencimiento.isAfter(limite)
        }
    }

    private suspend fun pendientesPermitidos(sesionActiva: SesionActual) =
        if (sesionActiva.perfil == cl.cmq.salud.domain.model.Perfil.JEF) {
            sesionActiva.centroAsignado?.let { repo.listarPendientesPorCentro(it) }.orEmpty()
        } else repo.listarPendientes()

    /** Solicita el cierre de sesión: Home reacciona navegando al login. */
    fun cerrarSesion() {
        _uiState.value = _uiState.value.copy(isSessionActive = false)
    }
}

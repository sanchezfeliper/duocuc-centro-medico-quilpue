package cl.cmq.salud.ui.screens.reportes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cl.cmq.salud.data.DocumentRepository
import cl.cmq.salud.di.AppContainer
import cl.cmq.salud.domain.model.Documento
import cl.cmq.salud.domain.model.EstadoDocumento
import cl.cmq.salud.domain.model.Perfil
import cl.cmq.salud.domain.session.SesionActual
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

data class ReportesUiState(
    val total: Int = 0,
    val pendientes: Int = 0,
    val vigentes: Int = 0,
    val rechazados: Int = 0,
    val porCorregir: Int = 0,
    val vencidos: Int = 0,
    val proximosAVencer: Int = 0,
    val cargando: Boolean = true,
    val accesoDenegado: Boolean = false
)

class ReportesViewModel(
    private val repo: DocumentRepository = AppContainer.documentRepository,
    private val sesion: SesionActual? = AppContainer.sesionActual.value
) : ViewModel() {
    private val _uiState = MutableStateFlow(ReportesUiState())
    val uiState: StateFlow<ReportesUiState> = _uiState.asStateFlow()

    init { cargar() }

    fun cargar() {
        val actual = sesion
        if (actual == null || actual.perfil !in setOf(Perfil.ADM, Perfil.JEF, Perfil.RRHH, Perfil.SUP)) {
            _uiState.value = ReportesUiState(cargando = false, accesoDenegado = true)
            return
        }
        viewModelScope.launch {
            val docsEnAmbito = if (actual.perfil == Perfil.ADM || actual.perfil == Perfil.JEF) {
                actual.centroAsignado?.let { repo.listarDocumentosPorCentro(it) }.orEmpty()
            } else repo.listarTodosLosDocumentos()
            // Los indicadores son agregados. Los documentos sensibles se excluyen
            // de la vista de perfiles que no tienen autorización de RR. HH.
            val docsAutorizados = if (actual.perfil == Perfil.RRHH) docsEnAmbito else
                docsEnAmbito.filterNot { cl.cmq.salud.domain.permissions.PermisosPorPerfil.esDocumentoSensible("${it.categoriaDocumento.orEmpty()} ${it.nombreArchivo}") }
            val docs = docsAutorizados.filter { it.esVersionVigente && !it.archivado }
            val hoy = LocalDate.now()
            val limite = hoy.plusDays(15)
            _uiState.value = ReportesUiState(
                total = docs.size,
                pendientes = docs.count { it.estado == EstadoDocumento.PENDIENTE },
                vigentes = docs.count { it.estado == EstadoDocumento.VIGENTE || it.estado == EstadoDocumento.APROBADO },
                rechazados = docs.count { it.estado == EstadoDocumento.RECHAZADO },
                porCorregir = docs.count { it.estado == EstadoDocumento.PENDIENTE_CORRECCION },
                vencidos = docs.count { it.estado == EstadoDocumento.VENCIDO },
                proximosAVencer = docs.count { doc ->
                    val fecha = doc.fechaVencimiento?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    fecha != null && !fecha.isBefore(hoy) && !fecha.isAfter(limite) && doc.estado != EstadoDocumento.VENCIDO
                },
                cargando = false
            )
            repo.registrarAuditoria(actual.rut, "CONSULTA", "REPORTES", detalle = "Consulta de indicadores agregados")
        }
    }
}

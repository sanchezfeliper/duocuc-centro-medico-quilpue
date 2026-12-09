package cl.cmq.salud.ui.screens.seguridad

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.cmq.salud.data.SeguridadRepository
import cl.cmq.salud.data.room.entities.AccesoExcepcionalEntity
import cl.cmq.salud.data.room.entities.IncidenteEntity
import cl.cmq.salud.domain.model.Perfil
import cl.cmq.salud.ui.components.AppTopBar
import cl.cmq.salud.ui.components.PrimaryButton
import cl.cmq.salud.ui.theme.Background
import cl.cmq.salud.ui.theme.Grey
import cl.cmq.salud.ui.theme.Red
import cl.cmq.salud.ui.theme.Spruce
import cl.cmq.salud.ui.theme.SurfaceWhite
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SeguridadScreen(onVolver: () -> Unit, onAbrirDocumento: (Int) -> Unit, vm: SeguridadViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    val perfil = vm.perfil
    Scaffold(containerColor = Background, topBar = { AppTopBar(title = "Seguridad e incidentes", onBack = onVolver) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            state.error?.let { Text(it, color = Red) }
            state.mensaje?.let { Text(it, color = Spruce) }
            if (perfil in setOf(Perfil.TIC, Perfil.SUP)) {
                Text("Solicitar acceso excepcional", color = Spruce, fontWeight = FontWeight.Bold)
                Text("Indica el folio exacto. Una autorización permite consultar solo ese documento durante 30 minutos.", color = Grey)
                OutlinedTextField(state.idDocumento, { vm.editar("documento", it) }, label = { Text("Folio del documento") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.justificacion, { vm.editar("justificacion", it) }, label = { Text("Justificación") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                PrimaryButton("Enviar solicitud", vm::solicitarAcceso, modifier = Modifier.fillMaxWidth())
            }
            if (perfil == Perfil.TIC) {
                Spacer(Modifier.height(8.dp))
                Text("Registrar incidente", color = Spruce, fontWeight = FontWeight.Bold)
                SelectorSimple("Categoría", SeguridadRepository.CATEGORIAS, state.categoria) { vm.editar("categoria", it) }
                SelectorSimple("Severidad", SeguridadRepository.SEVERIDADES, state.severidad) { vm.editar("severidad", it) }
                OutlinedTextField(state.descripcionIncidente, { vm.editar("descripcion", it) }, label = { Text("Descripción del incidente") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                PrimaryButton("Registrar incidente", vm::registrarIncidente, modifier = Modifier.fillMaxWidth())
            }
            Text(if (perfil == Perfil.SYS) "Solicitudes pendientes y resueltas" else "Mis solicitudes", color = Spruce, fontWeight = FontWeight.Bold)
            state.solicitudes.forEach { SolicitudCard(it, perfil == Perfil.SYS, vm, onAbrirDocumento) }
            if (perfil in setOf(Perfil.SYS, Perfil.TIC)) {
                Text("Incidentes", color = Spruce, fontWeight = FontWeight.Bold)
                state.incidentes.forEach { IncidenteCard(it, perfil, vm) }
            }
        }
    }
}

@Composable
private fun SolicitudCard(item: AccesoExcepcionalEntity, sys: Boolean, vm: SeguridadViewModel, onAbrir: (Int) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = SurfaceWhite), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Documento #${item.idDocumento} · ${item.estado}", color = Spruce, fontWeight = FontWeight.SemiBold)
            Text("Solicitante: ${item.solicitanteRut}", color = Grey)
            Text(item.justificacion)
            item.motivoDecision?.let { Text("Decisión: $it", color = Grey) }
            item.venceEpoch?.let { if (it > System.currentTimeMillis()) Text("Autorización vigente hasta ${fecha(it)}", color = Spruce) }
            if (sys && item.estado == "PENDIENTE") {
                OutlinedTextField(vm.uiState.collectAsState().value.notaDecision, { vm.editar("nota", it) }, label = { Text("Motivo / alcance") }, modifier = Modifier.fillMaxWidth())
                Row {
                    TextButton(onClick = { vm.decidir(item, true) }) { Text("Autorizar 30 min") }
                    TextButton(onClick = { vm.decidir(item, false) }) { Text("Rechazar") }
                }
            }
            if (!sys && item.estado == "APROBADA" && (item.venceEpoch ?: 0L) > System.currentTimeMillis()) {
                TextButton(onClick = { onAbrir(item.idDocumento.toInt()) }) { Text("Abrir documento autorizado") }
            }
        }
    }
}

@Composable
private fun IncidenteCard(item: IncidenteEntity, perfil: Perfil?, vm: SeguridadViewModel) {
    Card(colors = CardDefaults.cardColors(containerColor = SurfaceWhite), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("#${item.id} · ${item.categoria} · ${item.severidad}", color = Spruce, fontWeight = FontWeight.SemiBold)
            Text("${item.estado} · ${fecha(item.fechaCreacion)}", color = Grey)
            Text(item.descripcion)
            item.notaResolucion?.let { Text("Seguimiento: $it", color = Grey) }
            if (perfil in setOf(Perfil.SYS, Perfil.TIC) && item.estado != "RESUELTO") {
                OutlinedTextField(vm.uiState.collectAsState().value.notaDecision, { vm.editar("nota", it) }, label = { Text("Nota de seguimiento") }, modifier = Modifier.fillMaxWidth())
                Row {
                    if (item.estado == "ABIERTO") TextButton(onClick = { vm.cambiarEstado(item, "EN_REVISION") }) { Text("Tomar en revisión") }
                    TextButton(onClick = { vm.cambiarEstado(item, "RESUELTO") }) { Text("Resolver") }
                }
            }
        }
    }
}

@Composable
private fun SelectorSimple(titulo: String, opciones: List<String>, seleccionado: String, onSeleccionar: (String) -> Unit) {
    Column {
        Text(titulo, color = Grey)
        Row {
            opciones.forEach { opcion -> TextButton(onClick = { onSeleccionar(opcion) }) { Text(if (opcion == seleccionado) "✓ $opcion" else opcion) } }
        }
    }
}

private fun fecha(epoch: Long): String = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(Date(epoch))

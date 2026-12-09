package cl.cmq.salud.ui.screens.solicitudes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.cmq.salud.data.room.entities.SolicitudCambioEntity
import cl.cmq.salud.domain.model.Perfil
import cl.cmq.salud.ui.components.AppTopBar
import cl.cmq.salud.ui.components.PrimaryButton
import cl.cmq.salud.ui.theme.Background
import cl.cmq.salud.ui.theme.Red
import cl.cmq.salud.ui.theme.Spruce
import cl.cmq.salud.ui.theme.SurfaceWhite

@Composable
fun SolicitudesScreen(onVolver: () -> Unit, vm: SolicitudesViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    var selector by remember { mutableStateOf(false) }
    val campos = mapOf("NOMBRE" to "Nombre", "CARGO" to "Cargo", "CENTRO" to "Centro de salud", "CONTRATO" to "Tipo de contrato", "SITUACION_CONTRACTUAL" to "Situación contractual")
    Scaffold(containerColor = Background, topBar = { AppTopBar(title = "Solicitudes y contacto", onBack = onVolver) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Cambios oficiales", color = Spruce, fontWeight = FontWeight.Bold)
            Text("Los datos vigentes se mantienen hasta que Recursos Humanos apruebe la solicitud.")
            Row {
                TextButton(onClick = { selector = true }) { Text("Dato: ${campos[state.campo]}") }
                DropdownMenu(expanded = selector, onDismissRequest = { selector = false }) {
                    campos.forEach { (id, nombre) -> DropdownMenuItem(text = { Text(nombre) }, onClick = { vm.elegirCampo(id); selector = false }) }
                }
            }
            OutlinedTextField(state.valor, { vm.editar("valor", it) }, label = { Text("Nuevo valor propuesto") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(state.motivo, { vm.editar("motivo", it) }, label = { Text("Justificación") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            PrimaryButton(text = "Enviar a Recursos Humanos", onClick = vm::solicitar, modifier = Modifier.fillMaxWidth())

            Text("Contacto editable directamente", color = Spruce, fontWeight = FontWeight.Bold)
            Text("El correo de contacto se actualiza de inmediato y queda en la auditoría.")
            OutlinedTextField(state.correoContacto, { vm.editar("correo", it) }, label = { Text("Correo de contacto") }, modifier = Modifier.fillMaxWidth())
            PrimaryButton(text = "Guardar contacto", onClick = vm::guardarContacto, modifier = Modifier.fillMaxWidth())

            state.error?.let { Text(it, color = Red) }
            state.mensaje?.let { Text(it, color = Spruce) }
            Text(if (state.pendientes.isEmpty()) "Mis solicitudes" else "Historial de solicitudes", color = Spruce, fontWeight = FontWeight.Bold)
            state.historial.forEach { SolicitudCard(it) }
            if (state.pendientes.isNotEmpty()) {
                Text("Pendientes de revisión", color = Spruce, fontWeight = FontWeight.Bold)
                state.pendientes.forEach { solicitud ->
                    SolicitudCard(solicitud)
                    if (state.pendientes.isNotEmpty()) {
                        OutlinedTextField(state.motivoDecision, { vm.editar("decision", it) }, label = { Text("Observación / motivo de rechazo") }, modifier = Modifier.fillMaxWidth())
                        Row {
                            TextButton(onClick = { vm.decidir(solicitud, true) }) { Text("Aprobar") }
                            TextButton(onClick = { vm.decidir(solicitud, false) }) { Text("Rechazar") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SolicitudCard(item: SolicitudCambioEntity) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = SurfaceWhite)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${item.campo}: ${item.valorAnterior.orEmpty().ifBlank { "—" }} → ${item.valorPropuesto}", color = Spruce, fontWeight = FontWeight.SemiBold)
            Text("Solicitante: ${item.solicitanteRut} · ${item.estado}")
            Text("Motivo: ${item.justificacion}")
            item.observacion?.let { Text("Observación: $it") }
        }
    }
}

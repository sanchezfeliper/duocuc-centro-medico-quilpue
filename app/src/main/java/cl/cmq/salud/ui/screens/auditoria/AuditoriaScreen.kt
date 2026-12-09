package cl.cmq.salud.ui.screens.auditoria

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.cmq.salud.ui.components.AppTopBar
import cl.cmq.salud.ui.theme.Background
import cl.cmq.salud.ui.theme.Grey
import cl.cmq.salud.ui.theme.SoftSage
import cl.cmq.salud.ui.theme.Spruce
import cl.cmq.salud.ui.theme.SurfaceWhite
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuditoriaScreen(onVolver: () -> Unit, vm: AuditoriaViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    Scaffold(containerColor = Background, topBar = { AppTopBar(title = "Bitácora de auditoría", onBack = onVolver) }) { padding ->
        when {
            state.cargando -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Spruce)
            }
            state.accesoDenegado -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Acceso restringido a SYS y TI/Ciberseguridad.", color = Grey)
            }
            else -> Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = state.filtro,
                    onValueChange = vm::onFiltroChange,
                    label = { Text("Filtrar por usuario, acción o recurso") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.filtrados, key = { it.id }) { item ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = if (item.accion.contains("DENEGADO")) SoftSage else SurfaceWhite)
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${item.accion} · ${item.recurso}", color = Spruce, fontWeight = FontWeight.SemiBold)
                                Text("Usuario: ${item.actorRut}", color = Grey)
                                if (item.idDocumento != null) Text("Documento: #${item.idDocumento}", color = Grey)
                                if (item.detalle.isNotBlank()) Text(item.detalle, color = Grey)
                                Text(
                                    Instant.ofEpochMilli(item.fechaEpoch).atZone(ZoneId.systemDefault())
                                        .format(DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss")),
                                    color = Grey
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

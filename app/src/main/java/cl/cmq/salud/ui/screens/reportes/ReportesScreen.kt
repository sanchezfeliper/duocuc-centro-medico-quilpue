package cl.cmq.salud.ui.screens.reportes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportesScreen(onVolver: () -> Unit, vm: ReportesViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    Scaffold(containerColor = Background, topBar = { AppTopBar(title = "Reportes e indicadores", onBack = onVolver) }) { padding ->
        when {
            state.cargando -> androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center
            ) { CircularProgressIndicator(color = Spruce) }
            state.accesoDenegado -> androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center
            ) { Text("Tu perfil no tiene acceso a estos reportes.", color = Grey) }
            else -> Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Resumen del alcance autorizado", color = Grey)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Indicador("Documentos", state.total, Modifier.weight(1f))
                    Indicador("Vigentes", state.vigentes, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Indicador("Pendientes", state.pendientes, Modifier.weight(1f))
                    Indicador("Por corregir", state.porCorregir, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Indicador("Rechazados", state.rechazados, Modifier.weight(1f))
                    Indicador("Vencidos", state.vencidos, Modifier.weight(1f))
                }
                Indicador("Vencen en 15 días", state.proximosAVencer, Modifier.fillMaxWidth())
                Text("Los indicadores se calculan desde los documentos guardados localmente en Room.", color = Grey)
            }
        }
    }
}

@Composable
private fun Indicador(etiqueta: String, total: Int, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(etiqueta, color = Grey)
            Text(total.toString(), color = Spruce, fontWeight = FontWeight.Bold)
        }
    }
}

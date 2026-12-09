package cl.cmq.salud.ui.screens.tipos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import cl.cmq.salud.ui.components.AppTopBar
import cl.cmq.salud.ui.components.PrimaryButton
import cl.cmq.salud.ui.theme.Background
import cl.cmq.salud.ui.theme.Grey
import cl.cmq.salud.ui.theme.Red
import cl.cmq.salud.ui.theme.Spruce
import cl.cmq.salud.ui.theme.SurfaceWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TiposScreen(onVolver: () -> Unit, vm: TiposViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    Scaffold(containerColor = Background, topBar = { AppTopBar(title = "Tipos documentales", onBack = onVolver) }) { padding ->
        when {
            state.cargando -> Text("Cargando catálogo…", modifier = Modifier.padding(padding).padding(24.dp))
            !state.permitido -> Text("Solo SYS puede configurar el catálogo.", color = Red, modifier = Modifier.padding(padding).padding(24.dp))
            else -> Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Agregar tipo documental", color = Spruce, fontWeight = FontWeight.Bold)
                OutlinedTextField(state.nombre, { vm.editar("nombre", it) }, label = { Text("Nombre") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.descripcion, { vm.editar("descripcion", it) }, label = { Text("Descripción (opcional)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.diasVigencia, { vm.editar("dias", it) }, label = { Text("Vigencia predeterminada en días (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Los plazos quedan sin valor hasta que SYS configure una vigencia.", color = Grey)
                state.error?.let { Text(it, color = Red) }
                state.mensaje?.let { Text(it, color = Spruce) }
                PrimaryButton(text = "Agregar al catálogo", onClick = vm::crear, modifier = Modifier.fillMaxWidth())

                Spacer(Modifier.height(8.dp))
                Text("Catálogo", color = Spruce, fontWeight = FontWeight.Bold)
                state.items.forEach { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.nombre, color = Spruce, fontWeight = FontWeight.SemiBold)
                            if (item.descripcion.isNotBlank()) Text(item.descripcion, color = Grey)
                            Text(item.diasVigencia?.let { "Vigencia: $it días" } ?: "Sin vigencia predeterminada", color = Grey)
                            Text(if (item.activo) "Activo · requiere revisión" else "Inactivo", color = if (item.activo) Spruce else Red)
                            Row {
                                TextButton(onClick = { vm.cambiarEstado(item) }) {
                                    Text(if (item.activo) "Desactivar" else "Activar")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

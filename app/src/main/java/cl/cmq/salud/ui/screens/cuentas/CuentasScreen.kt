package cl.cmq.salud.ui.screens.cuentas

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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import cl.cmq.salud.domain.model.Perfil
import cl.cmq.salud.ui.components.AppTopBar
import cl.cmq.salud.ui.components.PrimaryButton
import cl.cmq.salud.ui.theme.Background
import cl.cmq.salud.ui.theme.Grey
import cl.cmq.salud.ui.theme.Red
import cl.cmq.salud.ui.theme.Spruce
import cl.cmq.salud.ui.theme.SurfaceWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CuentasScreen(onVolver: () -> Unit, vm: CuentasViewModel = viewModel()) {
    val state by vm.uiState.collectAsState()
    var perfilExpandido by remember { mutableStateOf(false) }
    var contratoExpandido by remember { mutableStateOf(false) }
    Scaffold(containerColor = Background, topBar = { AppTopBar(title = "Cuentas de usuario", onBack = onVolver) }) { padding ->
        when {
            state.cargando -> Text("Cargando cuentas…", modifier = Modifier.padding(padding).padding(24.dp))
            !state.permitido -> Text("Solo el Administrador del sistema puede gestionar cuentas.", modifier = Modifier.padding(padding).padding(24.dp), color = Red)
            else -> Column(
                modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(if (state.cuentaEditadaRut == null) "Crear cuenta" else "Editar perfil y permisos", color = Spruce, fontWeight = FontWeight.Bold)
                OutlinedTextField(state.rut, { vm.editar("rut", it) }, label = { Text("RUT") }, singleLine = true, readOnly = state.cuentaEditadaRut != null, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.nombre, { vm.editar("nombre", it) }, label = { Text("Nombre completo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.correo, { vm.editar("correo", it) }, label = { Text("Correo institucional") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.centro, { vm.editar("centro", it) }, label = { Text("Centro o unidad asignada (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.password, { vm.editar("password", it) }, label = { Text("Contraseña inicial") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())

                Row {
                    TextButton(onClick = { perfilExpandido = true }) { Text("Perfil: ${state.perfil.nombre}") }
                    DropdownMenu(expanded = perfilExpandido, onDismissRequest = { perfilExpandido = false }) {
                        Perfil.entries.forEach { perfil ->
                            DropdownMenuItem(text = { Text(perfil.nombre) }, onClick = {
                                vm.elegirPerfil(perfil)
                                perfilExpandido = false
                            })
                        }
                    }
                    TextButton(onClick = { contratoExpandido = true }) { Text("Contrato: ${state.contrato}") }
                    DropdownMenu(expanded = contratoExpandido, onDismissRequest = { contratoExpandido = false }) {
                        listOf("Plazo fijo", "Indefinido").forEach { contrato ->
                            DropdownMenuItem(text = { Text(contrato) }, onClick = {
                                vm.elegirContrato(contrato)
                                contratoExpandido = false
                            })
                        }
                    }
                }
                state.error?.let { Text(it, color = Red) }
                state.mensaje?.let { Text(it, color = Spruce) }
                if (state.sincronizando) Text("Sincronizando cuentas con el backend…", color = Grey)
                if (state.cuentaEditadaRut == null) {
                    PrimaryButton(text = "Crear y habilitar cuenta", onClick = vm::crear, modifier = Modifier.fillMaxWidth())
                } else {
                    Row {
                        TextButton(onClick = vm::guardarAsignacion) { Text("Guardar cambios") }
                        TextButton(onClick = vm::cancelarEdicion) { Text("Cancelar") }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text("Cuentas registradas", color = Spruce, fontWeight = FontWeight.Bold)
                state.cuentas.forEach { cuenta ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(cuenta.nombreCompleto, color = Spruce, fontWeight = FontWeight.SemiBold)
                            Text("${cuenta.rut} · ${cuenta.perfil} · ${cuenta.tipoContrato}", color = Grey)
                            cuenta.centroAsignado?.let { Text("Centro asignado: $it", color = Grey) }
                            Text(if (cuenta.activa) "Activa" else "Desactivada", color = if (cuenta.activa) Spruce else Red)
                            TextButton(onClick = { vm.cambiarEstado(cuenta) }) {
                                Text(if (cuenta.activa) "Desactivar" else "Activar")
                            }
                            TextButton(onClick = { vm.editarCuenta(cuenta) }) { Text("Editar perfil / centro / contrato") }
                        }
                    }
                }
            }
        }
    }
}

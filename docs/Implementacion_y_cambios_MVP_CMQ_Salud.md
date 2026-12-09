# Implementación de requisitos funcionales — CMQ Salud MVP

**Fecha de documentación:** 18 de noviembre de 2026  
**Estado:** funcionalidades integradas y compiladas en Android Studio.  
**Almacenamiento elegido:** Room sobre SQLite, local al dispositivo.  
**Integraciones SharePoint/Microsoft 365:** excluidas por instrucción del usuario.

## 1. Propósito y alcance

Este documento registra los cambios realizados en la aplicación CMQ Salud a partir de `Requisitos_funcionales_y_casos_de_uso___CMQ_Salud__MVP__corregido.md`, incluyendo pantallas, lógica, permisos, almacenamiento y decisiones adoptadas.

La aplicación sigue siendo un MVP Android de demostración. Room es la fuente de datos local para las funcionalidades descritas aquí. La base de datos de cada instalación no se sincroniza con otros dispositivos ni con un servidor institucional.

El contenido del archivo de requisitos se trató como especificación de producto. La indicación del usuario de omitir SharePoint y usar Room prevaleció para definir el alcance de esta implementación.

## 2. Resumen de cambios funcionales

1. Se ampliaron las reglas de acceso por perfil y se protegieron rutas y operaciones sensibles desde navegación, ViewModels y repositorios.
2. Se completó el uso de cuentas locales para autenticación, gestión de cuentas y bloqueo de intentos fallidos.
3. Se persistieron documentos, cuentas, notificaciones, auditoría, catálogo documental, solicitudes de acceso excepcional e incidentes con Room.
4. Se incorporaron registro y consulta de auditoría, notificaciones dentro de la aplicación y reportes agregados.
5. Se agregaron flujo de corrección como nuevo envío, huella SHA-256, detección de duplicados y control de vencimientos.
6. SYS ahora puede administrar el catálogo de tipos documentales y sus vigencias predeterminadas.
7. TIC puede registrar y seguir incidentes de seguridad; TIC y SUP pueden pedir acceso excepcional a un documento específico, sujeto a la decisión de SYS.
8. Se añadieron rutas y accesos de Home para las nuevas pantallas, con verificación de permisos en el grafo de navegación.

### Ajustes posteriores de calidad

- La categoría del catálogo se persiste por separado del formato del archivo, mediante una migración Room 8→9.
- ADM/RRHH actualizan el mismo folio; FUN envía una corrección separada como nueva versión pendiente.
- Las consultas autorizadas de detalle, ediciones y eliminaciones registran auditoría automáticamente.

## 3. Perfiles y permisos

Los permisos se definen principalmente en `domain/permissions/PermisosPorPerfil.kt` y se vuelven a comprobar al entrar a rutas o ejecutar acciones sensibles. Ocultar un botón no es la única barrera de acceso.

| Perfil | Alcance implementado |
| --- | --- |
| **FUN — Funcionario** | Consulta solo su expediente; el RUT se fija desde la sesión. Puede cargar documentos para sí mismo y corregir los propios mientras estén pendientes o pendientes de corrección. |
| **ADM — Personal administrativo** | Busca expedientes y carga documentos para funcionarios de su centro asignado. La carga para otro funcionario se rechaza cuando este pertenece a otro centro. No tiene acceso a la bandeja de decisiones de revisión. |
| **JEF — Jefatura** | Consulta expedientes del centro asignado y revisa documentos pendientes de ese centro. No puede cargar documentos mediante la pantalla de carga. |
| **RRHH — Recursos Humanos** | Consulta expedientes institucionales, carga documentos para otros funcionarios y revisa documentos pendientes. |
| **SYS — Administrador del sistema** | Administra cuentas locales y tipos documentales, consulta auditoría, decide solicitudes de acceso excepcional y puede actualizar el estado de incidentes. No tiene acceso directo al contenido de documentos. |
| **TIC — TI y Ciberseguridad** | Consulta auditoría, registra y gestiona incidentes, y puede solicitar acceso excepcional a un folio específico. No tiene acceso documental directo. |
| **SUP — Supervisor institucional** | Consulta reportes agregados y puede solicitar acceso excepcional a un folio específico. No tiene acceso documental directo. |

### 3.1 Matriz por área

| Área | FUN | ADM | JEF | RRHH | SYS | TIC | SUP |
| --- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| Consultar documentos | Propios | Centro asignado | Centro asignado | Institucional | No directo | No directo | No directo |
| Cargar documentos | Propios | En centro asignado | No | Para otros funcionarios | No | No | No |
| Revisar/aprobar | No | No | Centro asignado | Institucional | No | No | No |
| Administrar cuentas | No | No | No | No | Sí | No | No |
| Configurar catálogo documental | No | No | No | No | Sí | No | No |
| Consultar auditoría | No | No | No | No | Sí | Sí | No |
| Gestionar incidentes | No | No | No | No | Actualizar estado | Registrar y actualizar | No |
| Solicitar acceso excepcional | No | No | No | No | No | Sí | Sí |
| Decidir acceso excepcional | No | No | No | No | Sí | No | No |
| Consultar reportes | No | Sí, por centro | Sí, por centro | Sí | No | No | Sí, agregado |

La regla de JEF y ADM por centro se aplica tanto en consulta como en las consultas DAO específicas para documentos de un centro y su bandeja de pendientes.

## 4. Pantallas y navegación

### 4.1 Inicio de sesión

**Archivos principales:** `ui/screens/login/LoginScreen.kt`, `LoginViewModel.kt`.

- Solicita RUT y contraseña, valida formato y autentica mediante `CuentaRepository`.
- Las cuentas ficticias se inicializan en Room desde `CatalogoCuentasDemo`.
- Cinco fallos consecutivos bloquean temporalmente el acceso por cinco minutos. Se registra el evento en auditoría.
- La sesión activa permanece en memoria y se elimina al cerrar sesión.
- Las cuentas de demostración están disponibles en la propia pantalla de acceso.

### 4.2 Home

**Archivos principales:** `ui/screens/home/HomeScreen.kt`, `HomeViewModel.kt`.

- Muestra un resumen dependiente del perfil y de la sesión activa.
- FUN ve el acceso a su expediente y sus documentos próximos a vencer.
- Los perfiles revisores ven la bandeja y el recuento de pendientes permitidos.
- SYS ve accesos a cuentas y catálogo documental.
- SYS y TIC ven el acceso a la bitácora.
- TIC, SYS y SUP ven el acceso a seguridad; los componentes disponibles dependen del perfil.
- ADM, JEF, RRHH y SUP ven reportes, calculados dentro de su alcance.
- La aplicación cierra la sesión después de cinco minutos sin interacción.

### 4.3 Expediente y consulta

**Archivos principales:** `ui/screens/consulta/ConsultaExpedienteScreen.kt`, `ConsultaViewModel.kt`, `ConsultaUiState.kt`.

- FUN entra con el RUT propio fijado y no puede sustituirlo por el de otra persona.
- Los perfiles autorizados pueden buscar otros RUT; ADM y JEF reciben resultados únicamente de su centro asignado.
- Incluye filtros de documentos: todos, vigentes, pendientes y vencidos.
- La consulta registra el acceso en la auditoría; las denegaciones por centro también quedan registradas.

### 4.4 Carga y corrección documental

**Archivos principales:** `ui/screens/carga/CargaDocumentoScreen.kt`, `CargaViewModel.kt`, `CargaUiState.kt`, `CamaraCaptura.kt`.

- FUN carga para sí mismo; ADM y RRHH pueden cargar para otros. ADM queda limitado a su centro asignado.
- El formulario acepta PDF, JPG/JPEG y PNG, y permite seleccionar un archivo o capturar una imagen con la cámara.
- Se validan RUT, nombre, descripción, tipo y fecha de vencimiento. Se conserva la declaración de autenticidad del formulario.
- La categoría documental seleccionada y el formato del archivo se guardan por separado; las categorías y sus vigencias predeterminadas se leen del catálogo Room.
- Si el usuario deja vacía la fecha de vencimiento y el tipo tiene días configurados, se calcula a partir de la fecha actual. Si no hay días configurados, la fecha queda vacía.
- Se calcula SHA-256 del archivo o de la imagen capturada. Se rechaza un archivo con la misma huella para el mismo RUT y categoría documental.
- Una corrección se guarda como un nuevo documento en estado `PENDIENTE`; el envío anterior se conserva. La vigencia de la versión previa se mantiene mientras la corrección se revisa.

### 4.5 Detalle del documento

**Archivos principales:** `ui/screens/detalle/DetalleDocumentoScreen.kt`, `DetalleViewModel.kt`, `DetalleUiState.kt`.

- Muestra folio, categoría, formato, estado, fechas, funcionario asociado, descripción, comentario del revisor y datos locales del adjunto, cuando están disponibles.
- La consulta autorizada se registra automáticamente en auditoría. Las modificaciones y eliminaciones exitosas también registran su evento; no hay una acción manual para marcar una consulta.
- Los perfiles autorizados pueden enviar una corrección de documentos que todavía admiten cambios.
- La pantalla vuelve a validar la visibilidad del documento antes de mostrar su contenido.
- TIC y SUP pueden abrir un documento desde esta pantalla únicamente si existe una autorización excepcional vigente para ese mismo folio.
- ADM/RRHH pueden editar los metadatos del mismo folio; FUN puede enviar una corrección como un nuevo envío pendiente.

### 4.6 Revisión y validación

**Archivos principales:** `ui/screens/validacion/ValidacionScreen.kt`, `ValidacionViewModel.kt`, `ValidacionUiState.kt`.

- JEF consulta los pendientes de su centro asignado; RRHH consulta la bandeja institucional.
- La decisión puede aprobar, rechazar o solicitar corrección.
- Rechazo y solicitud de corrección requieren un comentario de al menos cinco caracteres; el comentario de aprobación es opcional.
- La decisión actualiza el estado, registra la acción y notifica al funcionario dentro de la aplicación.

### 4.7 Notificaciones

**Archivos principales:** `ui/screens/notificaciones/NotificacionesScreen.kt`, `NotificacionesViewModel.kt`.

- Presenta los avisos guardados en Room para el destinatario autenticado y permite marcarlos como leídos.
- Se generan avisos de carga pendiente, decisiones de revisión, vencimientos, solicitudes excepcionales e incidentes para los perfiles TIC activos.

### 4.8 Auditoría

**Archivos principales:** `ui/screens/auditoria/AuditoriaScreen.kt`, `AuditoriaViewModel.kt`.

- SYS y TIC pueden consultar las acciones registradas.
- Se guardan eventos de inicio correcto o fallido, consulta, acceso denegado, carga, decisión de revisión, cambio de cuenta, solicitud/decisión excepcional y gestión de incidentes.
- La auditoría es de solo consulta desde la interfaz.

### 4.9 Administración de cuentas

**Archivos principales:** `ui/screens/cuentas/CuentasScreen.kt`, `CuentasViewModel.kt`, `data/CuentaRepository.kt`.

- Solo SYS puede abrir la pantalla.
- Permite crear una cuenta con RUT, nombre, correo `@cmq.cl`, perfil, contrato, centro y contraseña inicial.
- La contraseña debe tener al menos ocho caracteres. Se admiten contratos “Plazo fijo” e “Indefinido”. ADM y JEF requieren centro asignado.
- SYS puede activar o desactivar otras cuentas; la pantalla impide desactivar la cuenta con la que SYS inició sesión.
- La contraseña se deriva con PBKDF2-HMAC-SHA256, salt aleatorio y 120.000 iteraciones; no se conserva en texto plano.
- Creaciones y cambios de estado se registran en la auditoría.

### 4.10 Reportes e indicadores

**Archivos principales:** `ui/screens/reportes/ReportesScreen.kt`, `ReportesViewModel.kt`.

- Muestra total de documentos, pendientes, vigentes/aprobados, rechazados, pendientes de corrección, vencidos y documentos que vencen dentro de 15 días.
- ADM y JEF ven datos del centro asignado; RRHH y SUP ven agregados institucionales.
- La consulta queda registrada en la auditoría.

### 4.11 Catálogo documental

**Archivos principales:** `ui/screens/tipos/TiposScreen.kt`, `TiposViewModel.kt`, `data/TipoDocumentoRepository.kt`.

- Solo SYS puede abrir la pantalla.
- Permite crear tipos con nombre, descripción opcional y vigencia predeterminada opcional en días.
- La vigencia, si se configura, debe ser positiva.
- Permite activar y desactivar tipos sin borrar la configuración ni los documentos ya existentes.
- El catálogo se inicializa con cinco tipos de ejemplo: contrato de trabajo, certificado de capacitación, licencia médica, permiso administrativo y anexo de contrato. No se les asigna un plazo de vigencia inventado.
- Las acciones de configuración se registran en auditoría.

### 4.12 Seguridad, acceso excepcional e incidentes

**Archivos principales:** `ui/screens/seguridad/SeguridadScreen.kt`, `SeguridadViewModel.kt`, `data/SeguridadRepository.kt`.

#### Solicitud de acceso excepcional

- TIC y SUP ingresan el folio exacto y una justificación de al menos 20 caracteres.
- El sistema exige que el documento exista, crea una solicitud pendiente en Room y avisa a las cuentas SYS activas.
- SYS puede aprobar o rechazar. Para rechazar, debe escribir una razón de al menos ocho caracteres.
- Una aprobación habilita solo el documento solicitado y dura 30 minutos.
- La autorización se vuelve a comprobar al abrir el detalle; la pantalla no usa la solicitud como permiso general de expediente.
- Solicitudes, decisiones y accesos concedidos se anotan en la auditoría; la decisión también notifica al solicitante.

#### Incidentes de seguridad

- Solo TIC puede registrar incidentes.
- Categorías disponibles: acceso no autorizado, pérdida de dispositivo, exposición de información, disponibilidad y otro.
- Severidades: baja, media, alta y crítica.
- Se exige una descripción de al menos 12 caracteres.
- El ciclo de estado implementado es `ABIERTO` → `EN_REVISION` → `RESUELTO`. TIC y SYS pueden gestionar el estado; para resolver se requiere una nota de al menos ocho caracteres.
- El registro notifica a las cuentas TIC activas y todas las acciones quedan auditadas.

## 5. Persistencia local y modelo de datos

La base se crea con `CmqSaludDatabase`, nombre `cmq_salud.db`, y esquema Room versión **9**. Los DAO concentran consultas y cambios, y los repositorios aplican validaciones de negocio antes de persistir.

| Tabla/entidad | Datos principales |
| --- | --- |
| `funcionario` | RUT, nombre, cargo, centro y antecedentes de perfil. |
| `documento` | Funcionario, cargador, categoría documental, formato, estado, fechas, URI local, hash, descripción y comentario. |
| `auditoria` | Actor, acción, recurso, documento asociado, fecha y detalle. |
| `notificacion` | Destinatario, documento opcional, tipo, texto, fecha y estado leído. |
| `cuenta` | Identidad, perfil, centro, contrato, estado y datos de contraseña derivada. |
| `intentos_acceso` | Contador y vencimiento del bloqueo temporal. El estado actual del MVP es compartido por instalación, no por usuario. |
| `tipo_documental` | Nombre, descripción, vigencia predeterminada, indicador de revisión y estado activo. |
| `acceso_excepcional` | Solicitante, folio, justificación, estado, autorizador, decisión y vencimiento de autorización. |
| `incidente` | Reportante, categoría, descripción, severidad, estado, fechas y nota de resolución. |

### Migraciones documentadas en Room

- **1/2 → 3:** conversión de tablas del almacenamiento SQLite heredado a las entidades Room, preservando funcionarios y documentos existentes.
- **3 → 4:** creación de auditoría y notificaciones.
- **4 → 5:** creación de cuentas locales.
- **5 → 6:** creación del registro de intentos fallidos y bloqueo.
- **6 → 7:** creación del catálogo de tipos documentales.
- **7 → 8:** creación de solicitudes de acceso excepcional e incidentes.
- **8 → 9:** incorporación de la categoría documental opcional, conservando los folios existentes.

Los esquemas Room versionados están en `app/schemas/cl.cmq.salud.data.room.database.CmqSaludDatabase/`.

## 6. Inventario de archivos agregados

### Persistencia, repositorios y seguridad

- `app/src/main/java/cl/cmq/salud/data/room/entities/AccesoExcepcionalEntity.kt`
- `app/src/main/java/cl/cmq/salud/data/room/entities/IncidenteEntity.kt`
- `app/src/main/java/cl/cmq/salud/data/room/entities/TipoDocumentoEntity.kt`
- `app/src/main/java/cl/cmq/salud/data/room/entities/AuditoriaEntity.kt`
- `app/src/main/java/cl/cmq/salud/data/room/entities/NotificacionEntity.kt`
- `app/src/main/java/cl/cmq/salud/data/room/entities/CuentaEntity.kt`
- `app/src/main/java/cl/cmq/salud/data/room/entities/IntentosAccesoEntity.kt`
- `app/src/main/java/cl/cmq/salud/data/room/dao/SeguridadDao.kt`
- `app/src/main/java/cl/cmq/salud/data/room/dao/TipoDocumentoDao.kt`
- `app/src/main/java/cl/cmq/salud/data/SeguridadRepository.kt`
- `app/src/main/java/cl/cmq/salud/data/TipoDocumentoRepository.kt`

### Pantallas y estado de presentación

- `app/src/main/java/cl/cmq/salud/ui/screens/seguridad/SeguridadScreen.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/seguridad/SeguridadViewModel.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/tipos/TiposScreen.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/tipos/TiposViewModel.kt`

### Esquemas Room generados/actualizados

- `app/schemas/cl.cmq.salud.data.room.database.CmqSaludDatabase/4.json`
- `app/schemas/cl.cmq.salud.data.room.database.CmqSaludDatabase/5.json`
- `app/schemas/cl.cmq.salud.data.room.database.CmqSaludDatabase/6.json`
- `app/schemas/cl.cmq.salud.data.room.database.CmqSaludDatabase/8.json`

## 7. Archivos principales modificados

### Base de datos, repositorios y dependencias

- `app/src/main/java/cl/cmq/salud/data/room/database/CmqSaludDatabase.kt`
- `app/src/main/java/cl/cmq/salud/data/room/dao/CuentaDao.kt`
- `app/src/main/java/cl/cmq/salud/data/room/dao/DocumentoDao.kt`
- `app/src/main/java/cl/cmq/salud/data/room/dao/RegistroDao.kt`
- `app/src/main/java/cl/cmq/salud/data/DocumentRepository.kt`
- `app/src/main/java/cl/cmq/salud/data/CuentaRepository.kt`
- `app/src/main/java/cl/cmq/salud/data/local/DocumentoLocalDataSource.kt`
- `app/src/main/java/cl/cmq/salud/data/local/RoomDocumentoLocalDataSource.kt`
- `app/src/main/java/cl/cmq/salud/di/AppContainer.kt`

### Modelos, sesión y reglas

- `app/src/main/java/cl/cmq/salud/domain/model/Usuario.kt`
- `app/src/main/java/cl/cmq/salud/domain/session/SesionActual.kt`
- `app/src/main/java/cl/cmq/salud/domain/permissions/PermisosPorPerfil.kt`
- `app/src/main/java/cl/cmq/salud/domain/validation/CatalogoCuentasDemo.kt`

### Pantallas y navegación modificadas

- `app/src/main/java/cl/cmq/salud/ui/navigation/AppDestinos.kt`
- `app/src/main/java/cl/cmq/salud/ui/navigation/AppNavHost.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/home/HomeScreen.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/home/HomeViewModel.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/login/LoginScreen.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/login/LoginViewModel.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/cuentas/CuentasScreen.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/cuentas/CuentasViewModel.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/carga/CargaDocumentoScreen.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/carga/CargaUiState.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/carga/CargaViewModel.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/consulta/ConsultaViewModel.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/detalle/DetalleDocumentoScreen.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/detalle/DetalleUiState.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/detalle/DetalleViewModel.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/validacion/ValidacionViewModel.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/notificaciones/NotificacionesScreen.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/notificaciones/NotificacionesViewModel.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/auditoria/AuditoriaScreen.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/auditoria/AuditoriaViewModel.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/reportes/ReportesScreen.kt`
- `app/src/main/java/cl/cmq/salud/ui/screens/reportes/ReportesViewModel.kt`
- `README.md`

## 8. Decisiones, supuestos y límites conocidos

1. **Room en lugar de SharePoint:** documentos y metadatos se guardan localmente. No se implementó sincronización, almacenamiento central, consulta a SharePoint ni correo Microsoft 365.
2. **Compatibilidad heredada:** el modelo/esquema todavía conserva el campo opcional `urlSharePoint` procedente del modelo anterior. No se utiliza en los flujos nuevos ni representa una integración activa.
3. **Duración excepcional:** 30 minutos por folio es un supuesto operativo añadido porque el requisito exige autorización previa pero no fija duración.
4. **Sesiones ya abiertas:** desactivar una cuenta impide próximos inicios de sesión, pero el MVP no vuelve a validar el estado de la cuenta en cada operación de una sesión ya abierta.
5. **Notificación:** los avisos son internos y persistentes en Room. No hay push ni correo; la generación de avisos por vencimiento ocurre al consultar/actualizar documentos en el data source, no mediante un servicio periódico en segundo plano.
6. **Reglas de acceso:** se implementan en código por perfil y centro. SYS puede asignar un perfil al crear una cuenta, pero no editar una matriz de permisos por operación desde una pantalla de configuración.
7. **Monitoreo y perfiles TIC:** no se añadió un panel completo de métricas operativas ni una vista TIC de matriz vigente de perfiles/permisos. La auditoría e incidentes entregan parte de la observabilidad requerida, no sustituyen esos paneles.
8. **Reportes:** son conteos agregados. No se añadieron exportación, filtros temporales arbitrarios, reportes descargables ni un historial de procesos separado.
9. **Adjuntos:** Room persiste metadatos y la URI/ruta local del adjunto; esto no es una copia sincronizada ni un repositorio compartido entre dispositivos.
10. **Datos de demostración:** las cuentas, nombres y documentos precargados son ficticios. La autenticación no está conectada a un proveedor institucional.

## 9. Verificación

- Antes de esta revisión, `:app:compileDebugKotlin` compilaba y la aplicación se instaló y abrió en el emulador integrado **Medium Phone API 37.0** hasta mostrar el inicio de sesión.
- Después de las correcciones se ejecutó `:app:compileDebugKotlin` correctamente; KSP exportó `app/schemas/cl.cmq.salud.data.room.database.CmqSaludDatabase/9.json`.
- No se ejecutó la suite de pruebas.


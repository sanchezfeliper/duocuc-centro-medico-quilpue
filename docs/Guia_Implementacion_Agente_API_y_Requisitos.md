# Guía de implementación para un agente

## CMQ Salud: API, permisos y flujos documentales

Esta guía entrega el contexto y las instrucciones para que un agente de programación implemente las brechas de los requisitos funcionales RF01–RF25 en el proyecto Android CMQ Salud. También describe cómo integrar una API REST con Retrofit siguiendo la arquitectura existente.

## 1. Objetivo y resultado esperado

Implementar las funcionalidades pendientes de forma incremental, verificable y compatible con la app actual. La primera integración de red puede ser una lectura GET de demostración, pero el resultado final debe mantener los documentos de CMQ en servicios y datos de prueba autorizados para el proyecto.

El agente debe:

- inspeccionar el estado y las convenciones del repositorio antes de editar;
- conservar el flujo actual de Compose → ViewModel → Repository → fuente de datos;
- agregar una fuente remota detrás del Repository, manteniendo Room como almacenamiento local/cache;
- implementar y verificar una funcionalidad vertical a la vez;
- preservar datos ficticios y el control de acceso por mínimo privilegio;
- documentar dependencias, decisiones de contrato API, limitaciones y pruebas ejecutadas.

No asumir que existe un backend institucional, URL productiva, esquema JSON, proveedor de identidad ni cuenta de SharePoint. Si la tarea depende de alguno de esos contratos y no está disponible, implementar la interfaz local y los dobles de prueba, dejar documentado el bloqueo concreto y no inventar un endpoint productivo.

## 2. Estado actual del proyecto

Proyecto Android Kotlin/Jetpack Compose con MVVM. Las piezas centrales actuales son:

- `app/src/main/java/cl/cmq/salud/ui/screens/`: pantallas y ViewModels;
- `app/src/main/java/cl/cmq/salud/domain/model/`: modelos como `Documento`, `Usuario`, `Bitacora` y `Notificacion`;
- `app/src/main/java/cl/cmq/salud/domain/permissions/PermisosPorPerfil.kt`: reglas de acceso actuales;
- `app/src/main/java/cl/cmq/salud/data/DocumentRepository.kt`: acceso de los ViewModels a documentos;
- `app/src/main/java/cl/cmq/salud/data/local/`: interfaz e implementación local;
- `app/src/main/java/cl/cmq/salud/data/room/`: DAO, entidades y base Room;
- `app/src/main/java/cl/cmq/salud/di/AppContainer.kt`: composición manual de dependencias;
- `gradle/libs.versions.toml`: catálogo de dependencias;
- `app/src/main/AndroidManifest.xml`: ya declara `android.permission.INTERNET`.

La app actual es un MVP local con cuentas ficticias ADM y FUN. El funcionario consulta su expediente; ADM puede revisar y operar sobre cualquier RUT. Los perfiles JEF, RRHH, SYS y TIC están en el modelo, pero no tienen permisos operativos. Existe carga/consulta/revisión local, pero no administración real de cuentas, historial protegido, auditoría persistente, notificaciones reales ni sincronización con SharePoint.

Antes de programar, comparar esta guía con `README.md`, `docs/02_Requerimientos.md` y `docs/03_Alcance.md`: algunos requisitos nuevos exceden el alcance documentado del MVP. No borrar decisiones ni datos del usuario para “limpiar” el repositorio. No crear commits, ramas, push o PR a menos que la tarea lo solicite expresamente.

## 3. Reglas de arquitectura

### 3.1 Flujo de datos

```text
Compose → ViewModel → Repository → RemoteDataSource → ApiService/Retrofit → API
                                  ↘ LocalDataSource → Room
```

- Compose solo observa `UiState` y envía eventos al ViewModel.
- ViewModel coordina acciones con `viewModelScope`, sin conocer Retrofit ni Room.
- Repository decide cómo combinar datos remotos y locales; no debe contener código de UI.
- `ApiService` declara contratos HTTP, no reglas de negocio.
- DTOs representan el JSON remoto. No reutilizar automáticamente entidades Room o modelos de dominio como DTOs.
- Mapear DTO ↔ dominio en la capa de datos. Mapear dominio ↔ entidad local en la capa Room existente.
- Las funciones de red deben ser `suspend`; la UI no debe bloquearse mientras espera.
- Usar el patrón de inyección manual del `AppContainer` ya existente. No agregar Hilt ni otro framework de DI como parte de esta tarea sin una necesidad aprobada.

### 3.2 Red y caché local

La integración de red no debe eliminar Room. Para operaciones de lectura, acordar una política clara: cargar desde Room al entrar, actualizar desde la API y guardar una copia local cuando el backend esté disponible. Exponer en `UiState` si corresponde carga, contenido local, sincronización, error y reintento.

No llamar a JSONPlaceholder para consultar, guardar o simular expedientes reales de CMQ. JSONPlaceholder sirve para aprender Retrofit con datos ficticios genéricos; no es el backend del proyecto y no implementa permisos, solicitudes ni documentos CMQ. Para una demo temporal, aislar su endpoint de la lógica de producción y rotularla como datos de práctica.

### 3.3 Seguridad y permisos

- Los permisos de la app mejoran la experiencia, pero el servidor debe volver a autorizar cada petición. Ocultar botones o rutas no protege la API.
- No confiar en el perfil/RUT enviado por el cliente para conceder acceso. El backend debe derivar la identidad de una sesión/token válido y comprobar el ámbito (centro/unidad/funcionario).
- No enviar documentos o datos sensibles a un servidor de práctica, logs, crash reports ni ejemplos públicos.
- No incluir contraseñas, secretos, tokens productivos ni URLs privadas en el repositorio. Configurar el host por `BuildConfig`/configuración de entorno y dejar valores de desarrollo inocuos.
- Mantener HTTPS en entornos reales. No habilitar tráfico HTTP en claro como solución a errores de conexión.
- Los accesos excepcionales a expedientes deben exigir autorización, justificación y evento de auditoría verificable.

## 4. Diccionario breve para el agente

| Término | Significado y uso en este proyecto |
|---|---|
| Cliente | La app Android que solicita datos o acciones. |
| Servidor / backend | Servicio remoto que valida la solicitud, aplica reglas y responde. |
| API / REST | Contrato de comunicación; REST organiza recursos por rutas y métodos HTTP. |
| Base URL | Dirección raíz del backend, configurada por entorno y terminada en `/`. |
| Endpoint | Ruta del recurso, por ejemplo `documentos/{id}`. La ruta real debe acordarse con backend. |
| Request / response | Mensaje enviado y respuesta recibida; puede incluir JSON o un error HTTP. |
| JSON / DTO | Formato de intercambio / clase de transporte que representa ese JSON. |
| Retrofit / `ApiService` | Cliente HTTP / interfaz Kotlin con anotaciones como `@GET` y `@POST`. |
| Converter / Gson | Adaptador que convierte JSON a DTO y viceversa. |
| `suspend` / coroutine | Operación suspendible / ejecución asíncrona para no bloquear la interfaz. |
| Repository | Capa que abstrae si los datos vienen de Room, red o ambas fuentes. |
| `UiState` / `StateFlow` | Datos de pantalla / flujo observable que notifica cambios al Compose. |
| Prueba unitaria / mock | Comprobación aislada de una regla / dependencia falsa controlada por el test. |

GET consulta datos; POST crea o envía; PATCH/PUT actualiza; DELETE elimina. No usar DELETE físico en documentos auditables, salvo que el contrato institucional defina retención y trazabilidad compatibles con RF22.

## 5. Integración Retrofit: patrón requerido

### 5.1 Dependencias

El proyecto centraliza versiones en `gradle/libs.versions.toml`. Si Retrofit se incorpora:

1. Añadir las coordenadas a `[versions]`/`[libraries]` y referenciarlas desde `app/build.gradle.kts` con `libs...`.
2. Añadir Retrofit y un converter JSON compatible. No duplicar versiones ni editar dependencias sin revisar compatibilidad con Kotlin, Gradle y Android Gradle Plugin actuales.
3. Las versiones Retrofit 3.0.0, Lifecycle 2.11.0 y Mockito-Kotlin 6.4.0 de la guía de EA3 son referencias, no una instrucción para bajar versiones existentes. Verificar la versión estable y compatibilidad al momento de implementar.
4. No agregar Mockito solo por seguir el tutorial: el proyecto ya usa JUnit y repositorios/fuentes falsos por constructor. Reutilizar el patrón que ya existe, salvo que el cambio justifique otra herramienta.

El permiso `INTERNET` ya está declarado en el Manifest. No agregarlo por segunda vez.

### 5.2 Componentes y límites

Crear solo lo que la primera historia requiera, siguiendo nombres existentes; una estructura posible:

```text
data/remote/ApiService.kt
data/remote/RetrofitClient.kt
data/remote/dto/DocumentoDto.kt
data/remote/DocumentoRemoteDataSource.kt
data/DocumentRepository.kt        # integrar detrás de métodos existentes
```

No crear una pantalla `Todo` como funcionalidad de CMQ. Para validar el transporte se puede usar un test o una pantalla técnica temporal que no quede mezclada con los flujos de usuarios.

Interfaz de ejemplo, solo cuando exista contrato de backend:

```kotlin
interface DocumentoApiService {
    @GET("documentos")
    suspend fun listarDocumentos(
        @Query("funcionarioId") funcionarioId: String? = null
    ): Response<List<DocumentoDto>>
}
```

La forma exacta de parámetros, autenticación, paginación y respuesta debe salir de OpenAPI/documentación del backend. No asumir que `funcionarioId` es el nombre real del filtro. Mantener rutas relativas y `baseUrl` con `/` final.

Para una solicitud HTTP no exitosa, distinguir respuesta con error HTTP de excepción de transporte. Convertirlas a errores de dominio/UI claros y no exponer trazas, tokens ni cuerpos sensibles al usuario. La pantalla debe ofrecer reintento cuando sea pertinente.

## 6. Contrato de API antes de producción

Solicitar o documentar estos elementos antes de conectar flujos reales:

- `baseUrl` de desarrollo y producción, TLS y política de certificados;
- esquema OpenAPI o ejemplos JSON de request/response;
- identidad y autenticación (login, renovación, expiración y cierre de sesión);
- códigos HTTP y formato de error común;
- reglas de autorización del servidor por rol y ámbito institucional;
- paginación, filtros, orden y límites de consulta;
- límites de tamaño/formato para archivos y flujo de descarga;
- semántica de versiones, aprobación, rechazo y auditoría;
- entorno seguro para datos ficticios.

Rutas de referencia para conversar con el backend (propuesta, no contrato aprobado):

| Recurso | Operaciones posibles | Requisitos relacionados |
|---|---|---|
| `/usuarios` | GET/POST/PATCH/activación | RF01–RF06 |
| `/documentos` | GET/POST/PATCH/metadatos/descarga | RF07–RF11, RF15–RF22 |
| `/solicitudes` | GET/POST/PATCH/decisión/observación | RF12–RF20 |
| `/notificaciones` | GET/marcar leída | RF13 |
| `/reportes` | GET por ámbito autorizado | RF10, RF14, RF25 |
| `/auditoria` | GET acotado a auditoría | RF21–RF24 |

No codificar estas rutas como definitivas hasta validarlas con el responsable del backend. No guardar contenido documental sensible en JSONPlaceholder.

## 7. Plan de trabajo por etapas

Cada etapa debe ser un cambio pequeño que compile y tenga pruebas de su regla principal. No continuar acumulando funcionalidades si la etapa actual deja errores.

### Etapa 0 — Reconocimiento y línea base

1. Revisar `AGENTS.md`, `README.md`, alcance, modelos, permisos, Room, Repository, ViewModels y estado de Git.
2. Identificar cambios preexistentes y no sobrescribirlos.
3. Revisar comandos/build configurados. Registrar el resultado de la compilación y pruebas existentes si la tarea autoriza verificarlas; separar fallas previas de fallas nuevas.
4. Confirmar el alcance funcional deseado y si hay backend disponible. Si no lo hay, diseñar interfaces y dobles locales; no simular autorización real con un endpoint público.

### Etapa 1 — Cliente HTTP y GET de lectura

1. Añadir Retrofit/converter al catálogo de versiones.
2. Construir Retrofit desde configuración de entorno, no desde Compose o ViewModel.
3. Crear DTO para el JSON acordado, servicio `ApiService`, fuente remota y mapeador.
4. Inyectar la fuente remota a Repository mediante `AppContainer` o constructor.
5. Hacer un GET de datos ficticios y representar carga, resultado vacío, datos, fallo HTTP, fallo de red y reintento.
6. Probar ViewModel/Repository con fake controlado sin red; probar la serialización/mapeo con JSON de muestra.
7. No sustituir silenciosamente la fuente Room: mostrar y documentar estrategia de caché.

### Etapa 2 — Lectura de documentos y ámbitos

1. Agregar GET de expedientes con filtros soportados por el backend.
2. El perfil FUN solo puede cargar su expediente; nunca aceptar un RUT arbitrario desde UI para ese perfil.
3. JEF/ADM/RRHH deben consultar solo ámbitos asignados; el servidor debe verificar cada acceso.
4. Clasificar licencias médicas y documentos sensibles y definir permiso por función antes de exponerlos.
5. Guardar cache local con datos mínimos necesarios, respetando logout y política de retención.

### Etapa 3 — Cuentas y matriz de permisos

1. Reemplazar las cuentas hardcodeadas únicamente cuando el backend de autenticación esté disponible.
2. Implementar ciclo de cuenta: alta, activación/desactivación, cambio de perfil/ámbito y revocación.
3. Autorizar altas según regla acordada con RRHH; no permitir que un usuario se asigne a sí mismo roles elevados.
4. Revisar permisos cuando cambia cargo, centro, dependencia o situación contractual.
5. Separar `SYS` (configuración) de permisos documentales. Una cuenta administrativa no recibe automáticamente acceso a expedientes.
6. Implementar cada control en dominio/UI y pedir autorización del servidor en cada operación.

### Etapa 4 — Solicitudes de modificación y versiones

1. Modelar solicitud con solicitante, recurso, versión vigente, propuesta, estado, revisor, fecha, motivo y observaciones.
2. Contacto u otros campos aprobados para edición directa se actualizan en línea y generan un evento de auditoría.
3. Cambios oficiales/documentales crean solicitud `PENDIENTE_REVISION`; no reemplazan el valor vigente.
4. Aprobación promueve la propuesta a vigente y archiva la versión anterior.
5. Rechazo mantiene versión anterior, exige motivo, notifica y permite corregir/re-enviar.
6. Eliminar reemplazo físico por baja lógica/retención conforme al contrato y a RF22. Registrar quién y por qué.

### Etapa 5 — Auditoría, notificaciones y reportes

1. Registrar eventos desde la capa de casos de uso/Repository para accesos, cargas, cambios, decisiones y descargas.
2. Los eventos deben ser append-only desde las capacidades de la app; solo perfiles autorizados consultan auditoría.
3. Implementar notificaciones dentro de la app primero; push/correo requieren backend y entorno de pruebas configurado.
4. Agregar reportes de vencimiento/cumplimiento agregados por ámbito autorizado.
5. Expedientes individuales en reportes requieren permiso funcional expreso y justificación registrada.
6. Los accesos excepcionales documentales deben generar autorización, motivo y auditoría antes de servir el archivo.

### Etapa 6 — Archivos y SharePoint

1. Acordar si la app envía archivo al backend o recibe una URL temporal para almacenamiento; nunca dejar URLs públicas permanentes de documentos sensibles.
2. Implementar subida multipart/descarga segura solo con el contrato acordado, límites y autorización del servidor.
3. Mantener metadatos y referencia remota en el dominio; no duplicar archivos sin una política explícita.
4. Tratar errores, reintentos e interrupciones de carga sin mostrar éxito antes de confirmar persistencia remota.
5. La integración de SharePoint/Microsoft 365 debe ejecutarse en tenant/cuenta sandbox del proyecto. Sin credenciales sandbox, dejar el adaptador y fake probados, sin afirmar que la integración real funciona.

## 8. Matriz de cobertura y criterios de aceptación

Usar esta matriz en la entrega del agente. “Parcial” exige evidencia de la parte terminada y lista de faltantes.

| Requisitos | Criterio mínimo verificable |
|---|---|
| RF01–RF05 | Administrador autorizado crea/activa/desactiva usuarios y actualiza perfil/ámbito; cambios contractuales disparan revisión de permisos. |
| RF06 | Operaciones consultar/cargar/actualizar/descargar/validar/aprobar/rechazar se bloquean por rol y función en cliente y servidor. |
| RF07–RF09 | FUN consulta solo propios; jefatura/administración solo ámbito asignado; acceso administrativo no excede la asignación. |
| RF10 y RF14 | RRHH administra expedientes, documentación, solicitudes, vencimientos y reportes conforme al permiso. |
| RF11 | Usuario sin autorización no puede recuperar licencia médica ni dato sensible, incluso invocando endpoint directamente. |
| RF12–RF14 | Flujo solicitud, observación, derivación y decisión genera notificación y estado consultable. |
| RF15–RF20 | Cambios directos autorizados dejan trazabilidad; oficiales quedan pendientes; aprobación versiona; rechazo conserva vigente y permite reenvío. |
| RF21–RF22 | Historial consultable por permisos, con eventos no editables/eliminables por usuarios ordinarios. |
| RF23–RF24 | SYS administra configuración sin acceso documental implícito; auditoría TI y acceso excepcional requieren motivo y registro. |
| RF25 | Supervisor ve indicadores/trazabilidad de su ámbito; consulta individual exige permiso y justificación auditada. |
| API / estados de red | UI muestra carga, datos, vacío, error HTTP y error de conexión; hay reintento y pruebas sin depender de Internet. |
| Almacenamiento local | Caché definida, coherente con remoto, sin perder el flujo actual ni datos autorizados al cambiar sesión. |

Cada entrega debe incluir: archivos cambiados, requisito cubierto, comportamiento observable, pruebas agregadas/ejecutadas y limitaciones restantes. No marcar requisito como implementado solo porque exista un modelo de datos, una ruta de navegación o un botón.

## 9. Pruebas recomendadas para quien implemente

Agregar pruebas unitarias de forma incremental (no ejecutar ni declarar resultados sin haberlas corrido):

- DTO JSON válido, campos ausentes/null y estados desconocidos;
- mapeo DTO → dominio y dominio → Room;
- GET exitoso, lista vacía, HTTP 401/403/404/500, timeout y sin conexión;
- Repository con fuente remota exitosa, Room cache, fallo remoto y datos locales;
- ViewModel emite `cargando → datos` y `cargando → error`, y permite reintentar;
- permisos: propio vs ajeno, ámbito asignado vs no asignado y documento sensible;
- modificación pendiente conserva vigente; aprobar versiona; rechazar guarda motivo y mantiene lo previo;
- historial append-only y auditoría de accesos/descargas;
- logout no deja accesible sesión/caché perteneciente a otra identidad.

No usar tests que llamen a Internet pública en la suite JVM. Usar fakes, respuestas JSON locales o MockWebServer si se incorpora como dependencia de prueba justificada.

## 10. Instrucción breve lista para copiar a un agente

> Implementa las funcionalidades pendientes de CMQ Salud usando `docs/Guia_Implementacion_Agente_API_y_Requisitos.md` y la matriz de cobertura RF01–RF25. Primero inspecciona el repositorio y sus cambios existentes; conserva MVVM, `DocumentRepository`, Room y `AppContainer`. Trabaja en etapas pequeñas. Si agregas Retrofit, usa DTOs, una fuente remota y mapeadores en la capa de datos; no llames red desde Compose/ViewModel. No uses JSONPlaceholder para datos de CMQ ni inventes endpoints/backend/auth. Si falta el contrato remoto, deja una interfaz y fake probados e informa el bloqueo. Implementa control por ámbito, sensibilidad, solicitudes de cambios, versiones, auditoría y notificaciones con autorización del servidor como requisito. No realices commits/push ni borres datos. Agrega pruebas de la lógica nueva y al final reporta requisitos cubiertos, archivos cambiados, comandos ejecutados y limitaciones reales.

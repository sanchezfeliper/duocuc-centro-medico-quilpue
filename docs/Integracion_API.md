# Integración de API — CMQ Salud

## Estado

La aplicación conserva Room como fuente local y ofrece un límite `DocumentoRemoteDataSource` detrás de `DocumentRepository`. El transporte Retrofit 3.0.0 y el conversor Gson están agregados; `RetrofitClient` solo se crea cuando el host se configura explícitamente. Por defecto `CMQ_API_BASE_URL` está vacío, por lo que no se instancia Retrofit ni se hacen solicitudes. El límite de repositorio diferencia respuestas HTTP, fallas de transporte y contrato no configurado. Hay pruebas JVM con datos ficticios; no llaman a Internet.

No se define todavía una interfaz Retrofit de endpoints, un host de demostración ni DTOs CMQ porque el proyecto no tiene URL, autenticación ni esquema JSON aprobados. Las rutas de referencia de la guía no son un contrato y no se compilan como endpoints definitivos. La app sigue usando Room para sus pantallas existentes.

Para configurar un host sandbox aprobado al compilar, se puede pasar `-PcmqApiBaseUrl=https://<host-aprobado>/` o definir `cmqApiBaseUrl` en `~/.gradle/gradle.properties`. La URL debe usar HTTPS, terminar en `/` y no contener credenciales, query strings ni tokens. Dejarla vacía mantiene la integración apagada. No se debe activar un host antes de agregar el `ApiService`, autenticación y DTOs acordados.

## Contrato pendiente para habilitar un adaptador Retrofit

Antes de implementar el adaptador, el responsable del backend debe entregar:

- URL de desarrollo y producción con TLS;
- OpenAPI o ejemplos JSON, incluyendo errores, paginación y filtros;
- autenticación, expiración y renovación de sesión;
- ámbitos de autorización que aplica el servidor;
- identificadores y reglas de sincronización/cache de documentos;
- datos ficticios y entorno sandbox autorizados.

El endpoint debe derivar identidad y ámbito desde la sesión autenticada. `DocumentoRemoteDataSource` no recibe RUT ni perfil proporcionado por la UI. Al agregar el adaptador, DTOs, Retrofit y mapeadores pertenecen a `data/remote`; no se deben pasar modelos Room a través de HTTP.

## Siguiente incremento

Con el contrato acordado, implementar DTOs y servicio Retrofit, mapear respuestas a dominio, integrar una política explícita de lectura/red/cache, exponer estados de carga/error/reintento en la pantalla correspondiente y probarlo con respuestas locales o un servidor de prueba en localhost. No enviar documentos reales a servicios públicos ni registrar cuerpos sensibles en logs.

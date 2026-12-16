# CMQ Salud Backend

Servicio de pruebas separado de la app Android. Room sigue guardando la copia local en cada teléfono; este servicio usa PostgreSQL compartido y Google Cloud Storage para adjuntos en el entorno desplegado.

## Endpoints

- `POST /v1/auth/login`: valida RUT/contraseña y devuelve JWT de 30 minutos. Contraseñas BCrypt.
- `GET /v1/documents`: `FUN` ve lo propio; `ADM` y `JEF` ven su centro; `RRHH` ve todos. `SYS`, `TIC` y `SUP` no obtienen expedientes por esta ruta. Documentos sensibles quedan limitados a `RRHH`.
- `POST /v1/documents` (multipart): carga PDF/JPG/PNG de hasta 20 MB; `FUN` solo puede subir para su RUT, `ADM` dentro de su centro y `RRHH` puede cargar para otra persona.
- `GET /v1/documents/{id}/file`: verifica el mismo ámbito antes de entregar el archivo.
- `PATCH /v1/documents/{id}/review`: `JEF` revisa su centro y `RRHH` cualquier centro; exige comentario.
- `GET/POST /v1/accounts`: listado y creación de cuentas solo para `SYS`.
- `GET /actuator/health`: estado del servicio.

La especificación está en `openapi.yaml`. Las migraciones SQL crean cuentas y documentos. Los adjuntos se guardan con una clave aleatoria; nunca se usa el nombre enviado por el cliente como ruta de almacenamiento.

## Levantar para desarrollo

1. Copia `.env.example` a `.env`, cambia todas las claves y genera un secreto JWT aleatorio de al menos 32 bytes en Base64.
2. Desde esta carpeta ejecuta `docker compose up --build`.
3. La API local queda en `http://localhost:8080`; `SYS` se crea con las variables `CMQ_BOOTSTRAP_SYS_RUT` y `CMQ_BOOTSTRAP_SYS_PASSWORD`. Desde esa cuenta crea el resto de las cuentas.
4. Para que el Android debug apunte al servicio, compílalo con `-PcmqApiBaseUrl=https://<host-HTTPS>/`. Android no permite HTTP sin TLS en la URL institucional configurada.

Compose guarda PostgreSQL y archivos en volúmenes locales. En Cloud Run selecciona el perfil `gcs`, configura `CMQ_GCS_BUCKET`, asigna al service account permiso para acceder al bucket y entrega `SPRING_DATASOURCE_URL`, usuario y contraseña de PostgreSQL mediante Secret Manager. La base y el bucket deben existir antes del despliegue.

## Despliegue de prueba

`Dockerfile` genera una imagen del servicio compatible con Cloud Run; configura la URL JDBC del PostgreSQL gestionado, los secretos JWT/bootstrap, el bucket y `SPRING_PROFILES_ACTIVE=gcs`. Cloud Run asigna la URL HTTPS cuando se publica la revisión. Aún no hay proyecto Google Cloud ni URL de prueba asociada a este repositorio.

La integración Android realiza login remoto cuando se configura `cmqApiBaseUrl`, luego consulta `/v1/documents` al pulsar **Buscar**. Los datos del servidor se muestran separados de la lista Room local. La carga/revisión desde Android y la sincronización/importación de las filas y archivos que ya están en Room aún requieren su flujo de cliente; el backend ya expone esos endpoints.

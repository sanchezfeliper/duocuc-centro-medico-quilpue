# Integración de API — CMQ Salud

## Estado

Al configurar `cmqApiBaseUrl`, el login usa `POST /v1/auth/login` y al pulsar **Buscar** en Expediente la app consulta `GET /v1/documents` con el JWT recibido. Los documentos remotos se muestran separados de Room. Sin URL configurada, sigue disponible el flujo local existente.

El backend de pruebas y su contrato viven en `backend/`; ofrece PostgreSQL, JWT, permisos por perfil/centro y almacenamiento de archivos local en Compose o GCS con el perfil `gcs`. Este backend aún es un entorno de prueba; la URL HTTPS se genera al desplegarlo en un proyecto cloud.

### Contrato de documentos

`GET /v1/documents` responde `200 application/json` con una lista como esta:

```json
[
  {
    "id": 71,
    "ownerRut": "18.765.432-7",
    "uploadedByRut": "18.765.432-7",
    "fileName": "certificado.pdf",
    "fileType": "PDF",
    "status": "PENDIENTE",
    "uploadedAt": "2026-12-01",
    "description": "Documento de prueba",
    "category": "CAPACITACION",
    "assignedCenter": "CESFAM Centro",
    "contentType": "application/pdf",
    "reviewComment": null
  }
]
```

Los únicos formatos reconocidos son `PDF`, `JPG` y `PNG`; `status` debe corresponder a un estado conocido por la app. El mapper conserva `ownerRut` y `uploadedByRut` como identidades del contrato remoto. La respuesta remota se presenta aparte y no se guarda en Room.

## Usar un mock server de Postman

1. En Postman crea una colección y agrega `POST /v1/auth/login` y `GET /v1/documents`.
2. Guarda un ejemplo para login con la forma `{ "accessToken":"token-demo", "expiresIn":1800, "rut":"18.765.432-7", "fullName":"Usuario de prueba", "email":"", "profile":"FUN", "assignedCenter":null }`. Guarda otro ejemplo `200 application/json` para el GET con el JSON anterior. El mock devuelve ejemplos estáticos; ese login no autentica credenciales.
3. Crea un mock server desde esa colección y copia su URL base, por ejemplo `https://abc123.mock.pstmn.io/`. Para esta app debe ser público: esta demo no envía claves de Postman y una clave privada no debe compilarse dentro de una app.
4. En `%USERPROFILE%\.gradle\gradle.properties`, agrega la URL base:

   ```properties
   cmqApiBaseUrl=https://abc123.mock.pstmn.io/
   ```

   O pásala como propiedad al compilar:

   ```powershell
   .\gradlew.bat :app:installDebug -PcmqApiBaseUrl="https://abc123.mock.pstmn.io/"
   ```

   Reemplaza el host por el que copiaste desde Postman y conserva la `/` final. Si cambias el servidor, recompila e instala `debug` con la nueva URL.

5. Al iniciar sesión, la app llama al endpoint de login; **Buscar** envía el token al GET. Para probar el backend real, usa un JWT obtenido de `/v1/auth/login` como `Authorization: Bearer <token>` en Postman. El mock estático solo valida el flujo de respuesta, no autenticación.

La URL debe ser HTTPS y no contener credenciales, query strings ni tokens. El mock público solo debe contener cuentas y documentos ficticios.

### Usar el backend local desde el emulador Android

Con Docker Compose ejecutándose en el PC, el emulador Android accede al `localhost` del PC mediante `10.0.2.2`. Para evitar un túnel en pruebas locales, instala el build `debug` con:

```powershell
.\gradlew.bat :app:installDebug "-PcmqApiBaseUrl=http://10.0.2.2:8080/"
```

El cliente acepta HTTP solo para ese host y puerto en `debug`; `release` sigue requiriendo HTTPS. En un teléfono físico, `localhost` apunta al teléfono, no al PC.

## Persistencia actual y sincronización pendiente

Room conserva los datos locales. Los datos que ya estaban en cada teléfono no se copian automáticamente a PostgreSQL y sus adjuntos siguen en el almacenamiento privado del dispositivo. Para migrarlos hace falta una sincronización autenticada que suba cada archivo y confirme el registro en servidor; esa carga masiva todavía no está implementada.

## Pruebas locales

`DocumentoDemoApiServiceTest` usa MockWebServer en localhost para verificar método y ruta, mapeo JSON, lista vacía, error HTTP e identificadores de estado desconocidos. No necesita Postman, backend externo ni Internet.

## Publicación

El backend se empaqueta como contenedor en `backend/`. Para obtener una URL HTTPS real hace falta un proyecto Google Cloud con PostgreSQL, bucket y credenciales de despliegue; el repositorio todavía no contiene esa cuenta/proyecto. No se deben cargar datos reales en el mock de Postman.

# Implementación de RF01–RF25 — CMQ Salud

## Alcance y decisiones

Esta entrega mantiene Room como almacenamiento local y no agrega SharePoint ni sincronización remota. Se conservan los perfiles FUN, ADM, JEF, RRHH, SYS, TIC y SUP existentes. SYS administra cuentas; RR. HH. resuelve cambios oficiales; Jefatura revisa documentos no sensibles de su centro; el acceso TIC/SUP al contenido exige aprobación excepcional por documento.

La aplicación sigue siendo un MVP local. Las cuentas de demostración y la autorización en el cliente no equivalen a autenticación institucional ni a controles de servidor.

## Requisitos implementados

| RF | Cambio y lugar principal |
|---|---|
| RF01–RF02 | Alta, activación y desactivación de cuentas en `CuentasScreen`/`CuentaRepository`; se impide desactivar la sesión SYS activa. |
| RF03, RF05–RF06 | SYS puede actualizar perfil, centro y contrato. RR. HH. sincroniza centro/contrato/estado de la cuenta al aprobar cambios laborales. `PermisosPorPerfil` aplica el mínimo privilegio y los ámbitos en lectura/revisión. |
| RF04 | Tipos documentales se mantienen configurables desde el catálogo actual. La matriz de acceso por perfil permanece definida en código y no es editable desde la app. |
| RF07–RF11 | Expediente propio; alcance de ADM/JEF por centro; RR. HH. global; categorías sensibles filtradas en consulta, detalle, revisión y reportes. Acceso excepcional a TIC/SUP sigue limitado a autorización individual. |
| RF12–RF13 | Bandeja documental con aprobación, rechazo y solicitud de corrección; cambios oficiales con decisión RR. HH., observación de rechazo, historial de estado y notificación local al solicitante. |
| RF14 | Reportes de estado y vencimiento desde documentos actuales; el acceso depende del perfil y los documentos sensibles se excluyen salvo RR. HH. |
| RF15–RF20 | Correcciones documentales se guardan como nuevas versiones pendientes. La versión aprobada permanece vigente mientras se revisa; al aprobar la nueva, pasa a vigente y la anterior queda histórica. Los cambios de datos oficiales se aplican solo tras aprobación. |
| RF16 | Correo de contacto se actualiza directamente con validación de formato y auditoría. |
| RF21–RF22 | Solicitudes guardan solicitante, objeto, valor anterior/propuesto, motivo, estado, fechas, revisor y observación. Las filas de auditoría se insertan; el flujo de usuario no expone edición/borrado del historial. Los documentos retirados se archivan en vez de eliminarse físicamente. |
| RF23–RF25 | SYS administra cuentas sin permiso de contenido documental. TIC consulta auditoría y seguridad; SUP recibe indicadores agregados, sin acceso a expedientes individuales desde reportes. |

## Pantallas relacionadas

- **Inicio → Solicitudes de cambios y datos de contacto:** proponer nombre, cargo, centro, contrato o situación contractual; actualizar correo de contacto; revisar estado e historial. RR. HH. ve la bandeja pendiente y decide.
- **Inicio → Cuentas de usuario:** crear y activar cuentas; cambiar perfil, centro o contrato; suspender y reactivar.
- **Expediente / Detalle:** filtrar documentos fuera del ámbito; mostrar categoría, estado, versión e historial; corregir mediante versión nueva.
- **Revisión:** Jefatura ve pendientes de su centro sin documentos sensibles; RR. HH. ve solicitudes institucionales.
- **Reportes:** totales de cumplimiento y vencimiento, acotados por centro en ADM/JEF y agregados para SUP.
- **Auditoría / Seguridad:** registros técnicos y autorización excepcional ya existentes.

## Persistencia y permisos

La migración Room 9→10 añade relación de versión, número de versión, indicador de versión vigente, archivo lógico y tabla `solicitud_cambio` con índices por solicitante, funcionario, estado y fecha. Las versiones y las solicitudes se conservan en el dispositivo. Se mantiene el flujo actual de permisos Android: archivos/cámara solo para carga y captura; no se agregan permisos de SharePoint o red.

## Límites conocidos antes de producción

- RF04 no permite editar dinámicamente reglas o permisos por perfil; sí permite administrar los perfiles asignados a cuentas y tipos documentales.
- La solicitud de cambio de documento se representa mediante el flujo de nueva versión, no como una fila independiente de `solicitud_cambio`.
- La asignación usa centro como ámbito; no se modela una jerarquía separada de dependencias/unidades.
- El alcance sigue siendo local al dispositivo: no hay sincronización entre dispositivos ni backend institucional.
- La contraparte debe confirmar la matriz definitiva de categorías sensibles y qué perfiles TIC/SUP tendrán acceso excepcional. La política actual restringe licencias y nombres de categoría/archivo con términos médicos o sensibles a RR. HH. y exige autorización para TIC/SUP.

## Verificación

No se ejecutaron compilación ni pruebas en esta actualización. La persona usuaria había indicado previamente que aún no quería compilar. La rama debe verificarse con el entorno Android Studio/Gradle antes de integrar.

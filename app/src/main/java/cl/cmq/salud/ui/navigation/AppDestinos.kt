// ui/navigation/AppDestinos.kt
package cl.cmq.salud.ui.navigation

/**
 * Rutas de navegacion de la app (Meta 5 / Meta 6).
 * La ruta de Detalle declara el argumento {idDocumento}: es el paso de
 * informacion entre pantallas exigido por la Meta 6 (Listado -> Detalle).
 */
sealed class AppDestinos(val route: String) {
    object Login : AppDestinos("login")
    object Home : AppDestinos("home")

    /** P05 Perfil: datos de la persona logueada (distinta del historial de documentos). */
    object Perfil : AppDestinos("perfil")
    object Notificaciones : AppDestinos("notificaciones")
    object Auditoria : AppDestinos("auditoria")
    object Cuentas : AppDestinos("cuentas")
    object Reportes : AppDestinos("reportes")
    object Tipos : AppDestinos("tipos")
    object Seguridad : AppDestinos("seguridad")
    object Solicitudes : AppDestinos("solicitudes")

    object Expediente : AppDestinos("expediente")
    object Carga : AppDestinos("carga")
    object Revision : AppDestinos("revision")
    object Detalle : AppDestinos("detalle/{idDocumento}") {
        /** Construye la ruta concreta con el documento seleccionado. */
        fun crearRuta(idDocumento: Int): String = "detalle/$idDocumento"
        const val ARG_ID = "idDocumento"
    }

    /**
     * Semana 10: edición de un documento existente. Reutiliza el formulario de
     * carga en modo edición, recibiendo el ID del registro por la ruta.
     */
    object EditarCarga : AppDestinos("carga/editar/{idDocumento}") {
        fun crearRuta(idDocumento: Int): String = "carga/editar/$idDocumento"
        const val ARG_ID = "idDocumento"
    }

    /** Envío de una corrección como una nueva versión pendiente de revisión. */
    object CorregirCarga : AppDestinos("carga/corregir/{idDocumento}") {
        fun crearRuta(idDocumento: Int): String = "carga/corregir/$idDocumento"
        const val ARG_ID = "idDocumento"
    }
}

// domain/permissions/PermisosPorPerfil.kt
package cl.cmq.salud.domain.permissions

import cl.cmq.salud.domain.model.EstadoDocumento
import cl.cmq.salud.domain.model.Perfil

/**
 * Matriz de permisos por perfil (RF-07 / RNF-04: mínimo privilegio).
 *
 * Las reglas viven en el dominio, no en las pantallas: los ViewModels y la
 * navegación las consultan, y cada operación sensible vuelve a validarlas
 * antes de ejecutarse (defensa en profundidad: ocultar un botón no es una
 * medida de seguridad).
 *
 * RR. HH. puede revisar los expedientes institucionales; Jefatura revisa solo
 * el centro asignado. ADM opera documentos del centro asignado y el Funcionario
 * consulta su propio expediente. Las operaciones de SYS/TIC
 * siguen limitadas a controles técnicos.
 */
object PermisosPorPerfil {

    fun puedeConsultarDocumentos(perfil: Perfil): Boolean =
        perfil in setOf(Perfil.FUN, Perfil.ADM, Perfil.JEF, Perfil.RRHH)

    fun puedeCargarDocumentos(perfil: Perfil): Boolean =
        perfil in setOf(Perfil.FUN, Perfil.ADM, Perfil.RRHH)

    /** Estados en los que el propio funcionario aún puede corregir o retirar su documento. */
    private val ESTADOS_CORREGIBLES_POR_FUNCIONARIO = setOf(
        EstadoDocumento.PENDIENTE,
        EstadoDocumento.PENDIENTE_CORRECCION
    )

    /** RF-12/RF-17: Jefatura y RR. HH. revisan las solicitudes de su ámbito. */
    fun puedeValidar(perfil: Perfil): Boolean = perfil == Perfil.JEF || perfil == Perfil.RRHH

    /** RF-12/RF-13: el funcionario consulta su expediente; no busca el de terceros. */
    fun puedeBuscarOtrosRuts(perfil: Perfil): Boolean =
        perfil == Perfil.ADM || perfil == Perfil.JEF || perfil == Perfil.RRHH

    /**
     * RF-08/RF-09: quién puede cargar un documento a nombre de OTRO funcionario.
     * El funcionario solo carga para sí mismo (el formulario fija su RUT).
     */
    fun puedeCargarParaOtroRut(perfil: Perfil): Boolean = perfil == Perfil.ADM || perfil == Perfil.RRHH

    /** Acceso a auditoría institucional o técnica. */
    fun veBitacora(perfil: Perfil): Boolean = perfil == Perfil.SYS || perfil == Perfil.TIC

    /** Acceso a la bandeja de revisión (P06): mismo criterio que [puedeValidar]. */
    fun veRevision(perfil: Perfil): Boolean = puedeValidar(perfil)

    fun puedeAdministrarCuentas(perfil: Perfil): Boolean = perfil == Perfil.SYS

    fun puedeConsultarReportes(perfil: Perfil): Boolean =
        perfil in setOf(Perfil.ADM, Perfil.JEF, Perfil.RRHH, Perfil.SUP)

    fun puedeConsultarHistorial(perfil: Perfil): Boolean =
        perfil in setOf(Perfil.JEF, Perfil.RRHH, Perfil.SYS, Perfil.TIC)

    /** Las licencias y categorías declaradas sensibles quedan restringidas a RRHH. */
    fun esDocumentoSensible(categoria: String?): Boolean =
        categoria.orEmpty().contains("licencia", ignoreCase = true) ||
            categoria.orEmpty().contains("sensible", ignoreCase = true) ||
            categoria.orEmpty().contains("médic", ignoreCase = true) ||
            categoria.orEmpty().contains("medic", ignoreCase = true) ||
            categoria.orEmpty().contains("diagnóstico", ignoreCase = true) ||
            categoria.orEmpty().contains("diagnostico", ignoreCase = true)

    /** Decide acceso a expedientes sin contar las autorizaciones excepcionales de TIC/SUP. */
    fun puedeVerDocumento(
        perfil: Perfil,
        rutDocumento: String,
        rutSesion: String,
        centroDocumento: String?,
        centroSesion: String?,
        categoria: String?,
        accesoExcepcionalAutorizado: Boolean = false
    ): Boolean {
        if (esDocumentoSensible(categoria) && perfil != Perfil.RRHH && !accesoExcepcionalAutorizado) return false
        return when (perfil) {
            Perfil.FUN -> rutDocumento.trim() == rutSesion.trim()
            Perfil.ADM, Perfil.JEF ->
                !centroSesion.isNullOrBlank() && centroDocumento == centroSesion
            Perfil.RRHH -> true
            Perfil.TIC, Perfil.SUP -> accesoExcepcionalAutorizado
            else -> false
        }
    }

    /** Jefatura decide cambios ordinarios de su centro; RRHH cambios oficiales globales. */
    fun puedeDecidirCambioOficial(perfil: Perfil): Boolean = perfil == Perfil.RRHH

    fun puedeDecidirSolicitudDeCentro(perfil: Perfil): Boolean =
        perfil == Perfil.JEF || perfil == Perfil.RRHH

    fun puedeSolicitarAccesoExcepcional(perfil: Perfil): Boolean =
        perfil == Perfil.TIC || perfil == Perfil.SUP

    /**
     * ¿Puede [perfil] editar el documento [rutDocumento] que hoy está en [estado]?
     *
     * La administración edita cualquier registro. El funcionario solo los
     * suyos, y únicamente mientras el documento siga en un estado corregible:
     * una vez aprobado, rechazado o vencido, la decisión de jefatura manda.
     */
    fun puedeEditarDocumento(
        perfil: Perfil,
        estado: EstadoDocumento,
        rutDocumento: String,
        rutSesion: String
    ): Boolean = when (perfil) {
        Perfil.ADM -> true
        Perfil.RRHH -> true
        Perfil.FUN -> esPropio(rutDocumento, rutSesion) && estado in ESTADOS_CORREGIBLES_POR_FUNCIONARIO
        else -> false
    }

    /** Mismo criterio que la edición: borrar es igual de destructivo que modificar. */
    fun puedeEliminarDocumento(
        perfil: Perfil,
        estado: EstadoDocumento,
        rutDocumento: String,
        rutSesion: String
    ): Boolean = puedeEditarDocumento(perfil, estado, rutDocumento, rutSesion)

    /** Normaliza antes de comparar para que espacios accidentales no den un falso "ajeno". */
    private fun esPropio(rutDocumento: String, rutSesion: String): Boolean =
        rutDocumento.trim() == rutSesion.trim()
}

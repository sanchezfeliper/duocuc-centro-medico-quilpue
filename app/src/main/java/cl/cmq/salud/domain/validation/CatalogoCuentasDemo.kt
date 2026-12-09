// domain/validation/CatalogoCuentasDemo.kt
package cl.cmq.salud.domain.validation

import cl.cmq.salud.domain.model.Perfil
import cl.cmq.salud.domain.session.SesionActual

/**
 * Cuentas de demostración del MVP (supuesto S-01: autenticación simulada).
 *
 * La identidad real vendrá del backend institucional; mientras no exista,
 * la app reconoce cuentas ficticias (RN-03) que determinan el perfil con
 * el que se entra. El RUT del funcionario coincide con el de la semilla
 * (SemillaDocumentos), para que al entrar como funcionario su expediente de
 * ejemplo ya exista en la base local.
 *
 * Las contraseñas son valores de demostración y viven solo aquí; ninguna
 * credencial real se almacena en el repositorio (RN-03).
 */
object CatalogoCuentasDemo {

    /** Cuenta administrativa ficticia, asignada a CESFAM Quilpué. */
    val ADMIN = CuentaDemo(
        sesion = SesionActual(
            rut = "12.345.678-9",
            nombreCompleto = "Maria Gonzalez",
            perfil = Perfil.ADM,
            correoInstitucional = "maria.gonzalez@cmq.cl",
            centroAsignado = "CESFAM Quilpué"
        ),
        password = "admin123"
    )

    /** Cuenta de funcionario: solo carga y consulta su propio expediente. */
    val FUNCIONARIO = CuentaDemo(
        sesion = SesionActual(
            rut = "18.765.432-7",
            nombreCompleto = "Juan Pérez",
            perfil = Perfil.FUN,
            correoInstitucional = "juan.perez@cmq.cl"
        ),
        password = "funcionario123"
    )

    /** Cuenta ficticia de RR. HH., responsable de la revisión documental. */
    val RECURSOS_HUMANOS = CuentaDemo(
        sesion = SesionActual(
            rut = "15.222.333-4",
            nombreCompleto = "Camila Rojas",
            perfil = Perfil.RRHH,
            correoInstitucional = "camila.rojas@cmq.cl"
        ),
        password = "rrhh123"
    )

    /** Cuenta ficticia de Jefatura para explorar la bandeja de revisión. */
    val JEFATURA = CuentaDemo(
        sesion = SesionActual(
            rut = "16.333.444-5",
            nombreCompleto = "Pedro Silva",
            perfil = Perfil.JEF,
            correoInstitucional = "pedro.silva@cmq.cl",
            centroAsignado = "CESFAM Quilpué"
        ),
        password = "jefatura123"
    )

    val ADMIN_SISTEMA = CuentaDemo(
        sesion = SesionActual(
            rut = "17.444.555-6",
            nombreCompleto = "Sofia Torres",
            perfil = Perfil.SYS,
            correoInstitucional = "sofia.torres@cmq.cl"
        ),
        password = "sistema123"
    )

    val CIBERSEGURIDAD = CuentaDemo(
        sesion = SesionActual(
            rut = "19.555.666-7",
            nombreCompleto = "Diego Fuentes",
            perfil = Perfil.TIC,
            correoInstitucional = "diego.fuentes@cmq.cl"
        ),
        password = "seguridad123"
    )

    val SUPERVISOR = CuentaDemo(
        sesion = SesionActual(
            rut = "20.666.777-8",
            nombreCompleto = "Valentina Mora",
            perfil = Perfil.SUP,
            correoInstitucional = "valentina.mora@cmq.cl"
        ),
        password = "supervisor123"
    )

    val cuentas: List<CuentaDemo> = listOf(ADMIN, FUNCIONARIO, RECURSOS_HUMANOS, JEFATURA, ADMIN_SISTEMA, CIBERSEGURIDAD, SUPERVISOR)

    /**
     * Resuelve las credenciales contra el catálogo de demostración.
     * El RUT se compara ya normalizado (sin espacios) y la contraseña de forma
     * literal. Devuelve la sesión lista para usar, o null si no hay coincidencia.
     */
    fun resolver(rut: String, password: String): SesionActual? {
        val rutNormalizado = rut.trim()
        return cuentas
            .firstOrNull { it.sesion.rut == rutNormalizado && it.password == password }
            ?.sesion
    }

    /**
     * Cuenta de demostración: la sesión que produce y su contraseña ficticia.
     * `descripcion` existe para mostrar una ayuda en pantalla sin exponer la clave.
     */
    data class CuentaDemo(
        val sesion: SesionActual,
        val password: String
    ) {
        val descripcion: String
            get() = "${sesion.perfil.nombre} · RUT ${sesion.rut}"
    }
}

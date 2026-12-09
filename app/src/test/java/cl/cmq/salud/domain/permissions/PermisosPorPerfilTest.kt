// test/cl/cmq/salud/domain/permissions/PermisosPorPerfilTest.kt
package cl.cmq.salud.domain.permissions

import cl.cmq.salud.domain.model.EstadoDocumento
import cl.cmq.salud.domain.model.Perfil
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Matriz de permisos por perfil (RF-07 / RNF-04). Regla pura del dominio:
 * no requiere Android, base de datos ni corrutinas.
 *
 * El RUT del funcionario de prueba coincide con la semilla para que la
 * propiedad del documento sea realista.
 */
class PermisosPorPerfilTest {

    private val rutFuncionario = "18.765.432-7"
    private val rutOtro = "12.345.678-9"

    @Test
    fun `licencias medicas solo son visibles para RRHH`() {
        assertTrue(PermisosPorPerfil.puedeVerDocumento(
            Perfil.RRHH, rutFuncionario, rutOtro, "CESFAM Quilpué", "CESFAM Quilpué", "Licencia médica"
        ))
        listOf(Perfil.FUN, Perfil.ADM, Perfil.JEF, Perfil.SYS, Perfil.TIC, Perfil.SUP).forEach { perfil ->
            assertFalse("$perfil no debe ver licencias", PermisosPorPerfil.puedeVerDocumento(
                perfil, rutFuncionario, rutFuncionario, "CESFAM Quilpué", "CESFAM Quilpué", "Licencia médica"
            ))
        }
    }

    @Test
    fun `jefatura y administrativo solo ven documentos no sensibles de su centro`() {
        assertTrue(PermisosPorPerfil.puedeVerDocumento(
            Perfil.JEF, rutOtro, rutFuncionario, "CESFAM Quilpué", "CESFAM Quilpué", "Contrato de trabajo"
        ))
        assertFalse(PermisosPorPerfil.puedeVerDocumento(
            Perfil.JEF, rutOtro, rutFuncionario, "CESFAM Belloto", "CESFAM Quilpué", "Contrato de trabajo"
        ))
        assertFalse(PermisosPorPerfil.puedeVerDocumento(
            Perfil.ADM, rutOtro, rutFuncionario, "CESFAM Quilpué", "CESFAM Quilpué", "Licencia médica"
        ))
    }

    @Test
    fun `SYS administra plataforma pero no ve contenido documental`() {
        assertFalse(PermisosPorPerfil.puedeVerDocumento(
            Perfil.SYS, rutFuncionario, rutOtro, "CESFAM Quilpué", "CESFAM Quilpué", "Contrato de trabajo"
        ))
    }

    // ------------------------------------------------------------------
    // Validación (RF-15 a RF-17)
    // ------------------------------------------------------------------

    @Test
    fun `solo jefatura y RRHH pueden validar documentos`() {
        assertTrue(PermisosPorPerfil.puedeValidar(Perfil.JEF))
        assertTrue(PermisosPorPerfil.puedeValidar(Perfil.RRHH))
        assertFalse(PermisosPorPerfil.puedeValidar(Perfil.ADM))
        assertFalse(PermisosPorPerfil.puedeValidar(Perfil.FUN))
    }

    @Test
    fun `jefatura y RRHH revisan solicitudes, roles tecnicos no`() {
        assertTrue(PermisosPorPerfil.puedeValidar(Perfil.JEF))
        assertTrue(PermisosPorPerfil.puedeValidar(Perfil.RRHH))
        listOf(Perfil.FUN, Perfil.ADM, Perfil.SYS, Perfil.TIC, Perfil.SUP).forEach { perfil ->
            assertFalse("$perfil no decide solicitudes", PermisosPorPerfil.puedeValidar(perfil))
        }
    }

    @Test
    fun `ver revision equivale a poder validar`() {
        assertTrue(PermisosPorPerfil.veRevision(Perfil.JEF))
        assertFalse(PermisosPorPerfil.veRevision(Perfil.FUN))
    }

    // ------------------------------------------------------------------
    // Búsqueda y carga a nombre de terceros (RF-12 / RF-08)
    // ------------------------------------------------------------------

    @Test
    fun `solo administracion busca el expediente de otros RUT`() {
        assertTrue(PermisosPorPerfil.puedeBuscarOtrosRuts(Perfil.ADM))
        assertFalse(PermisosPorPerfil.puedeBuscarOtrosRuts(Perfil.FUN))
    }

    @Test
    fun `solo administracion puede cargar a nombre de otro funcionario`() {
        assertTrue(PermisosPorPerfil.puedeCargarParaOtroRut(Perfil.ADM))
        assertFalse(PermisosPorPerfil.puedeCargarParaOtroRut(Perfil.FUN))
    }

    // ------------------------------------------------------------------
    // Edición y eliminación (Semana 10 + mínimo privilegio)
    // ------------------------------------------------------------------

    @Test
    fun `administracion edita cualquier documento en cualquier estado`() {
        EstadoDocumento.entries.forEach { estado ->
            assertTrue(
                "ADM debería editar un documento $estado",
                PermisosPorPerfil.puedeEditarDocumento(Perfil.ADM, estado, rutOtro, rutFuncionario)
            )
        }
    }

    @Test
    fun `funcionario edita su documento pendiente`() {
        assertTrue(
            PermisosPorPerfil.puedeEditarDocumento(
                Perfil.FUN, EstadoDocumento.PENDIENTE, rutFuncionario, rutFuncionario
            )
        )
    }

    @Test
    fun `funcionario edita su documento con correccion solicitada`() {
        assertTrue(
            PermisosPorPerfil.puedeEditarDocumento(
                Perfil.FUN, EstadoDocumento.PENDIENTE_CORRECCION, rutFuncionario, rutFuncionario
            )
        )
    }

    @Test
    fun `funcionario NO edita un documento ya aprobado`() {
        assertFalse(
            PermisosPorPerfil.puedeEditarDocumento(
                Perfil.FUN, EstadoDocumento.APROBADO, rutFuncionario, rutFuncionario
            )
        )
    }

    @Test
    fun `funcionario NO edita un documento rechazado o vencido`() {
        listOf(EstadoDocumento.RECHAZADO, EstadoDocumento.VENCIDO).forEach { estado ->
            assertFalse(
                "FUN no debería editar un documento $estado",
                PermisosPorPerfil.puedeEditarDocumento(Perfil.FUN, estado, rutFuncionario, rutFuncionario)
            )
        }
    }

    @Test
    fun `funcionario NO edita el documento de otro funcionario`() {
        assertFalse(
            PermisosPorPerfil.puedeEditarDocumento(
                Perfil.FUN, EstadoDocumento.PENDIENTE, rutOtro, rutFuncionario
            )
        )
    }

    @Test
    fun `eliminar sigue el mismo criterio que editar`() {
        // Documento propio y pendiente: se puede borrar
        assertTrue(
            PermisosPorPerfil.puedeEliminarDocumento(
                Perfil.FUN, EstadoDocumento.PENDIENTE, rutFuncionario, rutFuncionario
            )
        )
        // Documento propio pero aprobado: la decisión de jefatura manda
        assertFalse(
            PermisosPorPerfil.puedeEliminarDocumento(
                Perfil.FUN, EstadoDocumento.APROBADO, rutFuncionario, rutFuncionario
            )
        )
        // Documento ajeno: nunca
        assertFalse(
            PermisosPorPerfil.puedeEliminarDocumento(
                Perfil.FUN, EstadoDocumento.PENDIENTE, rutOtro, rutFuncionario
            )
        )
    }

    @Test
    fun `solo ADM y RRHH tienen permiso base de edicion documental`() {
        listOf(Perfil.JEF, Perfil.SYS, Perfil.TIC, Perfil.SUP).forEach { perfil ->
            assertFalse(
                "$perfil no debería editar en el MVP",
                PermisosPorPerfil.puedeEditarDocumento(perfil, EstadoDocumento.PENDIENTE, rutOtro, rutOtro)
            )
        }
    }

    // ------------------------------------------------------------------
    // Bitácora (RF-19): fuera del MVP para todos
    // ------------------------------------------------------------------

    @Test
    fun `solo SYS y TIC consultan auditoria`() {
        assertTrue(PermisosPorPerfil.veBitacora(Perfil.SYS))
        assertTrue(PermisosPorPerfil.veBitacora(Perfil.TIC))
        Perfil.entries.filterNot { it == Perfil.SYS || it == Perfil.TIC }.forEach { perfil ->
            assertFalse("$perfil no debe ver la bitácora", PermisosPorPerfil.veBitacora(perfil))
        }
    }

    // ------------------------------------------------------------------
    // Robustez de la comparación de RUT
    // ------------------------------------------------------------------

    @Test
    fun `la propiedad del documento tolera espacios accidentales`() {
        assertTrue(
            PermisosPorPerfil.puedeEditarDocumento(
                Perfil.FUN, EstadoDocumento.PENDIENTE, "  $rutFuncionario  ", rutFuncionario
            )
        )
    }
}

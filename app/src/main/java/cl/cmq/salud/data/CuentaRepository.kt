package cl.cmq.salud.data

import cl.cmq.salud.data.room.dao.CuentaDao
import cl.cmq.salud.data.room.entities.CuentaEntity
import cl.cmq.salud.data.room.entities.IntentosAccesoEntity
import cl.cmq.salud.domain.model.Perfil
import cl.cmq.salud.domain.session.SesionActual
import cl.cmq.salud.domain.validation.CatalogoCuentasDemo
import cl.cmq.salud.domain.validation.ValidadorRut
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom

class CuentaRepository(private val dao: CuentaDao) {
    suspend fun accesoBloqueado(): Boolean {
        val estado = dao.estadoAcceso() ?: return false
        if (estado.bloqueoHasta <= System.currentTimeMillis()) {
            if (estado.fallos != 0 || estado.bloqueoHasta != 0L) {
                dao.guardarEstadoAcceso(IntentosAccesoEntity())
            }
            return false
        }
        return true
    }

    suspend fun registrarFalloAcceso(): Boolean {
        val estado = dao.estadoAcceso() ?: IntentosAccesoEntity()
        val fallos = estado.fallos + 1
        val bloquea = fallos >= INTENTOS_MAXIMOS
        dao.guardarEstadoAcceso(
            IntentosAccesoEntity(
                fallos = if (bloquea) 0 else fallos,
                bloqueoHasta = if (bloquea) System.currentTimeMillis() + DURACION_BLOQUEO_MS else 0
            )
        )
        return bloquea
    }

    suspend fun limpiarFallosAcceso() {
        dao.guardarEstadoAcceso(IntentosAccesoEntity())
    }
    suspend fun sembrarCuentasDemo() {
        CatalogoCuentasDemo.cuentas.forEach { cuenta ->
            if (dao.buscar(cuenta.sesion.rut) != null) return@forEach
            val salt = saltNuevo()
            dao.insertarSiNoExiste(
                CuentaEntity(
                    rut = cuenta.sesion.rut,
                    nombreCompleto = cuenta.sesion.nombreCompleto,
                    correo = cuenta.sesion.correoInstitucional,
                    perfil = cuenta.sesion.perfil.name,
                    centroAsignado = cuenta.sesion.centroAsignado,
                    tipoContrato = "Indefinido",
                    passwordHash = hash(cuenta.password, salt),
                    passwordSalt = salt,
                    fechaCreacion = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun autenticar(
        rut: String,
        password: String,
        resolverDemo: (String, String) -> SesionActual?
    ): SesionActual? = withContext(Dispatchers.Default) {
        val cuenta = dao.buscar(rut.trim()) ?: return@withContext resolverDemo(rut, password)
        if (!cuenta.activa || !MessageDigest.isEqual(
                hash(password, cuenta.passwordSalt).toByteArray(), cuenta.passwordHash.toByteArray()
            )
        ) return@withContext null
        cuenta.toSesion()
    }

    suspend fun listar(): List<CuentaEntity> = dao.listar()

    suspend fun crear(
        actor: Perfil,
        rut: String,
        nombre: String,
        correo: String,
        perfil: Perfil,
        centro: String,
        tipoContrato: String,
        password: String
    ): String? {
        if (actor != Perfil.SYS) return "Solo SYS puede crear cuentas."
        if (ValidadorRut.validar(rut) != null) return "Ingresa un RUT válido."
        if (nombre.isBlank() || correo.isBlank() || !correo.trim().lowercase().endsWith("@cmq.cl")) {
            return "Completa el nombre y un correo institucional @cmq.cl válido."
        }
        if (tipoContrato !in CONTRATOS_ADMITIDOS) return "Solo se admiten contratos a plazo fijo o indefinido."
        if (perfil in setOf(Perfil.ADM, Perfil.JEF) && centro.isBlank()) {
            return "Asigna un centro de salud para los perfiles ADM y Jefatura."
        }
        if (password.length < 8) return "La contraseña debe tener al menos 8 caracteres."
        if (dao.buscar(rut.trim()) != null) return "Ya existe una cuenta con ese RUT."
        val salt = saltNuevo()
        val passwordHash = withContext(Dispatchers.Default) { hash(password, salt) }
        dao.insertar(
            CuentaEntity(
                rut = rut.trim(),
                nombreCompleto = nombre.trim(),
                correo = correo.trim(),
                perfil = perfil.name,
                centroAsignado = centro.trim().ifBlank { null },
                tipoContrato = tipoContrato,
                passwordHash = passwordHash,
                passwordSalt = salt,
                fechaCreacion = System.currentTimeMillis()
            )
        )
        return null
    }

    suspend fun cambiarEstado(actor: Perfil, rut: String, activa: Boolean): Boolean {
        if (actor != Perfil.SYS) return false
        return dao.cambiarEstado(rut, activa) > 0
    }

    /** Actualiza el alcance laboral y los permisos derivados de perfil, centro y contrato. */
    suspend fun actualizarAsignacion(
        actor: Perfil,
        rut: String,
        nombre: String,
        correo: String,
        perfil: Perfil,
        centro: String,
        tipoContrato: String
    ): String? {
        if (actor != Perfil.SYS) return "Solo SYS puede administrar perfiles y asignaciones."
        val actual = dao.buscar(rut) ?: return "No se encontró la cuenta."
        if (nombre.isBlank() || correo.isBlank()) return "Nombre y correo son obligatorios."
        if (perfil in setOf(Perfil.ADM, Perfil.JEF) && centro.isBlank()) return "Asigna un centro a ADM y Jefatura."
        if (tipoContrato !in CONTRATOS_ADMITIDOS) return "El tipo de contrato no es válido."
        dao.actualizar(actual.copy(
            nombreCompleto = nombre.trim(),
            correo = correo.trim(),
            perfil = perfil.name,
            centroAsignado = centro.trim().ifBlank { null },
            tipoContrato = tipoContrato
        ))
        return null
    }

    /** RR. HH. sincroniza el ámbito de cuenta cuando aprueba un cambio laboral oficial. */
    suspend fun sincronizarDatosLaborales(
        actor: Perfil,
        rut: String,
        centro: String,
        tipoContrato: String?,
        situacionContractual: String?
    ): Boolean {
        if (actor != Perfil.RRHH) return false
        val actual = dao.buscar(rut) ?: return true // No todo funcionario necesariamente usa la app.
        val centroCuenta = centro.ifBlank { actual.centroAsignado.orEmpty() }
        if (actual.perfil in setOf(Perfil.ADM.name, Perfil.JEF.name) && centroCuenta.isBlank()) return false
        val contrato = tipoContrato?.takeIf { it in CONTRATOS_ADMITIDOS } ?: actual.tipoContrato
        val activa = actual.activa && !situacionContractual.orEmpty().contains("finiquit", ignoreCase = true)
        dao.actualizar(actual.copy(centroAsignado = centroCuenta.ifBlank { null }, tipoContrato = contrato, activa = activa))
        return true
    }

    private fun hash(password: String, salt: String): String {
        val chars = password.toCharArray()
        val spec = PBEKeySpec(chars, Base64.getDecoder().decode(salt), PBKDF2_ITERACIONES, 256)
        return try {
            Base64.getEncoder().encodeToString(
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            )
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    private fun saltNuevo(): String = ByteArray(16).also { SecureRandom().nextBytes(it) }
        .let(Base64.getEncoder()::encodeToString)

    private fun CuentaEntity.toSesion() = SesionActual(
        rut = rut,
        nombreCompleto = nombreCompleto,
        perfil = Perfil.valueOf(perfil),
        correoInstitucional = correo,
        centroAsignado = centroAsignado
    )

    companion object {
        val perfilesDisponibles = Perfil.entries
        private val CONTRATOS_ADMITIDOS = setOf("Plazo fijo", "Indefinido")
        private const val PBKDF2_ITERACIONES = 120_000
        private const val INTENTOS_MAXIMOS = 5
        private const val DURACION_BLOQUEO_MS = 5 * 60 * 1000L
    }
}

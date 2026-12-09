package cl.cmq.salud.data

import cl.cmq.salud.data.room.dao.SolicitudCambioDao
import cl.cmq.salud.data.room.entities.SolicitudCambioEntity
import cl.cmq.salud.domain.model.Perfil
import cl.cmq.salud.domain.permissions.PermisosPorPerfil

/** Persistencia y reglas de aprobación para cambios de datos institucionales. */
class SolicitudCambioRepository(
    private val dao: SolicitudCambioDao,
    private val documentos: DocumentRepository,
    private val cuentas: CuentaRepository
) {
    suspend fun solicitar(
        solicitanteRut: String,
        funcionarioRut: String,
        campo: String,
        anterior: String?,
        propuesto: String,
        justificacion: String
    ): String? {
        if (solicitanteRut != funcionarioRut) return "Solo puedes solicitar cambios para tu propio perfil."
        val campos = setOf("NOMBRE", "CARGO", "CENTRO", "CONTRATO", "SITUACION_CONTRACTUAL")
        if (campo !in campos) return "El dato solicitado no se puede modificar desde este flujo."
        if (propuesto.isBlank()) return "Ingresa el valor que propones."
        if (campo == "CONTRATO" && propuesto.trim() !in setOf("Plazo fijo", "Indefinido")) {
            return "El tipo de contrato debe ser Plazo fijo o Indefinido."
        }
        if (justificacion.trim().length < 10) return "Explica el motivo con al menos 10 caracteres."
        val pendientes = dao.listarDelSolicitante(solicitanteRut)
        if (pendientes.any { it.rutFuncionario == funcionarioRut && it.campo == campo && it.estado == "PENDIENTE" }) {
            return "Ya tienes una solicitud pendiente para este dato."
        }
        val id = dao.insertar(
            SolicitudCambioEntity(
                solicitanteRut = solicitanteRut,
                rutFuncionario = funcionarioRut,
                campo = campo,
                valorAnterior = anterior,
                valorPropuesto = propuesto.trim(),
                justificacion = justificacion.trim(),
                fechaSolicitud = System.currentTimeMillis()
            )
        )
        documentos.registrarAuditoria(solicitanteRut, "SOLICITUD_CAMBIO", "FUNCIONARIO", detalle = "Solicitud #$id: $campo")
        return null
    }

    suspend fun propias(rut: String) = dao.listarDelSolicitante(rut)

    suspend fun historial(perfil: Perfil, rut: String) =
        if (perfil == Perfil.RRHH) dao.listarTodas()
        else dao.listarDelSolicitante(rut)

    suspend fun pendientes(perfil: Perfil) =
        if (PermisosPorPerfil.puedeDecidirCambioOficial(perfil)) dao.listarPendientes() else emptyList()

    suspend fun decidir(
        solicitud: SolicitudCambioEntity,
        perfil: Perfil,
        revisorRut: String,
        aprobar: Boolean,
        observacion: String
    ): String? {
        if (solicitud.estado != "PENDIENTE") return "La solicitud ya fue resuelta."
        val oficial = solicitud.campo in setOf("NOMBRE", "CARGO", "CENTRO", "CONTRATO", "SITUACION_CONTRACTUAL")
        if (oficial && !PermisosPorPerfil.puedeDecidirCambioOficial(perfil)) return "Solo RR. HH. puede resolver cambios oficiales."
        if (!oficial && !PermisosPorPerfil.puedeDecidirSolicitudDeCentro(perfil)) return "Tu perfil no puede resolver esta solicitud."
        if (!aprobar && observacion.trim().length < 5) return "Indica el motivo del rechazo (mínimo 5 caracteres)."

        // Actualiza el expediente solo tras aprobación. La propuesta pendiente
        // nunca reemplaza la información vigente.
        if (aprobar) {
            val funcionario = documentos.buscarFuncionario(solicitud.rutFuncionario)
                ?: return "No se encontró al funcionario asociado."
            val actualizado = when (solicitud.campo) {
                "NOMBRE" -> funcionario.copy(nombreCompleto = solicitud.valorPropuesto)
                "CARGO" -> funcionario.copy(cargo = solicitud.valorPropuesto)
                "CENTRO" -> funcionario.copy(centroSalud = solicitud.valorPropuesto)
                "CONTRATO" -> funcionario.copy(tipoContrato = solicitud.valorPropuesto)
                "SITUACION_CONTRACTUAL" -> funcionario.copy(situacionContractual = solicitud.valorPropuesto)
                else -> return "Este tipo de solicitud requiere gestión documental."
            }
            if (solicitud.campo in setOf("CENTRO", "CONTRATO", "SITUACION_CONTRACTUAL")) {
                val sincronizada = cuentas.sincronizarDatosLaborales(
                    perfil = perfil,
                    rut = solicitud.rutFuncionario,
                    centro = actualizado.centroSalud,
                    tipoContrato = actualizado.tipoContrato,
                    situacionContractual = actualizado.situacionContractual
                )
                if (!sincronizada) return "No se pudo actualizar el ámbito de la cuenta vinculada."
            }
            if (!documentos.actualizarFuncionario(actualizado, revisorRut)) return "No se pudo aplicar el cambio aprobado."
        }

        val resuelta = solicitud.copy(
            estado = if (aprobar) "APROBADA" else "RECHAZADA",
            revisorRut = revisorRut,
            observacion = observacion.trim().ifBlank { null },
            fechaDecision = System.currentTimeMillis()
        )
        if (dao.actualizarDecision(resuelta) == 0) return "No se pudo guardar la decisión."
        documentos.registrarAuditoria(
            revisorRut,
            if (aprobar) "APROBACION_CAMBIO" else "RECHAZO_CAMBIO",
            "SOLICITUD",
            detalle = "Solicitud #${solicitud.id}; ${solicitud.campo}; ${observacion.trim()}"
        )
        documentos.crearNotificacion(
            destinatarioRut = solicitud.solicitanteRut,
            tipo = resuelta.estado,
            titulo = if (aprobar) "Cambio aprobado" else "Cambio rechazado",
            mensaje = observacion.trim().ifBlank { "La solicitud ${solicitud.id} fue ${resuelta.estado.lowercase()}." }
        )
        return null
    }
}

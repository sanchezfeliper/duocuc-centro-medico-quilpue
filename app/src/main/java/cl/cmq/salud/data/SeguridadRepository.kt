package cl.cmq.salud.data

import cl.cmq.salud.data.room.dao.CuentaDao
import cl.cmq.salud.data.room.dao.SeguridadDao
import cl.cmq.salud.data.room.entities.AccesoExcepcionalEntity
import cl.cmq.salud.data.room.entities.IncidenteEntity
import cl.cmq.salud.domain.model.Perfil

class SeguridadRepository(
    private val seguridad: SeguridadDao,
    private val cuentas: CuentaDao,
    private val documentos: DocumentRepository
) {
    suspend fun solicitudesDe(rut: String) = seguridad.solicitudesDe(rut)
    suspend fun listarSolicitudes() = seguridad.listarSolicitudes()
    suspend fun tieneAcceso(rut: String, idDocumento: Int): Boolean =
        seguridad.tieneAcceso(rut, idDocumento.toLong(), System.currentTimeMillis())

    suspend fun solicitarAcceso(perfil: Perfil, rut: String, idDocumento: Int, justificacion: String): String? {
        if (perfil !in setOf(Perfil.TIC, Perfil.SUP)) return "Solo TIC o SUP pueden solicitar acceso excepcional."
        if (idDocumento <= 0 || documentos.buscarPorId(idDocumento) == null) return "No se encontró el documento solicitado."
        val motivo = justificacion.trim()
        if (motivo.length < 20) return "Explica la necesidad con al menos 20 caracteres."
        seguridad.insertarSolicitud(AccesoExcepcionalEntity(
            solicitanteRut = rut,
            idDocumento = idDocumento.toLong(),
            justificacion = motivo,
            fechaSolicitud = System.currentTimeMillis()
        ))
        documentos.registrarAuditoria(rut, "SOLICITUD_ACCESO_EXCEPCIONAL", "DOCUMENTO", idDocumento, motivo)
        notificarPerfiles("SYS", "Solicitud de acceso excepcional", "${rut} solicita acceso al documento #$idDocumento.", idDocumento)
        return null
    }

    suspend fun decidirAcceso(perfil: Perfil, actorRut: String, idSolicitud: Long, aprobar: Boolean, motivo: String): String? {
        if (perfil != Perfil.SYS) return "Solo SYS puede autorizar o rechazar solicitudes."
        val solicitud = seguridad.solicitud(idSolicitud) ?: return "La solicitud ya no existe."
        if (solicitud.estado != "PENDIENTE") return "La solicitud ya fue resuelta."
        val nota = motivo.trim()
        if (!aprobar && nota.length < 8) return "Indica el motivo del rechazo."
        val ahora = System.currentTimeMillis()
        seguridad.actualizarSolicitud(solicitud.copy(
            estado = if (aprobar) "APROBADA" else "RECHAZADA",
            autorizadorRut = actorRut,
            motivoDecision = nota.ifBlank { "Autorización acotada al documento solicitado." },
            fechaDecision = ahora,
            venceEpoch = if (aprobar) ahora + 30 * 60 * 1000L else null
        ))
        val resultado = if (aprobar) "aprobó por 30 minutos" else "rechazó"
        documentos.registrarAuditoria(actorRut, "DECISION_ACCESO_EXCEPCIONAL", "DOCUMENTO", solicitud.idDocumento.toInt(), "$resultado solicitud #$idSolicitud. ${nota}")
        documentos.crearNotificacion(
            solicitud.solicitanteRut, "ACCESO_EXCEPCIONAL",
            if (aprobar) "Acceso excepcional autorizado" else "Acceso excepcional rechazado",
            if (aprobar) "Puedes consultar el documento #${solicitud.idDocumento} durante 30 minutos." else "Solicitud #$idSolicitud: $nota",
            solicitud.idDocumento.toInt()
        )
        return null
    }

    suspend fun listarIncidentes() = seguridad.listarIncidentes()

    suspend fun registrarIncidente(perfil: Perfil, rut: String, categoria: String, descripcion: String, severidad: String): String? {
        if (perfil != Perfil.TIC) return "Solo TI/Ciberseguridad puede registrar incidentes."
        if (categoria !in CATEGORIAS || severidad !in SEVERIDADES) return "Selecciona una categoría y severidad válidas."
        val detalle = descripcion.trim()
        if (detalle.length < 12) return "Describe el incidente con al menos 12 caracteres."
        val ahora = System.currentTimeMillis()
        val id = seguridad.insertarIncidente(IncidenteEntity(
            reportadoPorRut = rut, categoria = categoria, descripcion = detalle,
            severidad = severidad, fechaCreacion = ahora, fechaActualizacion = ahora
        ))
        documentos.registrarAuditoria(rut, "INCIDENTE_REGISTRADO", "SEGURIDAD", detalle = "Incidente #$id · $categoria · $severidad")
        notificarPerfiles("TIC", "Incidente de seguridad registrado", "Incidente #$id · $categoria · $severidad", null)
        return null
    }

    suspend fun actualizarIncidente(perfil: Perfil, rut: String, id: Long, estado: String, nota: String): String? {
        if (perfil !in setOf(Perfil.TIC, Perfil.SYS)) return "No tienes permiso para gestionar incidentes."
        if (estado !in ESTADOS_INCIDENTE) return "Estado de incidente inválido."
        val incidente = seguridad.incidente(id) ?: return "No se encontró el incidente."
        val comentario = nota.trim()
        if (estado == "RESUELTO" && comentario.length < 8) return "Registra cómo se resolvió el incidente."
        seguridad.actualizarIncidente(incidente.copy(estado = estado, notaResolucion = comentario.ifBlank { incidente.notaResolucion }, fechaActualizacion = System.currentTimeMillis()))
        documentos.registrarAuditoria(rut, "INCIDENTE_ACTUALIZADO", "SEGURIDAD", detalle = "Incidente #$id · $estado · $comentario")
        return null
    }

    private suspend fun notificarPerfiles(perfil: String, titulo: String, mensaje: String, idDocumento: Int?) {
        cuentas.listarActivasPorPerfil(perfil).forEach { cuenta ->
            documentos.crearNotificacion(cuenta.rut, "SEGURIDAD", titulo, mensaje, idDocumento)
        }
    }

    companion object {
        val CATEGORIAS = listOf("Acceso no autorizado", "Pérdida de dispositivo", "Exposición de información", "Disponibilidad", "Otro")
        val SEVERIDADES = listOf("Baja", "Media", "Alta", "Crítica")
        val ESTADOS_INCIDENTE = listOf("ABIERTO", "EN_REVISION", "RESUELTO")
    }
}

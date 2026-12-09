// data/DocumentRepository.kt
package cl.cmq.salud.data

import cl.cmq.salud.data.local.DocumentoLocalDataSource
import cl.cmq.salud.data.remote.DocumentoRemoteDataSource
import cl.cmq.salud.data.remote.RemoteResult
import cl.cmq.salud.data.room.dao.RegistroDao
import cl.cmq.salud.data.room.entities.AuditoriaEntity
import cl.cmq.salud.data.room.entities.NotificacionEntity
import cl.cmq.salud.domain.model.Documento
import cl.cmq.salud.domain.model.EstadoDocumento
import cl.cmq.salud.domain.model.Funcionario

/**
 * Repositorio de documentos y funcionarios.
 *
 * Desde la Semana 9 delega el almacenamiento en la fuente de datos local
 * (SQLite en el dispositivo), de modo que la información persiste entre
 * ejecuciones de la app. La API pública se mantiene igual, por lo que los
 * ViewModels no cambian y los tests pueden inyectar un doble de prueba.
 */
class DocumentRepository(
    private val local: DocumentoLocalDataSource,
    private val registros: RegistroDao? = null,
    private val remote: DocumentoRemoteDataSource? = null
) {

    /**
     * Reads the server-scoped document list when a backend adapter is
     * configured. Existing screens continue to read the local Room cache
     * until the institutional API contract and authentication are available.
     */
    suspend fun listarDocumentosRemotosAutorizados(): RemoteResult<List<Documento>> =
        remote?.listarDocumentosAutorizados() ?: RemoteResult.ContractUnavailable

    suspend fun registrarAuditoria(
        actorRut: String,
        accion: String,
        recurso: String,
        idDocumento: Int? = null,
        detalle: String = ""
    ) {
        registros?.insertarAuditoria(
            AuditoriaEntity(
                actorRut = actorRut,
                accion = accion,
                recurso = recurso,
                idDocumento = idDocumento?.toLong(),
                fechaEpoch = System.currentTimeMillis(),
                detalle = detalle
            )
        )
    }

    suspend fun listarAuditoria(): List<AuditoriaEntity> = registros?.listarAuditoria().orEmpty()

    suspend fun crearNotificacion(
        destinatarioRut: String,
        tipo: String,
        titulo: String,
        mensaje: String,
        idDocumento: Int? = null
    ) {
        registros?.insertarNotificacion(
            NotificacionEntity(
                destinatarioRut = destinatarioRut,
                tipo = tipo,
                titulo = titulo,
                mensaje = mensaje,
                idDocumento = idDocumento?.toLong(),
                fechaEpoch = System.currentTimeMillis()
            )
        )
    }

    suspend fun listarNotificaciones(rut: String): List<NotificacionEntity> =
        registros?.listarNotificaciones(rut.trim()).orEmpty()

    suspend fun marcarNotificacionLeida(id: Long, rut: String) {
        registros?.marcarLeida(id, rut.trim())
    }

    /** Busca el funcionario por RUT (E2). */
    suspend fun buscarFuncionario(rut: String): Funcionario? = local.buscarFuncionario(rut.trim())

    suspend fun asegurarFuncionario(
        rut: String,
        nombre: String,
        centro: String?,
        contrato: String? = null,
        correo: String? = null
    ): Funcionario = local.buscarFuncionario(rut.trim()) ?: local.insertarFuncionario(
        Funcionario(
            idFuncionario = 0,
            rut = rut.trim(),
            nombreCompleto = nombre,
            cargo = "Por registrar",
            centroSalud = centro?.ifBlank { null } ?: "Por registrar",
            tipoContrato = contrato,
            correo = correo
        )
    )

    suspend fun actualizarFuncionario(funcionario: Funcionario, actorRut: String): Boolean {
        val actualizado = local.actualizarFuncionario(funcionario)
        if (actualizado) registrarAuditoria(actorRut, "CAMBIO_DATOS_FUNCIONARIO", "FUNCIONARIO", detalle = funcionario.rut)
        return actualizado
    }

    suspend fun actualizarCorreoContacto(
        rut: String,
        nombre: String,
        centro: String?,
        correo: String,
        actorRut: String
    ): Boolean {
        val funcionario = local.buscarFuncionario(rut.trim())
        val guardado = if (funcionario == null) {
            asegurarFuncionario(rut, nombre, centro, correo = correo)
            true
        } else local.actualizarFuncionario(funcionario.copy(correo = correo))
        if (guardado) registrarAuditoria(actorRut, "CAMBIO_CONTACTO_DIRECTO", "FUNCIONARIO", detalle = "Correo actualizado para ${rut.trim()}")
        return guardado
    }

    /** Expediente del funcionario: solo SUS documentos (RF-12). */
    suspend fun buscarPorRut(rut: String): List<Documento> =
        local.buscarDocumentosPorRut(rut.trim())

    suspend fun listarTodosLosDocumentos(): List<Documento> = local.listarTodosLosDocumentos()

    suspend fun listarDocumentosPorCentro(centro: String): List<Documento> = local.listarDocumentosPorCentro(centro)

    /** Documentos incorporados por el propio usuario autenticado (RF-31). */
    suspend fun buscarPorCargador(rut: String): List<Documento> =
        local.buscarDocumentosPorCargador(rut.trim())

    /** Consulta un documento por su ID (Meta 6 - destino Detalle P04). */
    suspend fun buscarPorId(idDocumento: Int): Documento? = local.buscarDocumentoPorId(idDocumento)

    /**
     * Guarda un nuevo documento cargado (Meta 2).
     * El RUT ingresado en el formulario determina el funcionario asociado:
     * si es la primera carga para ese RUT, se registra el funcionario (RF-05
     * pendiente) con datos por completar.
     */
    suspend fun guardarDocumento(documento: Documento, actorRut: String = documento.usuarioCarga): Documento {
        val rut = documento.rutFuncionario.trim()
        val hash = documento.hashArchivo
        val categoria = documento.categoriaDocumento ?: documento.tipo
        if (!hash.isNullOrBlank() && local.existeDuplicado(rut, categoria, hash)) {
            throw DocumentoDuplicadoException()
        }
        val funcionario = local.buscarFuncionario(rut)
            ?: local.insertarFuncionario(
                Funcionario(
                    idFuncionario = 0,
                    rut = rut,
                    nombreCompleto = "Funcionario $rut",
                    cargo = "Por registrar",
                    centroSalud = "Por registrar"
                )
            )
        val guardado = local.insertarDocumento(documento.copy(idFuncionario = funcionario.idFuncionario))
        registrarAuditoria(actorRut, "CARGA", "DOCUMENTO", guardado.idDocumento, "Documento cargado")
        crearNotificacion(
            destinatarioRut = "15.222.333-4",
            tipo = "PENDIENTE",
            titulo = "Documento pendiente de revisión",
            mensaje = "Hay un documento pendiente en el expediente ${documento.rutFuncionario}.",
            idDocumento = guardado.idDocumento
        )
        return guardado
    }

    class DocumentoDuplicadoException : IllegalArgumentException(
        "Este archivo ya está registrado para el funcionario y tipo documental seleccionados."
    )

    /** Bandeja de jefatura: documentos en espera de decisión (RF-15). */
    suspend fun listarPendientes(): List<Documento> = local.listarPendientes()

    suspend fun listarPendientesPorCentro(centro: String): List<Documento> = local.listarPendientesPorCentro(centro)

    /**
     * Actualiza los datos de un documento existente (Semana 10 - editar).
     * El documento debe traer su idDocumento; devuelve la versión guardada,
     * o null si el ID ya no existe en el almacenamiento local.
     */
    suspend fun actualizarDocumento(
        documento: Documento,
        actorRut: String = "Sistema"
    ): Documento? {
        val actualizado = local.actualizarDocumento(documento) ?: return null
        registrarAuditoria(
            actorRut = actorRut,
            accion = "MODIFICACION",
            recurso = "DOCUMENTO",
            idDocumento = actualizado.idDocumento,
            detalle = "Documento actualizado"
        )
        return actualizado
    }

    /** Archiva el documento sin retirar su historial ni su fila de Room. */
    suspend fun eliminarDocumento(idDocumento: Int, actorRut: String = "Sistema"): Boolean {
        val eliminado = local.eliminarDocumento(idDocumento)
        if (eliminado) {
            registrarAuditoria(
                actorRut = actorRut,
                accion = "ARCHIVO_DOCUMENTO",
                recurso = "DOCUMENTO",
                idDocumento = idDocumento,
                detalle = "Documento eliminado"
            )
        }
        return eliminado
    }

    /**
     * Total de documentos que hoy viven en el almacenamiento local del
     * dispositivo (Semana 9.2). Lo usan las pantallas para mostrar el origen
     * de los datos que el usuario está viendo.
     */
    suspend fun contarDocumentos(): Int = local.contarDocumentos()

    /**
     * Registra la decisión de validación (RF-16 aprobar/rechazar, RF-17
     * solicitar corrección) y deja el comentario del revisor en el expediente.
     * Devuelve el documento actualizado, o null si el ID no existe.
     */
    suspend fun registrarDecision(
        idDocumento: Int,
        nuevoEstado: EstadoDocumento,
        comentario: String,
        actorRut: String = "Sistema"
    ): Documento? {
        val actual = local.buscarDocumentoPorId(idDocumento) ?: return null
        val esAprobacion = nuevoEstado == EstadoDocumento.APROBADO || nuevoEstado == EstadoDocumento.VIGENTE
        val actualizado = local.actualizarDocumento(
            actual.copy(
                estado = nuevoEstado,
                comentarioValidacion = comentario.ifBlank { null },
                esVersionVigente = if (esAprobacion) true else actual.esVersionVigente
            )
        )
        if (actualizado != null) {
            if (esAprobacion && actual.versionAnteriorId != null) {
                local.buscarDocumentoPorId(actual.versionAnteriorId)?.let { anterior ->
                    local.actualizarDocumento(anterior.copy(esVersionVigente = false))
                }
            }
            val accion = when (nuevoEstado) {
                EstadoDocumento.APROBADO, EstadoDocumento.VIGENTE -> "APROBACION"
                EstadoDocumento.RECHAZADO -> "RECHAZO"
                else -> "CORRECCION"
            }
            registrarAuditoria(actorRut, accion, "DOCUMENTO", idDocumento, comentario)
            crearNotificacion(
                destinatarioRut = actual.rutFuncionario,
                tipo = accion,
                titulo = when (nuevoEstado) {
                    EstadoDocumento.APROBADO, EstadoDocumento.VIGENTE -> "Documento aprobado"
                    EstadoDocumento.RECHAZADO -> "Documento rechazado"
                    else -> "Se solicitó corregir un documento"
                },
                mensaje = comentario.ifBlank { "El estado del documento cambió a ${nuevoEstado.etiqueta}." },
                idDocumento = idDocumento
            )
        }
        return actualizado
    }
}

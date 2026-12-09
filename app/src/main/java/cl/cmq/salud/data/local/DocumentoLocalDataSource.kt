// data/local/DocumentoLocalDataSource.kt
package cl.cmq.salud.data.local

import cl.cmq.salud.domain.model.Documento
import cl.cmq.salud.domain.model.Funcionario

/**
 * Fuente de datos local (persistencia en el dispositivo).
 *
 * Abstrae el motor de almacenamiento del resto de la app: el repositorio
 * depende de esta interfaz, no de SQLite. Permite además sustituirla por un
 * doble de prueba en los tests unitarios (sin Android).
 */
interface DocumentoLocalDataSource {

    suspend fun buscarFuncionario(rut: String): Funcionario?

    /** Inserta el funcionario y devuelve la entidad con el ID asignado. */
    suspend fun insertarFuncionario(funcionario: Funcionario): Funcionario

    /** Aplica datos oficiales tras aprobación formal. */
    suspend fun actualizarFuncionario(funcionario: Funcionario): Boolean

    suspend fun buscarDocumentosPorRut(rut: String): List<Documento>

    suspend fun listarTodosLosDocumentos(): List<Documento> = emptyList()

    suspend fun listarDocumentosPorCentro(centro: String): List<Documento> = emptyList()

    /** Documentos cargados por el usuario (RF-31), del más reciente al más antiguo. */
    suspend fun buscarDocumentosPorCargador(rut: String): List<Documento>

    suspend fun buscarDocumentoPorId(idDocumento: Int): Documento?

    /** RF-DOC-11: comprueba si el mismo contenido ya existe en el expediente. */
    suspend fun existeDuplicado(rut: String, categoria: String, hash: String): Boolean = false

    /** Inserta el documento y devuelve la entidad con el ID (folio) asignado. */
    suspend fun insertarDocumento(documento: Documento): Documento

    /** Actualiza un documento existente; null si el ID no existe. */
    suspend fun actualizarDocumento(documento: Documento): Documento?

    /** Archiva lógicamente el documento para conservar trazabilidad e historial. */
    suspend fun eliminarDocumento(idDocumento: Int): Boolean

    /** Documentos en espera de decisión de jefatura (RF-15). */
    suspend fun listarPendientes(): List<Documento>

    suspend fun listarPendientesPorCentro(centro: String): List<Documento> = emptyList()

    /**
     * Total de documentos guardados en el dispositivo (Semana 9.2).
     * Es el dato que la app muestra para hacer visible que la información
     * vive realmente en el almacenamiento local y no solo en memoria.
     */
    suspend fun contarDocumentos(): Int
}

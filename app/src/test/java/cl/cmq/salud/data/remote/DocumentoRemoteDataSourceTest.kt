package cl.cmq.salud.data.remote

import cl.cmq.salud.data.DocumentRepository
import cl.cmq.salud.data.local.FakeDocumentoLocalDataSource
import cl.cmq.salud.domain.model.Documento
import cl.cmq.salud.domain.model.EstadoDocumento
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentoRemoteDataSourceTest {

    @Test
    fun `repositorio informa que el contrato remoto no esta configurado`() = runBlocking {
        val repository = DocumentRepository(FakeDocumentoLocalDataSource())

        assertEquals(
            RemoteResult.ContractUnavailable,
            repository.listarDocumentosRemotosAutorizados()
        )
    }

    @Test
    fun `repositorio expone documentos de la fuente remota inyectada`() = runBlocking {
        val documento = Documento(
            idDocumento = 42,
            idFuncionario = 1,
            rutFuncionario = "20.111.222-2",
            tipo = "PDF",
            nombreArchivo = "muestra.pdf",
            estado = EstadoDocumento.PENDIENTE,
            fechaCarga = "2026-12-01",
            usuarioCarga = "20.111.222-2",
            descripcion = "Dato ficticio para la prueba"
        )
        val remote = DocumentoRemoteDataSource {
            RemoteResult.Success(listOf(documento))
        }
        val repository = DocumentRepository(FakeDocumentoLocalDataSource(), remote = remote)

        assertEquals(
            RemoteResult.Success(listOf(documento)),
            repository.listarDocumentosRemotosAutorizados()
        )
    }

    @Test
    fun `fuente remota conserva el codigo HTTP para distinguir rechazo de transporte`() = runBlocking {
        val remote = DocumentoRemoteDataSource { RemoteResult.HttpFailure(403) }
        val repository = DocumentRepository(FakeDocumentoLocalDataSource(), remote = remote)

        assertEquals(
            RemoteResult.HttpFailure(403),
            repository.listarDocumentosRemotosAutorizados()
        )
    }

    @Test
    fun `fuente remota distingue una falla de transporte`() = runBlocking {
        val remote = DocumentoRemoteDataSource { RemoteResult.TransportFailure }
        val repository = DocumentRepository(FakeDocumentoLocalDataSource(), remote = remote)

        assertEquals(
            RemoteResult.TransportFailure,
            repository.listarDocumentosRemotosAutorizados()
        )
    }

    @Test
    fun `fuente remota representa una respuesta vacia como contenido valido`() = runBlocking {
        val remote = DocumentoRemoteDataSource { RemoteResult.Success(emptyList()) }
        val repository = DocumentRepository(FakeDocumentoLocalDataSource(), remote = remote)

        assertEquals(
            RemoteResult.Success(emptyList<Documento>()),
            repository.listarDocumentosRemotosAutorizados()
        )
    }
}

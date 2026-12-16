package cl.cmq.salud.data.remote

import com.google.gson.Gson
import cl.cmq.salud.domain.model.Documento
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class DocumentoDemoApiServiceTest {

    @Test
    fun `GET documentos adjunta JWT y mapea los campos del servidor`() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """[
                        {
                          "id": 71,
                          "ownerRut": "18.765.432-7",
                          "uploadedByRut": "18.765.432-7",
                          "fileName": "certificado.pdf",
                          "fileType": "PDF",
                          "status": "PENDIENTE",
                          "uploadedAt": "2026-12-01",
                          "description": "Documento de prueba"
                        }
                    ]""".trimIndent()
                )
        )
        server.start()

        try {
            val source = createSource(server)

            val result = source.listarDocumentos("token-de-prueba")
            val request = server.takeRequest()

            assertEquals("GET", request.method)
            assertEquals("/v1/documents", request.path)
            assertEquals("Bearer token-de-prueba", request.getHeader("Authorization"))
            assertTrue(result is RemoteResult.Success)
            val documento = (result as RemoteResult.Success<List<Documento>>).value.single()
            assertEquals(71, documento.idDocumento)
            assertEquals("certificado.pdf", documento.nombreArchivo)
            assertEquals("18.765.432-7", documento.rutFuncionario)
            assertEquals("18.765.432-7", documento.usuarioCarga)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `GET documentos conserva el estado HTTP no exitoso`() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(403))
        server.start()

        try {
            val result = createSource(server).listarDocumentos("jwt")

            assertEquals(RemoteResult.HttpFailure(403), result)
            assertEquals("GET", server.takeRequest().method)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `GET documentos trata lista vacia como respuesta valida`() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))
        server.start()

        try {
            val result = createSource(server).listarDocumentos("jwt")

            assertEquals(RemoteResult.Success(emptyList<Documento>()), result)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `GET documentos rechaza estados desconocidos en vez de convertirlos silenciosamente`() = runBlocking {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """[{"id":72,"ownerRut":"18.765.432-7","uploadedByRut":"18.765.432-7","fileName":"demo.pdf","fileType":"PDF","status":"UNKNOWN","uploadedAt":"2026-12-01"}]"""
                )
        )
        server.start()

        try {
            assertEquals(RemoteResult.InvalidResponse, createSource(server).listarDocumentos("jwt"))
        } finally {
            server.shutdown()
        }
    }

    private fun createSource(server: MockWebServer): RetrofitDocumentoDemoRemoteDataSource {
        // MockWebServer is loopback-only; this test HTTP URL never uses the production client.
        val service = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(GsonConverterFactory.create(Gson()))
            .build()
            .create(DocumentoDemoApiService::class.java)
        return RetrofitDocumentoDemoRemoteDataSource(service)
    }
}

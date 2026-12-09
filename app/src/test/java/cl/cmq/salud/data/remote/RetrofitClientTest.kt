package cl.cmq.salud.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class RetrofitClientTest {

    @Test
    fun `host sin configurar deja cliente remoto desactivado`() {
        assertNull(RetrofitClient.configuredOrNull(""))
    }

    @Test
    fun `crea cliente Retrofit para host HTTPS sin realizar solicitudes`() {
        val retrofit = RetrofitClient.create("https://sandbox.example.test/api/")

        assertEquals("https://sandbox.example.test/api/", retrofit.baseUrl().toString())
    }

    @Test
    fun `rechaza host HTTP en claro`() {
        assertInvalidBaseUrl("http://sandbox.example.test/api/")
    }

    @Test
    fun `rechaza URL sin slash final`() {
        assertInvalidBaseUrl("https://sandbox.example.test/api")
    }

    @Test
    fun `rechaza credenciales o query incrustadas en base URL`() {
        assertInvalidBaseUrl("https://user:secret@sandbox.example.test/api/")
        assertInvalidBaseUrl("https://sandbox.example.test/api/?token=secret")
    }

    private fun assertInvalidBaseUrl(baseUrl: String) {
        try {
            RetrofitClient.create(baseUrl)
            fail("Se esperaba rechazar una base URL inválida")
        } catch (_: IllegalArgumentException) {
            // Configuración inválida: no se debe iniciar el transporte.
        }
    }
}

package cl.cmq.salud.data.remote

import com.google.gson.JsonParseException
import com.google.gson.annotations.SerializedName
import cl.cmq.salud.domain.model.Documento
import cl.cmq.salud.domain.model.EstadoDocumento
import kotlinx.coroutines.CancellationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import java.io.IOException
import java.time.LocalDate

interface DocumentoApiService {
    @Multipart
    @POST("v1/documents")
    suspend fun subir(
        @Header("Authorization") bearerToken: String,
        @Part("ownerRut") ownerRut: RequestBody,
        @Part("category") category: RequestBody,
        @Part("description") description: RequestBody,
        @Part file: MultipartBody.Part
    ): Response<DocumentoApiDto>

    @GET("v1/documents/{id}/file")
    suspend fun descargar(
        @Header("Authorization") bearerToken: String,
        @Path("id") remoteId: Long
    ): Response<ResponseBody>

    @PATCH("v1/documents/{id}/review")
    suspend fun revisar(
        @Header("Authorization") bearerToken: String,
        @Path("id") remoteId: Long,
        @Body request: ReviewDocumentoApiDto
    ): Response<DocumentoApiDto>
}

data class ReviewDocumentoApiDto(val status: String, val comment: String)

data class DocumentoApiDto(
    val id: Long,
    val ownerRut: String,
    val uploadedByRut: String,
    val fileName: String,
    val fileType: String,
    val status: String,
    val uploadedAt: String,
    val description: String?,
    val category: String?,
    val assignedCenter: String?,
    val contentType: String?,
    val reviewComment: String?
) {
    fun toDomainOrNull(): Documento? {
        if (id <= 0 || id > Int.MAX_VALUE || ownerRut.isBlank() || uploadedByRut.isBlank() ||
            fileName.isBlank() || fileType !in setOf("PDF", "JPG", "PNG")
        ) return null
        val domainStatus = runCatching { EstadoDocumento.valueOf(status) }.getOrNull() ?: return null
        if (runCatching { LocalDate.parse(uploadedAt) }.isFailure) return null
        return Documento(
            idDocumento = id.toInt(),
            idFuncionario = ownerRut.hashCode(),
            rutFuncionario = ownerRut,
            tipo = fileType,
            nombreArchivo = fileName,
            estado = domainStatus,
            fechaCarga = uploadedAt,
            usuarioCarga = uploadedByRut,
            descripcion = description,
            comentarioValidacion = reviewComment,
            categoriaDocumento = category,
            idRemoto = id
        )
    }
}

class RetrofitDocumentoApiRemoteDataSource(private val service: DocumentoApiService) {
    suspend fun subir(
        token: String,
        ownerRut: String,
        category: String,
        description: String,
        fileName: String,
        bytes: ByteArray
    ): RemoteResult<DocumentoApiDto> {
        return try {
            if (bytes.isEmpty() || bytes.size > MAX_FILE_BYTES)
                return RemoteResult.InvalidResponse
            val mediaType = when (fileName.substringAfterLast('.', "").lowercase()) {
                "pdf" -> "application/pdf"
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                else -> return RemoteResult.InvalidResponse
            }.toMediaType()
            val safeFileName = fileName.substringAfterLast('/').substringAfterLast('\\')
                .replace(Regex("[^A-Za-z0-9._-]"), "_").take(255).ifBlank { "documento" }
            val part = MultipartBody.Part.createFormData("file", safeFileName, bytes.toRequestBody(mediaType))
            val response = service.subir(
                bearer(token), ownerRut.asText(), category.asText(), description.asText(), part
            )
            if (!response.isSuccessful) return RemoteResult.HttpFailure(response.code())
            val body = response.body() ?: return RemoteResult.InvalidResponse
            if (body.toDomainOrNull() == null) RemoteResult.InvalidResponse else RemoteResult.Success(body)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: JsonParseException) {
            RemoteResult.InvalidResponse
        } catch (_: IOException) {
            RemoteResult.TransportFailure
        }
    }

    suspend fun descargar(token: String, remoteId: Long): RemoteResult<ByteArray> {
        return try {
            if (remoteId <= 0) return RemoteResult.InvalidResponse
            val response = service.descargar(bearer(token), remoteId)
            if (!response.isSuccessful) return RemoteResult.HttpFailure(response.code())
            val body = response.body() ?: return RemoteResult.InvalidResponse
            body.use {
                if (it.contentLength() > MAX_FILE_BYTES) return RemoteResult.InvalidResponse
                val bytes = it.bytes()
                if (bytes.isEmpty() || bytes.size > MAX_FILE_BYTES) RemoteResult.InvalidResponse
                else RemoteResult.Success(bytes)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            RemoteResult.TransportFailure
        }
    }

    suspend fun revisar(token: String, remoteId: Long, status: String, comment: String): RemoteResult<DocumentoApiDto> {
        return try {
            if (remoteId <= 0 || status !in ESTADOS_REVISION || comment.isBlank()) return RemoteResult.InvalidResponse
            val response = service.revisar(bearer(token), remoteId, ReviewDocumentoApiDto(status, comment))
            if (!response.isSuccessful) return RemoteResult.HttpFailure(response.code())
            val body = response.body() ?: return RemoteResult.InvalidResponse
            if (body.toDomainOrNull() == null) RemoteResult.InvalidResponse else RemoteResult.Success(body)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: JsonParseException) {
            RemoteResult.InvalidResponse
        } catch (_: IOException) {
            RemoteResult.TransportFailure
        }
    }

    private fun bearer(token: String) = "Bearer $token"
    private fun String.asText() = toRequestBody("text/plain".toMediaType())

    companion object {
        private const val MAX_FILE_BYTES = 20L * 1024 * 1024
        private val ESTADOS_REVISION = setOf("APROBADO", "RECHAZADO", "PENDIENTE_CORRECCION")

        fun configuredOrNull(): RetrofitDocumentoApiRemoteDataSource? =
            RetrofitClient.createService(DocumentoApiService::class.java)
                ?.let(::RetrofitDocumentoApiRemoteDataSource)
    }
}

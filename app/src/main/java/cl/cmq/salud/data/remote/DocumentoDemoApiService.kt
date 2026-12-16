package cl.cmq.salud.data.remote

import com.google.gson.annotations.SerializedName
import com.google.gson.JsonParseException
import cl.cmq.salud.domain.model.Documento
import cl.cmq.salud.domain.model.EstadoDocumento
import kotlinx.coroutines.CancellationException
import retrofit2.Response
import retrofit2.http.Header
import retrofit2.http.GET
import java.io.IOException
import java.time.LocalDate

/**
 * Reads the authenticated server document list. The remote result remains
 * separate from Room until an explicit sync policy is implemented.
 */
interface DocumentoDemoApiService {
    @GET("v1/documents")
    suspend fun listarDocumentos(@Header("Authorization") bearerToken: String): Response<List<DocumentoDemoDto>>
}

/** JSON model for the protected server response. */
data class DocumentoDemoDto(
    @SerializedName("id") val id: Long,
    @SerializedName("ownerRut") val ownerRut: String,
    @SerializedName("uploadedByRut") val uploadedByRut: String,
    @SerializedName("fileName") val fileName: String,
    @SerializedName("fileType") val fileType: String,
    @SerializedName("status") val status: String,
    @SerializedName("uploadedAt") val uploadedAt: String,
    @SerializedName("description") val description: String?
) {
    /** Reject malformed or unknown fixture data instead of guessing domain values. */
    fun toDomainOrNull(): Documento? {
        if (id <= 0 || id > Int.MAX_VALUE || ownerRut.isBlank() || uploadedByRut.isBlank() || fileName.isBlank() || fileType !in setOf("PDF", "JPG", "PNG")) return null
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
            descripcion = description
        )
    }
}

/** Maps the authenticated Retrofit response to the repository's result type. */
class RetrofitDocumentoDemoRemoteDataSource(
    private val service: DocumentoDemoApiService
) {
    suspend fun listarDocumentos(accessToken: String): RemoteResult<List<Documento>> {
        return try {
            val response = service.listarDocumentos("Bearer $accessToken")
            if (!response.isSuccessful) return RemoteResult.HttpFailure(response.code())

            val body = response.body() ?: return RemoteResult.InvalidResponse
            val documents = mutableListOf<Documento>()
            for (dto in body) {
                documents += dto.toDomainOrNull() ?: return RemoteResult.InvalidResponse
            }
            RemoteResult.Success(documents)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: JsonParseException) {
            RemoteResult.InvalidResponse
        } catch (_: IOException) {
            RemoteResult.TransportFailure
        }
    }

    companion object {
        /** Null while no demo host is configured. */
        fun configuredOrNull(
            baseUrl: String = cl.cmq.salud.BuildConfig.CMQ_API_BASE_URL
        ): RetrofitDocumentoDemoRemoteDataSource? {
            val service = RetrofitClient.createService(DocumentoDemoApiService::class.java, baseUrl)
                ?: return null
            return RetrofitDocumentoDemoRemoteDataSource(service)
        }
    }
}

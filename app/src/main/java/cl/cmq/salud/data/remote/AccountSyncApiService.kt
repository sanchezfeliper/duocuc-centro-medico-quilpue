package cl.cmq.salud.data.remote

import kotlinx.coroutines.CancellationException
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.PUT
import java.io.IOException

interface AccountSyncApiService {
    @PUT("v1/accounts/sync")
    suspend fun synchronize(
        @Header("Authorization") bearerToken: String,
        @Body request: AccountSyncRequestDto
    ): Response<AccountSyncResponseDto>
}

data class AccountSyncRequestDto(val accounts: List<LocalAccountSyncDto>)

data class LocalAccountSyncDto(
    val rut: String,
    val fullName: String,
    val email: String,
    val profile: String,
    val assignedCenter: String?,
    val contractType: String,
    val passwordHash: String,
    val passwordSalt: String,
    val active: Boolean
)

data class AccountSyncResponseDto(val totalReceived: Int, val created: Int, val updated: Int)

sealed interface AccountSyncResult {
    data class Success(val result: AccountSyncResponseDto) : AccountSyncResult
    data class HttpFailure(val code: Int) : AccountSyncResult
    data object TransportFailure : AccountSyncResult
    data object InvalidResponse : AccountSyncResult
}

class RetrofitAccountSyncRemoteDataSource(private val service: AccountSyncApiService) {
    suspend fun synchronize(accessToken: String, accounts: List<LocalAccountSyncDto>): AccountSyncResult {
        return try {
            val response = service.synchronize("Bearer $accessToken", AccountSyncRequestDto(accounts))
            if (!response.isSuccessful) return AccountSyncResult.HttpFailure(response.code())
            val body = response.body() ?: return AccountSyncResult.InvalidResponse
            if (body.totalReceived != accounts.size || body.created < 0 || body.updated < 0 ||
                body.created + body.updated != body.totalReceived
            ) return AccountSyncResult.InvalidResponse
            AccountSyncResult.Success(body)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            AccountSyncResult.TransportFailure
        }
    }

    companion object {
        fun configuredOrNull(): RetrofitAccountSyncRemoteDataSource? =
            RetrofitClient.createService(AccountSyncApiService::class.java)
                ?.let(::RetrofitAccountSyncRemoteDataSource)
    }
}

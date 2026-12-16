package cl.cmq.salud.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface AuthApiService {
    @POST("v1/auth/login")
    suspend fun iniciarSesion(@Body request: LoginRequestDto): Response<LoginResponseDto>
}

data class LoginRequestDto(val rut: String, val password: String)
data class LoginResponseDto(
    val accessToken: String,
    val expiresIn: Long,
    val rut: String,
    val fullName: String,
    val email: String,
    val profile: String,
    val assignedCenter: String?
)

sealed interface AuthLoginResult {
    data class Success(val session: LoginResponseDto) : AuthLoginResult
    data object Rejected : AuthLoginResult
    data object TransportFailure : AuthLoginResult
    data object InvalidResponse : AuthLoginResult
}

class RetrofitAuthRemoteDataSource(private val service: AuthApiService) {
    suspend fun login(rut: String, password: String): AuthLoginResult = try {
        val response = service.iniciarSesion(LoginRequestDto(rut.trim(), password))
        when {
            response.code() == 401 -> AuthLoginResult.Rejected
            !response.isSuccessful -> AuthLoginResult.TransportFailure
            response.body()?.accessToken.isNullOrBlank() -> AuthLoginResult.InvalidResponse
            else -> AuthLoginResult.Success(response.body()!!)
        }
    } catch (_: java.io.IOException) {
        AuthLoginResult.TransportFailure
    }

    companion object {
        fun configuredOrNull(): RetrofitAuthRemoteDataSource? =
            RetrofitClient.createService(AuthApiService::class.java)?.let(::RetrofitAuthRemoteDataSource)
    }
}

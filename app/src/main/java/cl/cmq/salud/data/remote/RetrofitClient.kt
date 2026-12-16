package cl.cmq.salud.data.remote

import cl.cmq.salud.BuildConfig
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.URI

/** Builds Retrofit only when a valid HTTPS base URL is supplied for this build. */
object RetrofitClient {

    /** Returns null by default, so no HTTP client is created without explicit configuration. */
    fun configuredOrNull(baseUrl: String = BuildConfig.CMQ_API_BASE_URL): Retrofit? =
        baseUrl.takeIf { it.isNotBlank() }?.let(::create)

    /**
     * Creates the transport without declaring endpoints. Endpoint interfaces and DTOs
     * must follow the approved backend contract when it becomes available.
     */
    fun create(baseUrl: String): Retrofit {
        require(esBaseUrlValida(baseUrl)) {
            "CMQ API base URL must be an HTTPS URL ending in /, without credentials or query parameters."
        }

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    fun esBaseUrlValida(baseUrl: String): Boolean {
        val uri = runCatching { URI(baseUrl) }.getOrNull()
        return uri != null &&
            uri.scheme.equals("https", ignoreCase = true) &&
            !uri.host.isNullOrBlank() &&
            uri.rawUserInfo == null &&
            uri.rawQuery == null &&
            uri.rawFragment == null &&
            uri.rawPath.orEmpty().endsWith("/")
    }

    /** Creates a typed Retrofit service only when a host has been configured. */
    fun <T : Any> createService(
        serviceClass: Class<T>,
        baseUrl: String = BuildConfig.CMQ_API_BASE_URL
    ): T? = configuredOrNull(baseUrl)?.create(serviceClass)
}

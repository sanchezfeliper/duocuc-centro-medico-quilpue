package cl.cmq.salud.data.remote

import cl.cmq.salud.domain.model.Documento

/**
 * Boundary for a future backend adapter. The backend must derive the caller's
 * identity and document scope from its authenticated session; this contract
 * deliberately accepts no RUT or profile supplied by the app.
 */
fun interface DocumentoRemoteDataSource {
    suspend fun listarDocumentosAutorizados(): RemoteResult<List<Documento>>
}

/** Keeps HTTP rejections distinct from connection and configuration failures. */
sealed interface RemoteResult<out T> {
    data class Success<T>(val value: T) : RemoteResult<T>
    data class HttpFailure(val statusCode: Int) : RemoteResult<Nothing>
    data object TransportFailure : RemoteResult<Nothing>
    data object InvalidResponse : RemoteResult<Nothing>
    data object ContractUnavailable : RemoteResult<Nothing>
}

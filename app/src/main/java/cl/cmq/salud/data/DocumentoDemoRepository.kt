package cl.cmq.salud.data

import cl.cmq.salud.data.remote.RemoteResult
import cl.cmq.salud.data.remote.RetrofitDocumentoDemoRemoteDataSource
import cl.cmq.salud.domain.model.Documento

/** Separate demo transport; its synthetic responses are never written to Room. */
class DocumentoDemoRepository(
    private val remote: RetrofitDocumentoDemoRemoteDataSource?
) {
    val configurado: Boolean get() = remote != null

    suspend fun listarDocumentos(accessToken: String): RemoteResult<List<Documento>> =
        remote?.listarDocumentos(accessToken) ?: RemoteResult.ContractUnavailable
}

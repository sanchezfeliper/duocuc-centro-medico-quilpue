// di/AppContainer.kt
package cl.cmq.salud.di

import android.content.Context
import cl.cmq.salud.data.DocumentRepository
import cl.cmq.salud.data.DocumentoDemoRepository
import cl.cmq.salud.data.CuentaRepository
import cl.cmq.salud.data.TipoDocumentoRepository
import cl.cmq.salud.data.SeguridadRepository
import cl.cmq.salud.data.SolicitudCambioRepository
import cl.cmq.salud.data.local.AlmacenFotosLocales
import cl.cmq.salud.data.local.RoomDocumentoLocalDataSource
import cl.cmq.salud.data.remote.RetrofitDocumentoDemoRemoteDataSource
import cl.cmq.salud.data.remote.RetrofitAuthRemoteDataSource
import cl.cmq.salud.data.remote.RetrofitAccountSyncRemoteDataSource
import cl.cmq.salud.data.remote.RetrofitDocumentoApiRemoteDataSource
import cl.cmq.salud.data.room.dao.RegistroDao
import cl.cmq.salud.data.room.database.CmqSaludDatabase
import cl.cmq.salud.domain.session.SesionActual
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Contenedor de dependencias (Meta Semana 9).
 *
 * Inyecta manualmente la instancia unica del repositorio respaldado por SQLite.
 * Es la antesala de Hilt: los ViewModels piden la dependencia a este contenedor
 * en lugar de construirla, y en los tests se sigue inyectando un doble de
 * prueba por constructor.
 *
 * Tambien es la fuente unica de la sesion activa (separacion de perfiles):
 * quien entra queda aqui y las pantallas leen de aqui, en vez de repetir datos
 * ficticios dispersos. Solo vive en memoria: RF-02 exige limpiarla al cerrar.
 */
object AppContainer {

    private var repositorio: DocumentRepository? = null
    private var documentoDemoRepositoryInterno: DocumentoDemoRepository? = null
    private var authRemoteInterno: RetrofitAuthRemoteDataSource? = null
    private var accountSyncRemoteInterno: RetrofitAccountSyncRemoteDataSource? = null
    private var documentoApiRemoteInterno: RetrofitDocumentoApiRemoteDataSource? = null
    private var tokenApiInterno: String? = null
    private var almacenFotosInterno: AlmacenFotosLocales? = null
    private var registroDaoInterno: RegistroDao? = null
    private var cuentaRepositoryInterno: CuentaRepository? = null
    private var tipoDocumentoRepositoryInterno: TipoDocumentoRepository? = null
    private var seguridadRepositoryInterno: SeguridadRepository? = null
    private var solicitudCambioRepositoryInterno: SolicitudCambioRepository? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _sesionActual = MutableStateFlow<SesionActual?>(null)

    /**
     * Sesion activa observable: null mientras nadie ha iniciado sesion.
     * Las pantallas la observan para reaccionar al ingreso y al cierre.
     */
    val sesionActual: StateFlow<SesionActual?> = _sesionActual.asStateFlow()

    val documentRepository: DocumentRepository
        get() = repositorio
            ?: error("AppContainer no inicializado: llame a inicializar(context) en Application.onCreate")

    val documentoDemoRepositoryOrNull: DocumentoDemoRepository?
        get() = documentoDemoRepositoryInterno

    val authRemoteOrNull: RetrofitAuthRemoteDataSource?
        get() = authRemoteInterno

    val accountSyncRemoteOrNull: RetrofitAccountSyncRemoteDataSource?
        get() = accountSyncRemoteInterno

    val documentoApiRemoteOrNull: RetrofitDocumentoApiRemoteDataSource?
        get() = documentoApiRemoteInterno

    fun apiAccessToken(): String? = tokenApiInterno

    fun setApiAccessToken(token: String?) { tokenApiInterno = token }

    /** Almacen de las fotografias capturadas con la camara (Semana 9.3, RF-09). */
    val almacenFotos: AlmacenFotosLocales
        get() = almacenFotosInterno
            ?: error("AppContainer no inicializado: llame a inicializar(context) en Application.onCreate")

    val registroDao: RegistroDao
        get() = registroDaoInterno
            ?: error("AppContainer no inicializado: llame a inicializar(context) en Application.onCreate")

    val cuentaRepository: CuentaRepository
        get() = cuentaRepositoryInterno
            ?: error("AppContainer no inicializado: llame a inicializar(context) en Application.onCreate")

    val tipoDocumentoRepository: TipoDocumentoRepository
        get() = tipoDocumentoRepositoryInterno
            ?: error("AppContainer no inicializado: llame a inicializar(context) en Application.onCreate")

    val seguridadRepository: SeguridadRepository
        get() = seguridadRepositoryInterno
            ?: error("AppContainer no inicializado: llame a inicializar(context) en Application.onCreate")

    val solicitudCambioRepository: SolicitudCambioRepository
        get() = solicitudCambioRepositoryInterno
            ?: error("AppContainer no inicializado: llame a inicializar(context) en Application.onCreate")

    /** Abre sesion: Login la llama al resolver credenciales validas. */
    fun iniciarSesion(sesion: SesionActual) {
        _sesionActual.value = sesion
    }

    /** Cierra sesion y borra la identidad en memoria (RF-02). */
    fun cerrarSesion() {
        _sesionActual.value = null
        tokenApiInterno = null
    }

    /** Idempotente: se llama una vez desde CmqSaludApp. */
    fun inicializar(context: Context) {
        val app = context.applicationContext
        if (repositorio == null) {
            val database = CmqSaludDatabase.getInstance(app)
            registroDaoInterno = database.registroDao
            cuentaRepositoryInterno = CuentaRepository(database.cuentaDao)
            tipoDocumentoRepositoryInterno = TipoDocumentoRepository(database.tipoDocumentoDao)
            repositorio = DocumentRepository(RoomDocumentoLocalDataSource(database.documentoDao, database.registroDao), database.registroDao)
            documentoDemoRepositoryInterno = DocumentoDemoRepository(
                RetrofitDocumentoDemoRemoteDataSource.configuredOrNull()
            )
            authRemoteInterno = RetrofitAuthRemoteDataSource.configuredOrNull()
            accountSyncRemoteInterno = RetrofitAccountSyncRemoteDataSource.configuredOrNull()
            documentoApiRemoteInterno = RetrofitDocumentoApiRemoteDataSource.configuredOrNull()
            seguridadRepositoryInterno = SeguridadRepository(database.seguridadDao, database.cuentaDao, repositorio!!)
            solicitudCambioRepositoryInterno = SolicitudCambioRepository(database.solicitudCambioDao, repositorio!!, cuentaRepositoryInterno!!)
            scope.launch { cuentaRepositoryInterno?.sembrarCuentasDemo() }
            scope.launch { tipoDocumentoRepositoryInterno?.sembrarCatalogoInicial() }
        }
        if (almacenFotosInterno == null) {
            almacenFotosInterno = AlmacenFotosLocales(app)
        }
    }

    fun leerAdjunto(referencia: String): ByteArray? = almacenFotosInterno?.leerAdjunto(referencia)
}

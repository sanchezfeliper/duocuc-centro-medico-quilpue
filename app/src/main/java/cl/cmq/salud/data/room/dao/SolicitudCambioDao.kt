package cl.cmq.salud.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import cl.cmq.salud.data.room.entities.SolicitudCambioEntity

@Dao
interface SolicitudCambioDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertar(solicitud: SolicitudCambioEntity): Long

    @Query("SELECT * FROM solicitud_cambio WHERE solicitanteRut = :rut ORDER BY fechaSolicitud DESC, id DESC")
    suspend fun listarDelSolicitante(rut: String): List<SolicitudCambioEntity>

    @Query("SELECT * FROM solicitud_cambio WHERE estado = 'PENDIENTE' ORDER BY fechaSolicitud ASC, id ASC")
    suspend fun listarPendientes(): List<SolicitudCambioEntity>

    @Query("SELECT * FROM solicitud_cambio ORDER BY fechaSolicitud DESC, id DESC")
    suspend fun listarTodas(): List<SolicitudCambioEntity>

    @Query("SELECT * FROM solicitud_cambio WHERE id = :id LIMIT 1")
    suspend fun buscar(id: Long): SolicitudCambioEntity?

    @Update
    suspend fun actualizarDecision(solicitud: SolicitudCambioEntity): Int
}

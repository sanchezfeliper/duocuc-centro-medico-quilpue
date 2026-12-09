package cl.cmq.salud.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import cl.cmq.salud.data.room.entities.AuditoriaEntity
import cl.cmq.salud.data.room.entities.NotificacionEntity

@Dao
interface RegistroDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertarAuditoria(registro: AuditoriaEntity): Long

    @Query("SELECT * FROM auditoria ORDER BY fechaEpoch DESC, id DESC")
    suspend fun listarAuditoria(): List<AuditoriaEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertarNotificacion(notificacion: NotificacionEntity): Long

    @Query("SELECT * FROM notificacion WHERE destinatarioRut = :rut ORDER BY fechaEpoch DESC, id DESC")
    suspend fun listarNotificaciones(rut: String): List<NotificacionEntity>

    @Query("UPDATE notificacion SET leida = 1 WHERE id = :id AND destinatarioRut = :rut")
    suspend fun marcarLeida(id: Long, rut: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM notificacion WHERE destinatarioRut = :rut AND idDocumento = :idDocumento AND tipo = 'VENCIMIENTO')")
    suspend fun existeAlertaVencimiento(rut: String, idDocumento: Long): Boolean
}

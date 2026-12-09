package cl.cmq.salud.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import cl.cmq.salud.data.room.entities.AccesoExcepcionalEntity
import cl.cmq.salud.data.room.entities.IncidenteEntity

@Dao
interface SeguridadDao {
    @Insert suspend fun insertarSolicitud(item: AccesoExcepcionalEntity): Long
    @Query("SELECT * FROM acceso_excepcional WHERE solicitanteRut = :rut ORDER BY fechaSolicitud DESC")
    suspend fun solicitudesDe(rut: String): List<AccesoExcepcionalEntity>
    @Query("SELECT * FROM acceso_excepcional ORDER BY CASE estado WHEN 'PENDIENTE' THEN 0 ELSE 1 END, fechaSolicitud DESC")
    suspend fun listarSolicitudes(): List<AccesoExcepcionalEntity>
    @Query("SELECT * FROM acceso_excepcional WHERE id = :id LIMIT 1")
    suspend fun solicitud(id: Long): AccesoExcepcionalEntity?
    @Update suspend fun actualizarSolicitud(item: AccesoExcepcionalEntity)
    @Query("SELECT EXISTS(SELECT 1 FROM acceso_excepcional WHERE solicitanteRut = :rut AND idDocumento = :documento AND estado = 'APROBADA' AND venceEpoch > :ahora)")
    suspend fun tieneAcceso(rut: String, documento: Long, ahora: Long): Boolean

    @Insert suspend fun insertarIncidente(item: IncidenteEntity): Long
    @Query("SELECT * FROM incidente ORDER BY CASE estado WHEN 'ABIERTO' THEN 0 WHEN 'EN_REVISION' THEN 1 ELSE 2 END, fechaActualizacion DESC")
    suspend fun listarIncidentes(): List<IncidenteEntity>
    @Query("SELECT * FROM incidente WHERE id = :id LIMIT 1")
    suspend fun incidente(id: Long): IncidenteEntity?
    @Update suspend fun actualizarIncidente(item: IncidenteEntity)
}

package cl.cmq.salud.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import cl.cmq.salud.data.room.entities.CuentaEntity
import cl.cmq.salud.data.room.entities.IntentosAccesoEntity

@Dao
interface CuentaDao {
    @Query("SELECT * FROM intentos_acceso WHERE id = 1")
    suspend fun estadoAcceso(): IntentosAccesoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarEstadoAcceso(estado: IntentosAccesoEntity)

    @Query("SELECT * FROM cuenta ORDER BY nombreCompleto")
    suspend fun listar(): List<CuentaEntity>

    @Query("SELECT * FROM cuenta WHERE perfil = :perfil AND activa = 1")
    suspend fun listarActivasPorPerfil(perfil: String): List<CuentaEntity>

    @Query("SELECT * FROM cuenta WHERE rut = :rut LIMIT 1")
    suspend fun buscar(rut: String): CuentaEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertar(cuenta: CuentaEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertarSiNoExiste(cuenta: CuentaEntity): Long

    @Update
    suspend fun actualizar(cuenta: CuentaEntity)

    @Query("UPDATE cuenta SET activa = :activa WHERE rut = :rut")
    suspend fun cambiarEstado(rut: String, activa: Boolean): Int
}

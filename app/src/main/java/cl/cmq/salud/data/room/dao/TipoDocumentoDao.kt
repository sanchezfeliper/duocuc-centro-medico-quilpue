package cl.cmq.salud.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import cl.cmq.salud.data.room.entities.TipoDocumentoEntity

@Dao
interface TipoDocumentoDao {
    @Query("SELECT * FROM tipo_documental WHERE activo = 1 ORDER BY nombre")
    suspend fun listarActivos(): List<TipoDocumentoEntity>

    @Query("SELECT * FROM tipo_documental ORDER BY nombre")
    suspend fun listarTodos(): List<TipoDocumentoEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM tipo_documental WHERE lower(nombre) = lower(:nombre))")
    suspend fun existeNombre(nombre: String): Boolean

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertar(tipo: TipoDocumentoEntity): Long

    @Update
    suspend fun actualizar(tipo: TipoDocumentoEntity)

    @Query("UPDATE tipo_documental SET activo = :activo WHERE id = :id")
    suspend fun cambiarEstado(id: Long, activo: Boolean): Int
}

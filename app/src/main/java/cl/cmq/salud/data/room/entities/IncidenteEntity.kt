package cl.cmq.salud.data.room.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "incidente", indices = [Index("estado"), Index("fechaCreacion")])
data class IncidenteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val reportadoPorRut: String,
    val categoria: String,
    val descripcion: String,
    val severidad: String,
    val estado: String = "ABIERTO",
    val fechaCreacion: Long,
    val fechaActualizacion: Long,
    val notaResolucion: String? = null
)

package cl.cmq.salud.data.room.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "auditoria", indices = [Index("actorRut"), Index("fechaEpoch")])
data class AuditoriaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val actorRut: String,
    val accion: String,
    val recurso: String,
    val idDocumento: Long? = null,
    val fechaEpoch: Long,
    val detalle: String
)

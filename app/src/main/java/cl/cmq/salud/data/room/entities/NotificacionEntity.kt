package cl.cmq.salud.data.room.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "notificacion", indices = [Index("destinatarioRut"), Index("fechaEpoch")])
data class NotificacionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val destinatarioRut: String,
    val idDocumento: Long? = null,
    val tipo: String,
    val titulo: String,
    val mensaje: String,
    val fechaEpoch: Long,
    val leida: Boolean = false
)

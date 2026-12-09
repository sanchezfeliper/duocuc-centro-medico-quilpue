package cl.cmq.salud.data.room.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "acceso_excepcional", indices = [Index("solicitanteRut"), Index("idDocumento"), Index("estado")])
data class AccesoExcepcionalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val solicitanteRut: String,
    val idDocumento: Long,
    val justificacion: String,
    val estado: String = "PENDIENTE",
    val fechaSolicitud: Long,
    val autorizadorRut: String? = null,
    val motivoDecision: String? = null,
    val fechaDecision: Long? = null,
    val venceEpoch: Long? = null
)

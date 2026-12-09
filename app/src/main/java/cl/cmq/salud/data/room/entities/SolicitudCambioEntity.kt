package cl.cmq.salud.data.room.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Solicitud inmutable en su contenido; solo la decisión puede cambiar de pendiente a final. */
@Entity(
    tableName = "solicitud_cambio",
    indices = [Index("solicitanteRut"), Index("rutFuncionario"), Index("estado"), Index("fechaSolicitud")]
)
data class SolicitudCambioEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val solicitanteRut: String,
    val rutFuncionario: String,
    val campo: String,
    val valorAnterior: String?,
    val valorPropuesto: String,
    val justificacion: String,
    val estado: String = "PENDIENTE",
    val fechaSolicitud: Long,
    val revisorRut: String? = null,
    val observacion: String? = null,
    val fechaDecision: Long? = null
)

package cl.cmq.salud.data.room.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "tipo_documental", indices = [Index(value = ["nombre"], unique = true)])
data class TipoDocumentoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nombre: String,
    val descripcion: String,
    val diasVigencia: Int?,
    val requiereValidacion: Boolean,
    val activo: Boolean = true
)

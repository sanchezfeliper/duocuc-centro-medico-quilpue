package cl.cmq.salud.data.room.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "intentos_acceso")
data class IntentosAccesoEntity(
    @PrimaryKey val id: Int = 1,
    val fallos: Int = 0,
    val bloqueoHasta: Long = 0
)

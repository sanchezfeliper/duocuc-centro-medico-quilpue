package cl.cmq.salud.data.room.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cuenta")
data class CuentaEntity(
    @PrimaryKey val rut: String,
    val nombreCompleto: String,
    val correo: String,
    val perfil: String,
    val centroAsignado: String?,
    val tipoContrato: String,
    val passwordHash: String,
    val passwordSalt: String,
    val activa: Boolean = true,
    val fechaCreacion: Long
)

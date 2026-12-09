package cl.cmq.salud.data

import cl.cmq.salud.data.room.dao.TipoDocumentoDao
import cl.cmq.salud.data.room.entities.TipoDocumentoEntity

class TipoDocumentoRepository(private val dao: TipoDocumentoDao) {
    suspend fun sembrarCatalogoInicial() {
        val nombres = listOf(
            "Contrato de trabajo",
            "Certificado de capacitación",
            "Licencia médica",
            "Permiso administrativo",
            "Anexo de contrato"
        )
        nombres.forEach { nombre ->
            if (!dao.existeNombre(nombre)) {
                dao.insertar(TipoDocumentoEntity(nombre = nombre, descripcion = "", diasVigencia = null, requiereValidacion = true))
            }
        }
    }

    suspend fun listarActivos(): List<TipoDocumentoEntity> = dao.listarActivos()
    suspend fun listarTodos(): List<TipoDocumentoEntity> = dao.listarTodos()

    suspend fun crear(nombre: String, descripcion: String, diasVigencia: Int?): String? {
        val limpio = nombre.trim()
        if (limpio.length < 3) return "El nombre debe tener al menos 3 caracteres."
        if (dao.existeNombre(limpio)) return "Ya existe un tipo documental con ese nombre."
        if (diasVigencia != null && diasVigencia <= 0) return "La vigencia debe ser mayor que cero días."
        dao.insertar(
            TipoDocumentoEntity(
                nombre = limpio,
                descripcion = descripcion.trim(),
                diasVigencia = diasVigencia,
                requiereValidacion = true
            )
        )
        return null
    }

    suspend fun cambiarEstado(id: Long, activo: Boolean): Boolean = dao.cambiarEstado(id, activo) > 0
}

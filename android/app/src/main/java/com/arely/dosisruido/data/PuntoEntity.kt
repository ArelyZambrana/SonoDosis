package com.arely.dosisruido.data

import androidx.room.Entity
import androidx.room.Index
import com.arely.dosisruido.domain.TimelinePoint

/**
 * Un minuto de una jornada, para el detalle. Se queda en el teléfono: la sincronización solo envía el
 * resumen de `JornadaEntity`. No lleva clave foránea a propósito: `JornadaDao.guardar` reemplaza la fila
 * de la jornada en cada guardado y un borrado en cascada se llevaría los puntos.
 */
@Entity(tableName = "punto", primaryKeys = ["clientUuid", "minuto"], indices = [Index("clientUuid")])
data class PuntoEntity(
    val clientUuid: String,
    val minuto: Int,
    val laeqDb: Double,
    val maxDb: Double,
    val segundos: Int,
    val segBolsillo: Int,
    val dosis: Double,
) {
    fun toPoint() = TimelinePoint(minuto, laeqDb, maxDb, segundos, segBolsillo, dosis)
}

fun TimelinePoint.toEntity(clientUuid: String) = PuntoEntity(clientUuid, minute, laeqDb, maxDb, seconds, pocketSeconds, dosePct)

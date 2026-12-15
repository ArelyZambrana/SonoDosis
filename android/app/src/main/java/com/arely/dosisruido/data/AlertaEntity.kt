package com.arely.dosisruido.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Entidad Alerta del informe (Tabla 9): id, jornada, hora y umbral (50 % o 100 %).
 *
 * Se guarda en el teléfono, igual que el detalle por minuto. No lleva clave foránea por la misma razón que
 * `PuntoEntity`: `JornadaDao.guardar` reemplaza la fila de la jornada y un borrado en cascada se llevaría las
 * alertas. El índice único (jornada, umbral) evita duplicados aunque la jornada se guarde muchas veces.
 */
@Entity(
    tableName = "alerta",
    indices = [Index(value = ["clientUuid", "umbral"], unique = true), Index("clientUuid")],
)
data class AlertaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** La jornada a la que pertenece (`JornadaEntity.clientUuid`). */
    val clientUuid: String,
    /** Hora en que se cruzó el umbral, en milisegundos desde 1970. */
    val horaMs: Long,
    /** 50 o 100 (% de la dosis diaria). */
    val umbral: Int,
)

/**
 * Convierte los umbrales cruzados en un bloque de 1 s en filas de la tabla. Si un bloque muy ruidoso cruza
 * el 50 % y el 100 % a la vez, se guardan las dos (aunque en pantalla solo se avise del más alto).
 */
fun alertasNuevas(clientUuid: String, horaMs: Long, umbralesPct: List<Double>): List<AlertaEntity> =
    umbralesPct.distinct().sorted().map { AlertaEntity(clientUuid = clientUuid, horaMs = horaMs, umbral = it.toInt()) }

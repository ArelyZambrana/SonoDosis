package com.arely.dosisruido.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Entidad Alerta del informe (Tabla 9): id, jornada, hora y umbral (50 % o 100 %). */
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

/** Convierte los umbrales cruzados en un bloque de 1 s en filas de la tabla. */
fun alertasNuevas(clientUuid: String, horaMs: Long, umbralesPct: List<Double>): List<AlertaEntity> =
    umbralesPct.distinct().sorted().map { AlertaEntity(clientUuid = clientUuid, horaMs = horaMs, umbral = it.toInt()) }

package com.arely.dosisruido.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.arely.dosisruido.domain.MeasurementSession
import com.arely.dosisruido.domain.Status

/**
 * Resumen de una jornada guardado en el teléfono. Nunca contiene audio ni niveles segundo a
 * segundo (RNF02). Los campos coinciden con lo que acepta `POST /api/v1/sync/jornadas`, de modo
 * que la sincronización (RF07) solo tiene que enviar lo no sincronizado.
 */
@Entity(tableName = "jornada")
data class JornadaEntity(
    /** UUID generado al iniciar; sirve de clave local y de clave de idempotencia en el servidor. */
    @PrimaryKey val clientUuid: String,
    val inicioMs: Long,
    val finMs: Long,
    /** `false` mientras la jornada sigue midiendo (o si la app murió sin cerrarla). */
    val cerrada: Boolean,
    val laeqDb: Double?,
    val maxDb: Double?,
    val dosisLow: Double,
    val dosis: Double,
    val dosisHigh: Double,
    val twaDb: Double?,
    /** "determined" o "insufficient_data", igual que en el servidor. */
    val estado: String,
    val cobertura: Double,
    /** Segundos medidos con el teléfono en el bolsillo. */
    val nBolsillo: Int,
    val sinCalibrar: Boolean,
    val fuente: String,
    val sincronizada: Boolean = false,
) {
    val duracionS: Long get() = (finMs - inicioMs) / 1000
}

/** Estado actual de una sesión como fila del historial. */
fun MeasurementSession.toEntity(
    clientUuid: String,
    inicioMs: Long,
    finMs: Long,
    cerrada: Boolean,
    fuente: String,
): JornadaEntity {
    val r = snapshot()
    val s = summary()
    return JornadaEntity(
        clientUuid = clientUuid,
        inicioMs = inicioMs,
        finMs = finMs,
        cerrada = cerrada,
        laeqDb = s.laeqDb,
        maxDb = s.maxDb,
        dosisLow = r.dosePctLow,
        dosis = r.dosePct,
        dosisHigh = r.dosePctHigh,
        twaDb = r.twaDb,
        estado = if (r.status == Status.DETERMINED) "determined" else "insufficient_data",
        cobertura = r.coverage,
        nBolsillo = r.nPocketSegments,
        sinCalibrar = !calibrated,
        fuente = fuente,
    )
}

package com.arely.dosisruido.precision

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Prueba de precisión: comparar lo que mide la app con un sonómetro, punto por punto, para validar (RNF01) y
 * para calcular el perfil de calibración. Sin dependencias de Android, para poder probarlo en la JVM.
 *
 * Nada de esto se envía al servidor: se guarda en el teléfono y la persona lo exporta a CSV si quiere.
 */
data class PrecisionRecord(
    val timeMs: Long,
    /** "marca modelo", tal como lo informa Android. */
    val phone: String,
    /** Lo que marcó el sonómetro, en dB(A). */
    val referenceDba: Double,
    /** Promedio (LAeq) de la app en el tramo, SIN perfil de calibración. Es el dato que usa el cálculo del perfil. */
    val appRawDba: Double,
    /** El mismo promedio con el perfil aplicado: lo que la app muestra. Igual a [appRawDba] si no hay perfil. */
    val appDba: Double,
    val windowS: Int,
    /** Corrección del perfil aplicado; `null` = sin perfil (sin calibrar). */
    val offsetDb: Double?,
    /** Si en el tramo el micrófono llegó al tope (saturó): el valor de la app no es fiable. */
    val clipped: Boolean,
    val source: String,
    val note: String,
) {
    /** Positivo = la app marca más que el sonómetro. Se compara lo que la app muestra (con perfil, si lo hay). */
    val differenceDb: Double get() = round1(appDba - referenceDba)
}

/** Promedio de energía (LAeq) de los bloques de 1 s desde el último [reset]. No es seguro entre hilos: quien lo use, sincroniza. */
class LaeqWindow {
    private var energy = 0.0
    private var rawEnergy = 0.0
    var seconds = 0.0
        private set
    var clipped = false
        private set

    fun add(rawDba: Double, correctedDba: Double, durationS: Double, blockClipped: Boolean) {
        energy += durationS * 10.0.pow(correctedDba / 10.0)
        rawEnergy += durationS * 10.0.pow(rawDba / 10.0)
        seconds += durationS
        if (blockClipped) clipped = true
    }

    fun laeq(): Double? = if (seconds > 0) 10 * log10(energy / seconds) else null
    fun rawLaeq(): Double? = if (seconds > 0) 10 * log10(rawEnergy / seconds) else null

    fun reset() {
        energy = 0.0; rawEnergy = 0.0; seconds = 0.0; clipped = false
    }
}

data class PrecisionStats(
    val n: Int,
    val meanDiffDb: Double,
    val meanAbsDiffDb: Double,
    val maxAbsDiffDb: Double,
    /** Cuántas comparaciones quedaron dentro de ±[toleranceDb]. */
    val withinTolerance: Int,
    val toleranceDb: Double,
)

/** Meta del informe (RNF01): ±2 dB(A). */
const val PRECISION_TOLERANCE_DB = 2.0

/** Menos segundos que esto no es un promedio: un golpe de ruido puede cambiarlo todo. */
const val PRECISION_MIN_WINDOW_S = 10

fun summarize(records: List<PrecisionRecord>, toleranceDb: Double = PRECISION_TOLERANCE_DB): PrecisionStats? {
    if (records.isEmpty()) return null
    val d = records.map { it.differenceDb }
    return PrecisionStats(
        n = d.size,
        meanDiffDb = round1(d.average()),
        meanAbsDiffDb = round1(d.map { abs(it) }.average()),
        maxAbsDiffDb = d.maxOf { abs(it) },
        withinTolerance = d.count { abs(it) <= toleranceDb + 1e-9 },
        toleranceDb = toleranceDb,
    )
}

/** Lee lo que escribió la persona ("84,5" o "84.5"). `null` si no es un número razonable para un sonómetro. */
fun parseReference(text: String): Double? {
    val v = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
    return if (v in 20.0..140.0) v else null
}

fun round1(v: Double): Double = (v * 10).roundToLong() / 10.0

// Las tres primeras columnas son las que lee `backend/app/domain/calibration_fit.py` (telefono, referencia_dba,
// app_dba), así el archivo sirve directo para calcular el perfil. `app_dba` va SIN perfil, como pide el protocolo.

val CSV_HEADER = listOf(
    "telefono", "referencia_dba", "app_dba", "app_mostrado_dba", "diferencia_db", "segundos",
    "perfil_offset_db", "saturo", "fuente", "fecha", "nota",
)

private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

private fun num(v: Double) = String.format(Locale.ROOT, "%.1f", v)

private fun quote(field: String): String =
    if (field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + field.replace("\"", "\"\"") + "\"" else field

fun toCsv(records: List<PrecisionRecord>, zone: ZoneId = ZoneId.systemDefault()): String {
    val sb = StringBuilder()
    sb.append(CSV_HEADER.joinToString(",")).append("\r\n")
    for (r in records) {
        val fields = listOf(
            r.phone,
            num(r.referenceDba),
            num(r.appRawDba),
            num(r.appDba),
            num(r.differenceDb),
            r.windowS.toString(),
            r.offsetDb?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "",
            if (r.clipped) "si" else "no",
            r.source,
            LocalDateTime.ofInstant(Instant.ofEpochMilli(r.timeMs), zone).format(DATE_FMT),
            r.note,
        )
        sb.append(fields.joinToString(",") { quote(it) }).append("\r\n")
    }
    return sb.toString()
}

/** Separa un CSV en filas y campos, respetando comillas (una nota puede llevar comas o comillas). */
private fun splitCsv(text: String): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val field = StringBuilder()
    var inQuotes = false
    var i = 0
    fun endField() { row.add(field.toString()); field.clear() }
    fun endRow() { endField(); if (!(row.size == 1 && row[0].isEmpty())) rows.add(row); row = mutableListOf() }
    while (i < text.length) {
        val c = text[i]
        if (inQuotes) {
            if (c == '"') {
                if (i + 1 < text.length && text[i + 1] == '"') { field.append('"'); i++ } else inQuotes = false
            } else field.append(c)
        } else when (c) {
            '"' -> inQuotes = true
            ',' -> endField()
            '\r' -> {}
            '\n' -> endRow()
            else -> field.append(c)
        }
        i++
    }
    if (field.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

/** Lee lo que escribió [toCsv]. Las filas dañadas se saltan en vez de perder todo lo guardado. */
fun parseCsv(text: String, zone: ZoneId = ZoneId.systemDefault()): List<PrecisionRecord> {
    val rows = splitCsv(text.removePrefix("﻿"))
    if (rows.isEmpty() || rows[0] != CSV_HEADER) return emptyList()
    return rows.drop(1).mapNotNull { f ->
        if (f.size != CSV_HEADER.size) return@mapNotNull null
        try {
            PrecisionRecord(
                timeMs = LocalDateTime.parse(f[9], DATE_FMT).atZone(zone).toInstant().toEpochMilli(),
                phone = f[0],
                referenceDba = f[1].toDouble(),
                appRawDba = f[2].toDouble(),
                appDba = f[3].toDouble(),
                windowS = f[5].toInt(),
                offsetDb = f[6].ifEmpty { null }?.toDouble(),
                clipped = f[7] == "si",
                source = f[8],
                note = f[10],
            )
        } catch (_: RuntimeException) {
            null
        }
    }
}

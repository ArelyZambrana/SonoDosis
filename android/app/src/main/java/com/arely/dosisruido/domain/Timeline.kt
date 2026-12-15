package com.arely.dosisruido.domain

import kotlin.math.log10
import kotlin.math.pow

/**
 * Un minuto de la jornada, para el detalle y los gráficos del historial (RF06). Es un dato LOCAL: no se
 * envía al servidor (la sincronización solo manda el resumen) y se borra junto con el historial.
 * Nunca contiene audio.
 */
data class TimelinePoint(
    val minute: Int, // 0 = primer minuto de la jornada
    val laeqDb: Double, // nivel equivalente del minuto, ya con la corrección del perfil
    val maxDb: Double, // mayor nivel por segundo dentro del minuto
    val seconds: Int, // 60, salvo el último minuto (parcial)
    val pocketSeconds: Int,
    val dosePct: Double, // dosis acumulada (valor central) al final del minuto
) {
    /** Más de la mitad del minuto con el teléfono en el bolsillo: el nivel real pudo ser mayor. */
    val mostlyInPocket: Boolean get() = pocketSeconds * 2 > seconds
}

/** Va juntando los bloques de 1 s de una sesión en puntos por minuto. */
class TimelineRecorder(private val bucketSeconds: Int = 60) {
    private class Bucket {
        var energy = 0.0 // Σ 10^(L/10)
        var max = Double.NEGATIVE_INFINITY
        var seconds = 0
        var pocket = 0
        var dose = 0.0
    }

    private val buckets = ArrayList<Bucket>()
    private var totalSeconds = 0

    /** Un bloque de 1 s: su nivel, si estuvo en bolsillo y la dosis acumulada después de él. */
    @Synchronized
    fun add(levelDba: Double, inPocket: Boolean, dosePctAfter: Double) {
        val index = totalSeconds / bucketSeconds
        if (index == buckets.size) buckets += Bucket()
        val b = buckets[index]
        b.energy += 10.0.pow(levelDba / 10.0)
        if (levelDba > b.max) b.max = levelDba
        b.seconds++
        if (inPocket) b.pocket++
        b.dose = dosePctAfter
        totalSeconds++
    }

    /**
     * Puntos desde el minuto `fromMinute`, incluido el minuto en curso (parcial). El servicio guarda desde el
     * último minuto ya escrito: ese se reescribe porque pudo seguir llenándose.
     */
    @Synchronized
    fun pointsSince(fromMinute: Int = 0): List<TimelinePoint> =
        (fromMinute.coerceAtLeast(0) until buckets.size).map { i ->
            val b = buckets[i]
            TimelinePoint(
                minute = i,
                laeqDb = 10.0 * log10(b.energy / b.seconds),
                maxDb = b.max,
                seconds = b.seconds,
                pocketSeconds = b.pocket,
                dosePct = b.dose,
            )
        }
}

/** Resumen de los puntos para mostrar junto al gráfico. */
data class TimelineSummary(
    val loudest: TimelinePoint?,
    /** Segundos de la jornada en minutos cuyo nivel equivalente fue de 85 dB(A) o más. */
    val secondsAtOrAboveCriterion: Int,
)

fun summarize(points: List<TimelinePoint>, thresholdDb: Double = NTS_002_17.criterionDb): TimelineSummary =
    TimelineSummary(
        loudest = points.maxByOrNull { it.laeqDb },
        secondsAtOrAboveCriterion = points.filter { it.laeqDb >= thresholdDb }.sumOf { it.seconds },
    )

/** Separación entre marcas del eje de tiempo (en minutos) para que quepan unas 4–6 etiquetas. */
fun timeAxisStepMinutes(totalMinutes: Int): Int {
    val candidates = intArrayOf(1, 2, 5, 10, 15, 30, 60, 120, 240)
    return candidates.firstOrNull { totalMinutes / it <= 5 } ?: candidates.last()
}

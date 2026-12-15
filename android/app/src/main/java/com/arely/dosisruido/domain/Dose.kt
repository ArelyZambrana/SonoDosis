package com.arely.dosisruido.domain

import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow

/*
 * Motor de dosis de ruido ocupacional. Es el equivalente en Kotlin de
 * backend/app/domain/dose.py y ambos deben pasar shared/test-vectors/dose_vectors.json.
 *
 * Es una ESTIMACIÓN con un teléfono, no una medición certificada. Toda salida lleva un rango
 * (bajo / central / alto) y un estado explícito. Los parámetros marcados PROVISIONAL son
 * hipótesis a medir en la calibración, no hechos confirmados.
 */

data class Criterion(
    val name: String,
    val criterionDb: Double,
    val exchangeDb: Double,
    val criterionHours: Double = 8.0,
    val thresholdDb: Double? = null,
) {
    fun permissibleHours(levelDba: Double): Double =
        criterionHours / 2.0.pow((levelDba - criterionDb) / exchangeDb)
}

/** NTS-002/17: 85 dB(A) en 8 h, tasa de intercambio 3 dB (informe, sec. 4.5). */
val NTS_002_17 = Criterion("NTS-002/17", criterionDb = 85.0, exchangeDb = 3.0)

/** Solo para comparar y probar el umbral inferior; no es la norma del proyecto. */
val OSHA_PEL = Criterion("OSHA PEL (comparación)", criterionDb = 90.0, exchangeDb = 5.0, thresholdDb = 80.0)

enum class SegmentFlag { IN_POCKET }

/** Tramo con un LAeq medido por el teléfono. `levelDba == null` = sin medición válida. */
data class Segment(
    val durationS: Double,
    val levelDba: Double?,
    val flags: Set<SegmentFlag> = emptySet(),
)

/** Corrección por grupo de micrófono. */
data class MicProfile(
    val groupId: String = "generico",
    val offsetDb: Double = 0.0,
    val uncertaintyDb: Double = 6.0, // PROVISIONAL hasta calibrar contra un sonómetro
    val saturationDb: Double = 100.0, // PROVISIONAL
)

/** Tratamiento de tramos dudosos. Todos los valores son PROVISIONALES. */
data class QualityPolicy(
    val pocketOffsetDb: Double = 0.0,
    val pocketMaxExtraDb: Double = 10.0,
    val saturationExtraDb: Double = 10.0,
    val minCoverage: Double = 0.8,
)

enum class Status { DETERMINED, INSUFFICIENT_DATA }

data class DoseResult(
    val status: Status,
    val dosePctLow: Double,
    val dosePct: Double,
    val dosePctHigh: Double,
    val twaDb: Double?,
    val coverage: Double,
    val observedHours: Double,
    val nPocketSegments: Int,
    val nSaturatedSegments: Int,
)

fun twaFromDose(dosePct: Double, criterion: Criterion): Double? {
    if (dosePct <= 0) return null
    return criterion.criterionDb + criterion.exchangeDb / log10(2.0) * log10(dosePct / 100.0)
}

/** Horas que se pueden seguir a `levelDba` antes de llegar al 100 % (base de los avisos). */
fun remainingHours(currentDosePct: Double, levelDba: Double, criterion: Criterion = NTS_002_17): Double {
    val remaining = maxOf(0.0, 100.0 - currentDosePct) / 100.0
    return remaining * criterion.permissibleHours(levelDba)
}

/**
 * Acumula dosis tramo a tramo (uso en tiempo real). `evaluate` usa esta misma clase, así que
 * el cálculo incremental y el de lote no pueden divergir.
 */
class DoseAccumulator(
    private val criterion: Criterion = NTS_002_17,
    private val mic: MicProfile = MicProfile(),
    private val policy: QualityPolicy = QualityPolicy(),
) {
    private var low = 0.0
    private var mid = 0.0
    private var high = 0.0
    private var totalS = 0.0
    private var validS = 0.0
    private var nPocket = 0
    private var nSaturated = 0

    fun add(seg: Segment) {
        totalS += seg.durationS
        val level = seg.levelDba ?: return
        validS += seg.durationS
        if (seg.durationS <= 0) return

        val raw = level + mic.offsetDb
        var lo = raw - mic.uncertaintyDb
        var c = raw
        var hi = raw + mic.uncertaintyDb

        val saturated = raw >= mic.saturationDb
        if (saturated) hi = maxOf(hi, raw + policy.saturationExtraDb) // el nivel real es >= lo medido

        val inPocket = SegmentFlag.IN_POCKET in seg.flags
        if (inPocket) { // atenuación >= 0: el nivel real es >= lo medido
            c += policy.pocketOffsetDb
            hi += policy.pocketMaxExtraDb
        }

        val hours = seg.durationS / 3600.0
        low += dosePct(lo, hours)
        mid += dosePct(c, hours)
        high += dosePct(hi, hours)
        if (inPocket) nPocket++
        if (saturated) nSaturated++
    }

    private fun dosePct(levelDba: Double, hours: Double): Double {
        val threshold = criterion.thresholdDb
        if (threshold != null && levelDba < threshold) return 0.0
        return 100.0 * hours / criterion.permissibleHours(levelDba)
    }

    /** `expectedDurationS`: duración esperada de la jornada; si es null se usa lo entregado. */
    fun snapshot(expectedDurationS: Double? = null): DoseResult {
        val expected = expectedDurationS ?: totalS
        val coverage = if (expected > 0) min(1.0, validS / expected) else 0.0
        return DoseResult(
            status = if (coverage >= policy.minCoverage) Status.DETERMINED else Status.INSUFFICIENT_DATA,
            dosePctLow = low,
            dosePct = mid,
            dosePctHigh = high,
            twaDb = twaFromDose(mid, criterion),
            coverage = coverage,
            observedHours = validS / 3600.0,
            nPocketSegments = nPocket,
            nSaturatedSegments = nSaturated,
        )
    }
}

fun evaluate(
    segments: List<Segment>,
    mic: MicProfile = MicProfile(),
    criterion: Criterion = NTS_002_17,
    policy: QualityPolicy = QualityPolicy(),
    expectedDurationS: Double? = null,
): DoseResult {
    val acc = DoseAccumulator(criterion, mic, policy)
    segments.forEach(acc::add)
    return acc.snapshot(expectedDurationS)
}

/** Avisos de dosis (RF05): una alerta por umbral y por jornada, sobre la dosis central. */
class AlertTracker(private val thresholdsPct: List<Double> = DEFAULT_THRESHOLDS_PCT) {
    private val fired = mutableSetOf<Double>()

    companion object {
        val DEFAULT_THRESHOLDS_PCT = listOf(50.0, 100.0)

        /**
         * Mayor umbral que la dosis ya alcanzó, o `null` si todavía no llegó al primero. Sirve para el
         * aviso en pantalla, que depende del estado (no de un evento): al abrir la app a mitad de jornada
         * debe verse, y en una jornada nueva debe desaparecer.
         */
        fun highestReached(dosePct: Double, thresholdsPct: List<Double> = DEFAULT_THRESHOLDS_PCT): Double? =
            thresholdsPct.filter { dosePct >= it }.maxOrNull()
    }

    /** Devuelve los umbrales que se cruzaron por primera vez con esta dosis. */
    fun update(dosePct: Double): List<Double> {
        val crossed = thresholdsPct.filter { dosePct >= it && fired.add(it) }
        return crossed
    }
}

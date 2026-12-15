package com.arely.dosisruido.domain

import com.arely.dosisruido.dsp.BlockLevel
import kotlin.math.log10
import kotlin.math.pow

/**
 * Convierte dBFS en dB SPL. PROVISIONAL: se supone que 0 dBFS equivale a 120 dB SPL en todos
 * los teléfonos. No es cierto: cada modelo difiere, y justamente eso lo corrigen los perfiles
 * por grupo de micrófono (experimento de calibración, incremento 2). Hasta entonces, las cifras
 * de la app se muestran como "sin calibrar".
 */
const val NOMINAL_FULL_SCALE_SPL_DB = 120.0

/** Piso de ruido típico de un micrófono de teléfono: por debajo, el número no significa nada. PROVISIONAL. */
const val LEVEL_FLOOR_DBA = 30.0

data class Update(
    val levelDba: Double, // nivel del último bloque, ya con la corrección del perfil
    val result: DoseResult,
    val newAlerts: List<Double>, // umbrales (%) cruzados por primera vez en este bloque
    val calibrated: Boolean,
    val uncertaintyDb: Double, // ± del perfil aplicado (el supuesto si no hay calibración)
    val remainingHoursAtLevel: Double,
    val clipped: Boolean,
    val inPocket: Boolean,
)

/** Resumen de lo medido hasta ahora; es lo que se guarda en el historial. */
data class SessionSummary(
    val laeqDb: Double?, // nivel equivalente de la jornada (promedio de energía); null si no hay datos
    val maxDb: Double?, // mayor nivel de un bloque de 1 s
    val seconds: Double,
)

/** Une medición, dosis y avisos de una jornada. Sin dependencias de Android. */
class MeasurementSession(
    private val mic: MicProfile = MicProfile(),
    val calibrated: Boolean = false,
    private val criterion: Criterion = NTS_002_17,
    policy: QualityPolicy = QualityPolicy(),
    private val fullScaleSplDb: Double = NOMINAL_FULL_SCALE_SPL_DB,
) {
    private val acc = DoseAccumulator(criterion, mic, policy)
    private val alerts = AlertTracker()
    private var energy = 0.0 // Σ duración · 10^(L/10)
    private var seconds = 0.0
    private var maxDb: Double? = null

    fun onBlock(block: BlockLevel, inPocket: Boolean = false): Update {
        val rawDba = block.laeqDbfs + fullScaleSplDb
        val flags = if (inPocket) setOf(SegmentFlag.IN_POCKET) else emptySet()
        acc.add(Segment(block.durationS, rawDba, flags))
        val result = acc.snapshot()
        val level = rawDba + mic.offsetDb
        energy += block.durationS * 10.0.pow(level / 10.0)
        seconds += block.durationS
        maxDb = maxOf(maxDb ?: level, level)
        return Update(
            levelDba = level,
            result = result,
            newAlerts = alerts.update(result.dosePct),
            calibrated = calibrated,
            uncertaintyDb = mic.uncertaintyDb,
            remainingHoursAtLevel = remainingHours(result.dosePct, level, criterion),
            clipped = block.clipped,
            inPocket = inPocket,
        )
    }

    fun summary(): SessionSummary = SessionSummary(
        laeqDb = if (seconds > 0) 10 * log10(energy / seconds) else null,
        maxDb = maxDb,
        seconds = seconds,
    )

    fun snapshot(expectedDurationS: Double? = null): DoseResult = acc.snapshot(expectedDurationS)
}

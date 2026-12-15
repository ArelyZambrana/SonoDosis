package com.arely.dosisruido.dsp

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt

/**
 * Nivel de un bloque de audio, en dB respecto a escala completa (dBFS), ponderado A.
 * Un seno de amplitud 1,0 (escala completa) da −3,01 dBFS.
 */
data class BlockLevel(
    val laeqDbfs: Double,
    val peakDbfs: Double, // pico sin ponderar
    val clipped: Boolean, // alguna muestra llegó al tope del conversor
    val durationS: Double,
)

/**
 * Convierte la señal del micrófono en niveles por bloque (por defecto 1 s, RF01).
 * No guarda audio: cada muestra se procesa y se descarta (RNF02).
 */
class LevelMeter(private val sampleRate: Int, blockSeconds: Double = 1.0) {
    private val filter = AWeightingFilter(sampleRate.toDouble())
    private val blockSize = (sampleRate * blockSeconds).roundToInt()
    private var n = 0
    private var sumSq = 0.0
    private var peak = 0.0
    private var clipped = false

    /** Procesa muestras PCM de 16 bits; devuelve los bloques que se completaron. */
    fun push(samples: ShortArray, count: Int = samples.size): List<BlockLevel> {
        val done = ArrayList<BlockLevel>(1)
        for (i in 0 until count) {
            val s = samples[i].toInt()
            val x = s / 32768.0
            val y = filter.process(x)
            sumSq += y * y
            peak = maxOf(peak, abs(x))
            if (s >= 32767 || s <= -32768) clipped = true
            if (++n == blockSize) {
                done += BlockLevel(toDb(sumSq / n), toDb(peak * peak), clipped, n.toDouble() / sampleRate)
                n = 0; sumSq = 0.0; peak = 0.0; clipped = false
            }
        }
        return done
    }

    private fun toDb(meanSquare: Double) = 10 * log10(meanSquare + 1e-20)

    fun reset() {
        filter.reset()
        n = 0; sumSq = 0.0; peak = 0.0; clipped = false
    }
}

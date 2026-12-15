package com.arely.dosisruido.capture

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Tono de 1 kHz a un nivel dB(A) elegido, para probar alertas y pantalla sin ruido real (el emulador
 * no entrega audio útil). A 1 kHz la ponderación A vale 0 dB, así que el nivel que mide la app es
 * exactamente el pedido, suponiendo que 0 dBFS = [fullScaleSplDb] dB SPL (el supuesto provisional).
 *
 * SOLO para compilaciones de depuración: una fuente simulada en producción podría confundirse con una
 * medición. Las jornadas simuladas no se guardan ni se envían.
 */
class SimulatedTone(private val targetDba: Double, private val sampleRate: Int, fullScaleSplDb: Double) {
    private val amplitude = sqrt(2.0) * 10.0.pow((targetDba - fullScaleSplDb) / 20.0) // pico, relativo a 1,0
    private var n = 0L

    init {
        require(amplitude <= 1.0) { "Con ese nivel el tono excede la escala completa" }
    }

    fun next(out: ShortArray, count: Int) {
        for (i in 0 until count) {
            out[i] = (amplitude * 32767 * sin(2 * PI * 1000.0 * n / sampleRate)).toInt().toShort()
            n++
        }
    }
}

class SimulatedCapture(
    private val targetDba: Double,
    fullScaleSplDb: Double,
    private val onSamples: (ShortArray, Int) -> Unit,
) : Capture {
    override val sampleRate = 48_000
    override val sourceName = "SIMULADO"

    private val tone = SimulatedTone(targetDba, sampleRate, fullScaleSplDb)
    private var thread: Thread? = null
    @Volatile private var running = false

    override fun start(): Boolean {
        running = true
        thread = Thread({
            val buf = ShortArray(sampleRate / 10) // 100 ms, a ritmo real
            while (running) {
                tone.next(buf, buf.size)
                onSamples(buf, buf.size)
                try { Thread.sleep(100) } catch (_: InterruptedException) { break }
            }
        }, "sim-capture").also { it.start() }
        return true
    }

    override fun stop() {
        running = false
        thread?.interrupt()
        thread?.join(500)
        thread = null
    }
}

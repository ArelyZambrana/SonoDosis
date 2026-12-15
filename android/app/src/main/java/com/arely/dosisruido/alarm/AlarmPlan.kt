package com.arely.dosisruido.alarm

/**
 * Cómo suena y vibra cada alerta de dosis. El 50 % es corta (unos 5 s y se calla sola); el 100 % sigue hasta que
 * la persona toca «Entendido», con un máximo de 30 s para no dejar el teléfono sonando sin fin.
 * Los tiempos de vibración son «pausa, vibra, pausa, vibra…» y se repiten mientras dura la alerta.
 */
class AlarmPlan(val thresholdPct: Int, val maxMs: Long, val vibration: LongArray) {

    /** Fuerza de cada tramo: 0 en las pausas (posiciones pares) y máxima al vibrar (impares). */
    fun amplitudes(): IntArray = IntArray(vibration.size) { if (it % 2 == 1) 255 else 0 }

    companion object {
        const val HALF_MS = 5_000L
        const val LIMIT_MAX_MS = 30_000L

        val HALF = AlarmPlan(50, HALF_MS, longArrayOf(0, 500, 300, 500, 300))
        val LIMIT = AlarmPlan(100, LIMIT_MAX_MS, longArrayOf(0, 900, 250, 900, 250, 450, 250, 450, 600))

        fun forThreshold(pct: Double): AlarmPlan = if (pct >= 100.0) LIMIT else HALF
    }
}

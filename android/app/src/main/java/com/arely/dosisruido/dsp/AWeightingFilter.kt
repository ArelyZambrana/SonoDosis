package com.arely.dosisruido.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sin

/**
 * Filtro de ponderación A (IEC 61672-1) como cascada de tres biquads obtenidos de la función
 * analógica por transformada bilineal, con ganancia normalizada a 0 dB en 1 kHz.
 *
 * Polos de la ponderación A: 20,599 Hz (doble), 107,65 Hz, 737,86 Hz y 12 194 Hz (doble);
 * cuatro ceros en 0.
 *
 * Limitación conocida: la bilineal deforma la curva cerca de Nyquist. Error medido contra la curva
 * analógica a 48 kHz (ver `AWeightingFilterTest`): ≤ 0,01 dB hasta 3 kHz, 0,09 dB en 5 kHz,
 * 0,22 dB en 6,3 kHz, 0,55 dB en 8 kHz y 1,2 dB en 10 kHz; a tasas más bajas es peor. Se probó
 * pre-distorsionar los polos y sobrecorrige (+0,65 dB en 8 kHz), por eso no se usa.
 */
class AWeightingFilter(val sampleRateHz: Double = 48_000.0) {

    private class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        private var z1 = 0.0
        private var z2 = 0.0

        /** Forma directa II transpuesta. */
        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }

        fun reset() {
            z1 = 0.0
            z2 = 0.0
        }

        /** |H(e^{jω})| */
        fun magnitude(omega: Double): Double {
            val c1 = cos(omega)
            val s1 = sin(omega)
            val c2 = cos(2 * omega)
            val s2 = sin(2 * omega)
            val numRe = b0 + b1 * c1 + b2 * c2
            val numIm = -(b1 * s1 + b2 * s2)
            val denRe = 1.0 + a1 * c1 + a2 * c2
            val denIm = -(a1 * s1 + a2 * s2)
            return hypot(numRe, numIm) / hypot(denRe, denIm)
        }
    }

    private val sections: List<Biquad>
    private val gain: Double

    init {
        val w1 = 2 * PI * 20.598997
        val w2 = 2 * PI * 107.65265
        val w3 = 2 * PI * 737.86223
        val w4 = 2 * PI * 12194.217
        // (b2 s² + b1 s + b0) / (a2 s² + a1 s + a0)
        val analog = listOf(
            doubleArrayOf(1.0, 0.0, 0.0, 1.0, 2 * w1, w1 * w1), // s² / (s + w1)²
            doubleArrayOf(1.0, 0.0, 0.0, 1.0, w2 + w3, w2 * w3), // s² / ((s + w2)(s + w3))
            doubleArrayOf(0.0, 0.0, 1.0, 1.0, 2 * w4, w4 * w4), // 1 / (s + w4)²
        )
        sections = analog.map { bilinear(it, sampleRateHz) }
        val unit = magnitudeUnnormalized(1000.0)
        gain = 1.0 / unit
    }

    private fun bilinear(c: DoubleArray, fs: Double): Biquad {
        val b2 = c[0]; val b1 = c[1]; val b0 = c[2]
        val a2 = c[3]; val a1 = c[4]; val a0 = c[5]
        val k = 2 * fs
        val k2 = k * k
        val nb0 = b2 * k2 + b1 * k + b0
        val nb1 = -2 * b2 * k2 + 2 * b0
        val nb2 = b2 * k2 - b1 * k + b0
        val da0 = a2 * k2 + a1 * k + a0
        val da1 = -2 * a2 * k2 + 2 * a0
        val da2 = a2 * k2 - a1 * k + a0
        return Biquad(nb0 / da0, nb1 / da0, nb2 / da0, da1 / da0, da2 / da0)
    }

    private fun magnitudeUnnormalized(freqHz: Double): Double {
        val omega = 2 * PI * freqHz / sampleRateHz
        return sections.fold(1.0) { acc, s -> acc * s.magnitude(omega) }
    }

    /** Respuesta en dB del filtro digital (0 dB en 1 kHz). Sirve para verificarlo en las pruebas. */
    fun responseDb(freqHz: Double): Double = 20 * log10(magnitudeUnnormalized(freqHz) * gain)

    fun process(x: Double): Double {
        var y = x * gain
        for (s in sections) y = s.process(y)
        return y
    }

    fun reset() = sections.forEach { it.reset() }
}

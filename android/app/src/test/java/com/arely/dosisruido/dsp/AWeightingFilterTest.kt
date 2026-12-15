package com.arely.dosisruido.dsp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin

class AWeightingFilterTest {

    // Valores nominales de la ponderación A (IEC 61672-1, tabla de frecuencias de tercio de octava).
    private val nominal = mapOf(
        31.5 to -39.4, 63.0 to -26.2, 125.0 to -16.1, 250.0 to -8.6, 500.0 to -3.2,
        1000.0 to 0.0, 2000.0 to 1.2, 4000.0 to 1.0, 8000.0 to -1.1,
    )

    @Test
    fun responseAt48kHzFollowsNominalCurve() {
        val f = AWeightingFilter(48_000.0)
        for ((hz, want) in nominal) {
            val got = f.responseDb(hz)
            // ±0,5 dB; en 8 kHz la bilineal se aleja hasta ~0,6 dB (limitación documentada en la clase).
            assertEquals("Respuesta en $hz Hz", want, got, if (hz >= 8000.0) 0.7 else 0.5)
        }
    }

    /** Ponderación A analógica según su fórmula (IEC 61672-1, anexo E). */
    private fun analyticA(f: Double): Double {
        val f2 = f * f
        val ra = 12194.0 * 12194.0 * f2 * f2 /
            ((f2 + 20.6 * 20.6) * Math.sqrt((f2 + 107.7 * 107.7) * (f2 + 737.9 * 737.9)) * (f2 + 12194.0 * 12194.0))
        return 20 * log10(ra) + 2.0
    }

    @Test
    fun matchesAnalyticCurveAcrossTheBand() {
        val f = AWeightingFilter(48_000.0)
        var worst = 0.0
        for (hz in listOf(20.0, 31.5, 50.0, 100.0, 200.0, 400.0, 800.0, 1000.0, 1600.0, 3150.0, 5000.0, 6300.0, 8000.0, 10000.0)) {
            val err = kotlin.math.abs(f.responseDb(hz) - analyticA(hz))
            worst = maxOf(worst, err)
            println("  error en %.1f Hz: %.3f dB".format(hz, err))
            val limit = when { hz <= 5000.0 -> 0.15; hz <= 6300.0 -> 0.3; hz <= 8000.0 -> 0.7; else -> 1.5 }
            assertTrue("Error en $hz Hz: $err dB (límite $limit)", err <= limit)
        }
        println("Peor error contra la curva analítica (20 Hz–10 kHz, fs 48 kHz): $worst dB")
    }

    @Test
    fun alsoUsableAt44100Hz() {
        val f = AWeightingFilter(44_100.0)
        // A 44,1 kHz el error crece cerca de Nyquist: se exige hasta 4 kHz; se recomienda capturar a 48 kHz.
        for ((hz, want) in nominal.filterKeys { it <= 4000.0 }) assertEquals("Respuesta en $hz Hz a 44,1 kHz", want, f.responseDb(hz), 0.5)
    }

    private fun tone(hz: Double, amplitude: Double, seconds: Int, fs: Int = 48_000): ShortArray =
        ShortArray(seconds * fs) { i -> (amplitude * 32767 * sin(2 * PI * hz * i / fs)).toInt().toShort() }

    private fun lastBlockDbfs(hz: Double, amp: Double): Double {
        val meter = LevelMeter(48_000)
        val blocks = meter.push(tone(hz, amp, 3))
        assertEquals(3, blocks.size)
        return blocks.last().laeqDbfs // el primero absorbe el transitorio del filtro
    }

    @Test
    fun oneKhzToneMatchesTheory() {
        // Seno de amplitud 0,1: 20·log10(0,1/√2) = −23,01 dBFS.
        assertEquals(20 * log10(0.1 / Math.sqrt(2.0)), lastBlockDbfs(1000.0, 0.1), 0.05)
    }

    @Test
    fun hundredHzToneIsAttenuatedByAWeighting() {
        val ref = lastBlockDbfs(1000.0, 0.1)
        val low = lastBlockDbfs(100.0, 0.1)
        assertEquals("100 Hz debe quedar unos 19,1 dB por debajo", -19.1, low - ref, 0.5)
    }

    @Test
    fun doublingAmplitudeAddsSixDb() {
        assertEquals(6.02, lastBlockDbfs(1000.0, 0.2) - lastBlockDbfs(1000.0, 0.1), 0.05)
    }

    @Test
    fun silenceIsVeryLowAndClippingIsDetected() {
        val meter = LevelMeter(48_000)
        val silent = meter.push(ShortArray(48_000)).single()
        assertTrue(silent.laeqDbfs < -150)
        assertTrue(!silent.clipped)

        val loud = LevelMeter(48_000).push(ShortArray(48_000) { if (it % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE }).single()
        assertTrue(loud.clipped)
    }

    @Test
    fun blocksCanBeSplitAcrossPushes() {
        val whole = LevelMeter(48_000).push(tone(1000.0, 0.1, 2)).last().laeqDbfs
        val meter = LevelMeter(48_000)
        val data = tone(1000.0, 0.1, 2)
        val out = mutableListOf<BlockLevel>()
        var i = 0
        while (i < data.size) {
            val n = minOf(1_000, data.size - i)
            out += meter.push(data.copyOfRange(i, i + n))
            i += n
        }
        assertEquals(2, out.size)
        assertEquals(whole, out.last().laeqDbfs, 1e-9)
    }
}

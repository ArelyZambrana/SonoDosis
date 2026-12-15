package com.arely.dosisruido.capture

import com.arely.dosisruido.dsp.LevelMeter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SimulatedToneTest {

    private fun measuredDba(target: Double): Double {
        val tone = SimulatedTone(target, 48_000, fullScaleSplDb = 120.0)
        val meter = LevelMeter(48_000)
        val buf = ShortArray(4_800)
        var last = 0.0
        repeat(30) { // 3 s: el primer bloque absorbe el transitorio del filtro
            tone.next(buf, buf.size)
            meter.push(buf, buf.size).forEach { last = it.laeqDbfs + 120.0 }
        }
        return last
    }

    @Test
    fun toneIsMeasuredAtTheRequestedLevel() {
        for (target in listOf(70.0, 90.0, 112.0)) assertEquals("Nivel $target dB(A)", target, measuredDba(target), 0.1)
    }

    @Test
    fun levelAboveFullScaleIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { SimulatedTone(130.0, 48_000, 120.0) }
    }
}

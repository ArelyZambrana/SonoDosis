package com.arely.dosisruido.alarm

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmPlanTest {

    @Test
    fun alCincuentaPorCientoEsCortaYAlCienSigueHastaEntendidoConMaximoDe30s() {
        assertSame(AlarmPlan.HALF, AlarmPlan.forThreshold(50.0))
        assertSame(AlarmPlan.LIMIT, AlarmPlan.forThreshold(100.0))
        assertEquals(5_000L, AlarmPlan.HALF.maxMs)
        assertEquals(30_000L, AlarmPlan.LIMIT.maxMs)
    }

    @Test
    fun laVibracionEsFuerteYRepetidaNoUnSoloPulso() {
        for (plan in listOf(AlarmPlan.HALF, AlarmPlan.LIMIT)) {
            val vibra = plan.vibration.filterIndexed { i, _ -> i % 2 == 1 }
            assertTrue("al menos 2 pulsos", vibra.size >= 2)
            assertTrue("cada pulso de al menos 400 ms", vibra.all { it >= 400 })
        }
        // El del 100 % es más largo que el del 50 %.
        assertTrue(AlarmPlan.LIMIT.vibration.sum() > AlarmPlan.HALF.vibration.sum())
    }

    @Test
    fun laFuerzaEsMaximaAlVibrarYCeroEnLasPausas() {
        val plan = AlarmPlan(0, 0, longArrayOf(0, 500, 300, 500, 300))
        assertArrayEquals(intArrayOf(0, 255, 0, 255, 0), plan.amplitudes())
    }
}

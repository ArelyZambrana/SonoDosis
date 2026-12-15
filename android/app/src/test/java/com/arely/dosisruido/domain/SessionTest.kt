package com.arely.dosisruido.domain

import com.arely.dosisruido.data.toEntity
import com.arely.dosisruido.dsp.BlockLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionTest {

    private fun block(laeqDbfs: Double) = BlockLevel(laeqDbfs, peakDbfs = -20.0, clipped = false, durationS = 1.0)

    @Test
    fun incrementalMatchesBatch() {
        val segs = List(5000) { i -> Segment(1.0, 80.0 + (i % 13), if (i % 7 == 0) setOf(SegmentFlag.IN_POCKET) else emptySet()) }
        val acc = DoseAccumulator()
        segs.forEach(acc::add)
        val a = acc.snapshot()
        val b = evaluate(segs)
        assertEquals(b.dosePct, a.dosePct, 1e-9)
        assertEquals(b.dosePctLow, a.dosePctLow, 1e-9)
        assertEquals(b.dosePctHigh, a.dosePctHigh, 1e-9)
        assertEquals(b.nPocketSegments, a.nPocketSegments)
    }

    @Test
    fun alertsFireOncePerThresholdInOrder() {
        // −34 dBFS + 120 = 86 dB(A): tiempo permitido 8 / 2^(1/3) h ≈ 22 859 s.
        val session = MeasurementSession()
        val fired = mutableListOf<Pair<Int, Double>>()
        for (t in 1..30_000) {
            val u = session.onBlock(block(-34.0))
            u.newAlerts.forEach { fired += t to it }
        }
        assertEquals(listOf(50.0, 100.0), fired.map { it.second })
        assertTrue("50 % cerca de 11 429 s, fue ${fired[0].first}", fired[0].first in 11_429..11_431)
        assertTrue("100 % cerca de 22 859 s, fue ${fired[1].first}", fired[1].first in 22_858..22_861)
    }

    @Test
    fun highestReachedThresholdDependsOnStateNotOnEvents() {
        assertEquals(null, AlertTracker.highestReached(0.0))
        assertEquals(null, AlertTracker.highestReached(49.99))
        assertEquals(50.0, AlertTracker.highestReached(50.0)!!, 0.0)
        assertEquals(50.0, AlertTracker.highestReached(99.9)!!, 0.0)
        assertEquals(100.0, AlertTracker.highestReached(100.0)!!, 0.0)
        assertEquals(100.0, AlertTracker.highestReached(250.0)!!, 0.0)
    }

    @Test
    fun jumpingStraightPastBothThresholdsFiresBothButTheTopOneIsTheMessage() {
        val t = AlertTracker()
        assertEquals(listOf(50.0, 100.0), t.update(130.0)) // un bloque muy ruidoso cruza los dos
        assertEquals(emptyList<Double>(), t.update(131.0))
    }

    @Test
    fun micOffsetShiftsLevelAndDose() {
        val plain = MeasurementSession()
        val shifted = MeasurementSession(mic = MicProfile(offsetDb = 3.0), calibrated = true)
        val u1 = plain.onBlock(block(-35.0))
        val u2 = shifted.onBlock(block(-35.0))
        assertEquals(85.0, u1.levelDba, 1e-9)
        assertEquals(88.0, u2.levelDba, 1e-9)
        assertTrue(u2.result.dosePct > 1.9 * u1.result.dosePct) // +3 dB duplica la dosis
        assertTrue(u2.calibrated && !u1.calibrated)
    }

    @Test
    fun remainingHoursMatchesTable() {
        // 50 % de dosis y 88 dB(A) (4 h permitidas) => quedan 2 h.
        assertEquals(2.0, remainingHours(50.0, 88.0), 1e-9)
        assertEquals(0.0, remainingHours(130.0, 88.0), 1e-9)
    }

    @Test
    fun pocketBlockWidensRangeUpward() {
        val s = MeasurementSession(mic = MicProfile(uncertaintyDb = 0.0))
        val u = s.onBlock(block(-35.0), inPocket = true)
        assertTrue(u.result.dosePctHigh > u.result.dosePct * 5)
        assertEquals(u.result.dosePct, u.result.dosePctLow, 1e-12)
        assertEquals(1, u.result.nPocketSegments)
        assertTrue(u.inPocket)
    }

    @Test
    fun summaryLaeqIsEnergyAverageNotArithmeticMean() {
        val s = MeasurementSession()
        s.onBlock(block(-30.0)) // 90 dB(A)
        s.onBlock(block(-50.0)) // 70 dB(A)
        val sum = s.summary()
        // 10·log10((10^9 + 10^7) / 2) = 86,99 dB; el promedio simple daría 80.
        assertEquals(10 * Math.log10((1e9 + 1e7) / 2), sum.laeqDb!!, 1e-9)
        assertEquals(90.0, sum.maxDb!!, 1e-9)
        assertEquals(2.0, sum.seconds, 1e-9)
    }

    @Test
    fun emptySessionHasNoLevels() {
        val sum = MeasurementSession().summary()
        assertEquals(null, sum.laeqDb)
        assertEquals(null, sum.maxDb)
    }

    @Test
    fun historyRowCopiesDoseRangeAndFlags() {
        val s = MeasurementSession() // sin calibrar
        repeat(40) { s.onBlock(block(-35.0), inPocket = it < 10) }
        val row = s.toEntity("uuid-1", inicioMs = 1_000, finMs = 41_000, cerrada = true, fuente = "MIC")
        val r = s.snapshot()
        assertEquals("uuid-1", row.clientUuid)
        assertEquals(r.dosePct, row.dosis, 1e-12)
        assertEquals(r.dosePctLow, row.dosisLow, 1e-12)
        assertEquals(r.dosePctHigh, row.dosisHigh, 1e-12)
        assertTrue(row.dosisLow <= row.dosis && row.dosis <= row.dosisHigh) // lo exige el servidor
        assertEquals(10, row.nBolsillo)
        assertTrue(row.sinCalibrar)
        assertEquals("determined", row.estado)
        assertEquals(40L, row.duracionS)
        assertTrue(!row.sincronizada)
    }
}

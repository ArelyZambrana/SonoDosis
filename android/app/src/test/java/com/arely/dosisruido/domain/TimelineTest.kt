package com.arely.dosisruido.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineTest {

    @Test
    fun minuteLaeqIsEnergyAverageNotArithmeticMean() {
        val r = TimelineRecorder()
        repeat(30) { r.add(80.0, false, 1.0) }
        repeat(30) { r.add(90.0, false, 2.0) }
        val p = r.pointsSince().single()
        assertEquals(10 * Math.log10((1e8 + 1e9) / 2), p.laeqDb, 1e-9) // 87,4 y no 85
        assertEquals(90.0, p.maxDb, 0.0)
        assertEquals(60, p.seconds)
        assertEquals(2.0, p.dosePct, 0.0) // la del último segundo del minuto
    }

    @Test
    fun secondsFallIntoTheRightMinuteAndTheLastOneIsPartial() {
        val r = TimelineRecorder()
        repeat(150) { r.add(70.0 + it / 60, it % 2 == 0, it.toDouble()) } // minutos a 70, 71 y 72
        val pts = r.pointsSince()
        assertEquals(listOf(60, 60, 30), pts.map { it.seconds })
        assertEquals(listOf(0, 1, 2), pts.map { it.minute })
        assertEquals(listOf(70.0, 71.0, 72.0), pts.map { it.laeqDb.let { v -> Math.round(v * 1000) / 1000.0 } })
        assertEquals(30, pts[0].pocketSeconds)
        assertEquals(149.0, pts[2].dosePct, 0.0)
    }

    @Test
    fun pointsSinceReturnsTheOpenMinuteAgainSoItCanBeRewritten() {
        val r = TimelineRecorder()
        repeat(90) { r.add(80.0, false, 0.0) }
        assertEquals(2, r.pointsSince(0).size)
        assertEquals(listOf(1), r.pointsSince(1).map { it.minute })
        assertEquals(30, r.pointsSince(1).single().seconds)
        repeat(30) { r.add(80.0, false, 0.0) } // el minuto 1 se completa
        assertEquals(60, r.pointsSince(1).single().seconds)
        assertTrue(r.pointsSince(5).isEmpty())
        assertEquals(2, r.pointsSince(-3).size) // mínimo 0
    }

    @Test
    fun mostlyInPocketNeedsMoreThanHalf() {
        assertFalse(TimelinePoint(0, 80.0, 80.0, 60, 30, 0.0).mostlyInPocket)
        assertTrue(TimelinePoint(0, 80.0, 80.0, 60, 31, 0.0).mostlyInPocket)
    }

    @Test
    fun summaryFindsTheLoudestMinuteAndTimeAtOrAbove85() {
        val pts = listOf(
            TimelinePoint(0, 80.0, 90.0, 60, 0, 1.0),
            TimelinePoint(1, 85.0, 88.0, 60, 0, 2.0),
            TimelinePoint(2, 92.0, 99.0, 30, 0, 3.0),
        )
        val s = summarize(pts)
        assertEquals(2, s.loudest!!.minute)
        assertEquals(90, s.secondsAtOrAboveCriterion) // 60 + 30; 85,0 cuenta (el criterio es "85 o más")
        assertNull(summarize(emptyList()).loudest)
        assertEquals(0, summarize(emptyList()).secondsAtOrAboveCriterion)
    }

    @Test
    fun timeAxisKeepsAboutFiveLabelsFromMinutesToAFullShift() {
        assertEquals(1, timeAxisStepMinutes(3))
        assertEquals(5, timeAxisStepMinutes(20))
        assertEquals(10, timeAxisStepMinutes(45))
        assertEquals(60, timeAxisStepMinutes(300))
        assertEquals(120, timeAxisStepMinutes(480)) // 8 h: marcas cada 2 h
        assertEquals(240, timeAxisStepMinutes(10_000)) // tope
    }
}

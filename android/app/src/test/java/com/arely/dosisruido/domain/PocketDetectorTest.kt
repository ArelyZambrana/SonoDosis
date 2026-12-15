package com.arely.dosisruido.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PocketDetectorTest {

    private fun detector(hasProximity: Boolean = true, hasLight: Boolean = true) =
        PocketDetector(hasProximity, hasLight, enterAfterMs = 3_000, exitAfterMs = 2_000)

    @Test
    fun nearAndDarkForLongEnoughIsPocket() {
        val d = detector()
        d.onProximity(0f, 5f, 0)
        d.onLight(0f, 0)
        assertFalse("aún no pasaron 3 s", d.inPocket(2_000))
        assertTrue(d.inPocket(3_000))
    }

    @Test
    fun nearButBrightIsNotPocket() { // mano sobre el sensor o teléfono contra la oreja con luz
        val d = detector()
        d.onProximity(0f, 5f, 0)
        d.onLight(300f, 0)
        assertFalse(d.inPocket(10_000))
    }

    @Test
    fun darkButFarIsNotPocket() { // boca abajo en un escritorio o de noche
        val d = detector()
        d.onProximity(5f, 5f, 0)
        d.onLight(0f, 0)
        assertFalse(d.inPocket(10_000))
    }

    @Test
    fun leavingNeedsConfirmationToo() {
        val d = detector()
        d.onProximity(0f, 5f, 0)
        d.onLight(0f, 0)
        assertTrue(d.inPocket(5_000))
        d.onProximity(5f, 5f, 6_000) // lo sacan del bolsillo
        assertTrue("1 s después sigue como bolsillo", d.inPocket(7_000))
        assertFalse(d.inPocket(8_000))
    }

    @Test
    fun briefGlitchDoesNotFlipState() {
        val d = detector()
        d.onProximity(0f, 5f, 0)
        d.onLight(0f, 0)
        assertTrue(d.inPocket(5_000))
        d.onProximity(5f, 5f, 6_000)
        d.onProximity(0f, 5f, 6_500) // vuelve a "cerca" antes de 2 s
        assertTrue(d.inPocket(9_000))
    }

    @Test
    fun lightHysteresisKeepsDarkBetweenThresholds() {
        val d = detector()
        d.onProximity(0f, 5f, 0)
        d.onLight(0f, 0)
        d.onLight(12f, 1_000) // entre 5 y 20 lux: sigue oscuro
        assertTrue(d.inPocket(4_000))
        d.onLight(50f, 5_000) // claro de verdad
        assertFalse(d.inPocket(8_000))
    }

    @Test
    fun withoutProximitySensorNeverClaimsPocket() {
        val d = detector(hasProximity = false)
        d.onLight(0f, 0)
        assertFalse(d.canDetect)
        assertFalse(d.inPocket(60_000))
    }

    @Test
    fun withoutLightSensorProximityAloneIsUsed() {
        val d = detector(hasLight = false)
        d.onProximity(0f, 5f, 0)
        assertTrue(d.inPocket(3_000))
    }

    @Test
    fun farProximityReadingOfNonBinarySensorIsNotNear() {
        val d = detector()
        d.onProximity(8f, 10f, 0) // sensor con rango 10 cm que lee 8 cm: lejos
        d.onLight(0f, 0)
        assertFalse(d.inPocket(10_000))
    }
}

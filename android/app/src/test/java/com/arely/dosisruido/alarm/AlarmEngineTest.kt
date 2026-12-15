package com.arely.dosisruido.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Alarma: cuánto dura, que el volumen se suba y se devuelva, y que la medición se pause. */
class AlarmEngineTest {

    private class FakeOut : AlarmOutput {
        val log = mutableListOf<String>()
        var volume = 3 // volumen de alarma del teléfono
        private var saved: Int? = null

        override fun raiseVolume() { saved = saved ?: volume; volume = 7; log += "subir" }
        override fun restoreVolume() { saved?.let { volume = it }; saved = null; log += "devolver" }
        override fun wakeScreen() { log += "pantalla" }
        override fun startSound(maxMs: Long) { log += "sonido" }
        override fun stopSound() { log += "calla" }
        override fun startVibration(pattern: LongArray) { log += "vibra" }
        override fun stopVibration() { log += "novibra" }
    }

    private class FakeClock : Scheduler {
        var now = 0L
        private val tasks = mutableListOf<Triple<Long, Any, () -> Unit>>()
        override fun postDelayed(ms: Long, task: () -> Unit): Any = Any().also { tasks += Triple(now + ms, it, task) }
        override fun cancel(token: Any) { tasks.removeAll { it.second === token } }
        fun advance(ms: Long) {
            val target = now + ms
            while (true) {
                val next = tasks.filter { it.first <= target }.minByOrNull { it.first } ?: break
                tasks.remove(next); now = next.first; next.third()
            }
            now = target
        }
    }

    private val out = FakeOut()
    private val clock = FakeClock()
    private val gate = AlarmGate()
    private val engine = AlarmEngine(out, gate, clock) { clock.now }

    @Test
    fun alCincuentaSuenaUnos5sYSeCallaSola() {
        engine.trigger(AlarmPlan.HALF)
        assertTrue(engine.state.active)
        assertEquals(7, out.volume)
        clock.advance(4_999)
        assertTrue(engine.state.active)
        clock.advance(1)
        assertFalse(engine.state.active)
        assertEquals(3, out.volume) // el volumen vuelve a como estaba
    }

    @Test
    fun alCienSigueHastaEntendido() {
        engine.trigger(AlarmPlan.LIMIT)
        clock.advance(20_000)
        assertTrue(engine.state.active)
        engine.dismiss()
        assertFalse(engine.state.active)
        assertEquals(3, out.volume)
        assertTrue(out.log.containsAll(listOf("subir", "pantalla", "sonido", "vibra", "calla", "novibra", "devolver")))
    }

    @Test
    fun alCienSeCallaSolaALos30s() {
        engine.trigger(AlarmPlan.LIMIT)
        clock.advance(29_999)
        assertTrue(engine.state.active)
        clock.advance(1)
        assertFalse(engine.state.active)
        assertEquals(3, out.volume)
    }

    @Test
    fun elCienLlegandoMientrasSuenaElCincuentaSubeElVolumenUnaSolaVezYLoDevuelveAlFinal() {
        engine.trigger(AlarmPlan.HALF)
        clock.advance(2_000)
        engine.trigger(AlarmPlan.LIMIT)
        assertEquals(1, out.log.count { it == "subir" })
        assertEquals(0, out.log.count { it == "devolver" })
        clock.advance(10_000)
        assertTrue(engine.state.active) // el temporizador del 50 % no la apagó
        engine.dismiss()
        assertEquals(3, out.volume)
        assertEquals(1, out.log.count { it == "devolver" })
    }

    @Test
    fun entendidoSinAlarmaNoHaceNada() {
        engine.dismiss()
        assertTrue(out.log.isEmpty())
    }

    @Test
    fun laMedicionSePausaMientrasSuenaYUnInstanteDespues() {
        clock.now = 100_000
        engine.trigger(AlarmPlan.HALF)
        clock.advance(2_000)
        assertTrue(gate.taints(clock.now)) // suena: no se mide
        clock.advance(3_000) // se calla sola a los 5 s
        assertFalse(engine.state.active)
        assertTrue(gate.taints(clock.now + 500)) // eco
        assertFalse(gate.taints(clock.now + 3_000)) // vuelve a medirse
    }

    @Test
    fun siLaAppMurioConLaAlarmaSonandoElVolumenSeDevuelveAlReabrir() {
        out.raiseVolume() // la alarma subió el volumen y la app murió sin devolverlo
        engine.restorePendingVolume()
        assertEquals(3, out.volume)
    }

    @Test
    fun noDevuelveElVolumenSiLaAlarmaEstaSonando() {
        engine.trigger(AlarmPlan.LIMIT)
        engine.restorePendingVolume()
        assertEquals(7, out.volume)
    }
}

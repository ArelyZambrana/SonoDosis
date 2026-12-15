package com.arely.dosisruido.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** La medición no debe contar el sonido de la propia alarma. */
class AlarmGateTest {

    @Test
    fun sinAlarmaNingunBloqueSeDescarta() {
        val gate = AlarmGate()
        assertFalse(gate.taints(10_000))
    }

    @Test
    fun mientrasSuenaSeDescartaTodo() {
        val gate = AlarmGate()
        gate.started(10_000)
        assertTrue(gate.taints(10_500)) // el bloque donde empezó la alarma
        assertTrue(gate.taints(11_500))
        assertTrue(gate.taints(40_000)) // y sigue mientras no se silencie
    }

    @Test
    fun elBloqueQueDisparoLaAlarmaYaEstabaMedido() {
        val gate = AlarmGate()
        gate.started(10_000)
        assertFalse(gate.taints(10_000)) // terminó justo cuando se disparó: no alcanzó a oírla
        assertFalse(gate.taints(9_000))
    }

    @Test
    fun despuesDeCallarSeDescartaElEcoYLuegoSeVuelveAMedir() {
        val gate = AlarmGate(guardMs = 1_500, captureLagMs = 300)
        gate.started(10_000)
        gate.stopped(15_000)
        assertTrue(gate.taints(15_000))
        assertTrue(gate.taints(16_000)) // su tramo (14,7 s a 16 s) incluye la alarma
        assertTrue(gate.taints(16_700)) // el bloque cubre 15,4 s a 16,7 s: aún dentro del margen de eco (hasta 16,5 s)
        assertFalse(gate.taints(18_000)) // 16,7 s a 18 s: ya limpio
    }

    @Test
    fun unaAlarmaQueSigueConservaSuInicio() {
        val gate = AlarmGate()
        gate.started(10_000) // 50 %
        gate.started(15_500) // el 100 % llega mientras suena
        assertTrue(gate.taints(15_000)) // sigue contando desde el primer inicio
        gate.stopped(20_000)
        assertTrue(gate.taints(20_500))
    }

    @Test
    fun segundaAlarmaEmpiezaDeNuevo() {
        val gate = AlarmGate()
        gate.started(10_000)
        gate.stopped(15_000)
        gate.started(60_000)
        assertFalse(gate.taints(30_000)) // el bloque ya medido de entre ambas no se ve afectado por la alarma nueva
        assertTrue(gate.taints(60_500))
    }

    @Test
    fun cuentaSegundosDescartadosEnUnaAlarmaCompleta() {
        val gate = AlarmGate()
        gate.started(10_000)
        gate.stopped(15_000) // 5 s de alarma
        val descartados = (11..30).count { gate.taints(it * 1_000L) }
        assertEquals(7, descartados) // 11..15 (alarma) + 16 y 17 (eco)
    }
}

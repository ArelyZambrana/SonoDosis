package com.arely.dosisruido.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertaTest {

    @Test
    fun sinUmbralesNoHayFilas() {
        assertTrue(alertasNuevas("j1", 1000L, emptyList()).isEmpty())
    }

    @Test
    fun cadaUmbralEsUnaFilaConJornadaYHora() {
        val filas = alertasNuevas("j1", 5000L, listOf(50.0))
        assertEquals(listOf(AlertaEntity(clientUuid = "j1", horaMs = 5000L, umbral = 50)), filas)
    }

    @Test
    fun unBloqueQueCruzaAmbosGuardaLosDos() {
        val filas = alertasNuevas("j1", 5000L, listOf(100.0, 50.0))
        assertEquals(listOf(50, 100), filas.map { it.umbral })
        assertTrue(filas.all { it.clientUuid == "j1" && it.horaMs == 5000L && it.id == 0L })
    }
}

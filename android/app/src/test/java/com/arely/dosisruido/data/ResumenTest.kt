package com.arely.dosisruido.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Resúmenes por día, semana y mes del historial local (RF06 / CU04). Solo aritmética sobre datos inventados. */
class ResumenTest {

    private val zona = ZoneId.of("UTC")

    private fun jornada(
        dia: String,
        hora: Int = 8,
        dosis: Double = 40.0,
        horas: Int = 8,
        estado: String = "determined",
        cerrada: Boolean = true,
    ): JornadaEntity {
        val inicio = LocalDateTime.parse("${dia}T%02d:00:00".format(hora)).atZone(zona).toInstant().toEpochMilli()
        return JornadaEntity(
            clientUuid = "$dia-$hora-$dosis-$estado",
            inicioMs = inicio,
            finMs = inicio + horas * 3_600_000L,
            cerrada = cerrada,
            laeqDb = 80.0, maxDb = 90.0,
            dosisLow = dosis / 2, dosis = dosis, dosisHigh = dosis * 2,
            twaDb = null, estado = estado, cobertura = 1.0, nBolsillo = 0, sinCalibrar = true, fuente = "MIC",
        )
    }

    @Test
    fun `sin jornadas no hay resumen`() {
        assertTrue(resumirPorPeriodo(emptyList(), Periodo.DIA, zona).isEmpty())
    }

    @Test
    fun `dos jornadas del mismo dia suman su dosis`() {
        val r = resumirPorPeriodo(listOf(jornada("2026-11-10", 6, 30.0), jornada("2026-11-10", 14, 45.0)), Periodo.DIA, zona)
        assertEquals(1, r.size)
        assertEquals(75.0, r[0].dosisMedia, 1e-9)
        assertEquals(2, r[0].jornadas)
        assertEquals(1, r[0].diasConDatos)
        assertEquals(37.5, r[0].dosisMediaBaja, 1e-9)
        assertEquals(150.0, r[0].dosisMediaAlta, 1e-9)
    }

    @Test
    fun `la semana empieza en lunes y resume dias no jornadas`() {
        // lunes 2 y martes 3 de noviembre de 2026 (misma semana); domingo 8 también; lunes 9 es otra semana
        val js = listOf(
            jornada("2026-11-02", dosis = 40.0), jornada("2026-11-03", dosis = 120.0), jornada("2026-11-08", dosis = 20.0),
            jornada("2026-11-09", dosis = 60.0),
        )
        val r = resumirPorPeriodo(js, Periodo.SEMANA, zona)
        assertEquals(listOf(LocalDate.of(2026, 11, 9), LocalDate.of(2026, 11, 2)), r.map { it.inicio })
        val semana = r[1]
        assertEquals(3, semana.diasConDatos)
        assertEquals(60.0, semana.dosisMedia, 1e-9) // (40 + 120 + 20) / 3
        assertEquals(120.0, semana.dosisMaxima, 1e-9)
        assertEquals(1, semana.diasSobreLimite)
        assertEquals(1, semana.diasSobreMitad) // solo el de 120 %: 40 % y 20 % no llegan a la mitad
    }

    @Test
    fun `el mes agrupa del dia 1 al ultimo`() {
        val js = listOf(jornada("2026-10-31", dosis = 10.0), jornada("2026-11-01", dosis = 50.0), jornada("2026-11-30", dosis = 100.0))
        val r = resumirPorPeriodo(js, Periodo.MES, zona)
        assertEquals(listOf(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 10, 1)), r.map { it.inicio })
        assertEquals(75.0, r[0].dosisMedia, 1e-9)
        assertEquals(1, r[0].diasSobreLimite) // 100 % exacto cuenta como llegar al límite
        assertEquals(2, r[0].diasSobreMitad)
    }

    @Test
    fun `los datos insuficientes y las jornadas abiertas no suman`() {
        val js = listOf(
            jornada("2026-11-10", dosis = 40.0),
            jornada("2026-11-10", 14, dosis = 500.0, estado = "insufficient_data"),
            jornada("2026-11-10", 20, dosis = 900.0, cerrada = false),
        )
        val r = resumirPorPeriodo(js, Periodo.DIA, zona).single()
        assertEquals(40.0, r.dosisMedia, 1e-9)
        assertEquals(1, r.jornadas)
        assertEquals(1, r.jornadasInsuficientes) // se informa aparte; la abierta ni se cuenta
    }

    @Test
    fun `un periodo con solo datos insuficientes se muestra sin datos`() {
        val r = resumirPorPeriodo(listOf(jornada("2026-11-10", estado = "insufficient_data")), Periodo.DIA, zona).single()
        assertTrue(r.sinDatos)
        assertEquals(0.0, r.dosisMedia, 1e-9)
        assertEquals(1, r.jornadasInsuficientes)
    }

    @Test
    fun `la duracion suma solo las jornadas validas`() {
        val r = resumirPorPeriodo(listOf(jornada("2026-11-10", horas = 8), jornada("2026-11-10", 20, horas = 2, estado = "insufficient_data")), Periodo.DIA, zona).single()
        assertEquals(8 * 3600L, r.duracionS)
    }

    @Test
    fun `la zona horaria decide a que dia pertenece una jornada de madrugada`() {
        val enBolivia = ZoneId.of("America/La_Paz") // UTC-4
        val j = jornada("2026-11-10", hora = 2) // 02:00 UTC = 22:00 del 9 en La Paz
        assertEquals(LocalDate.of(2026, 11, 9), resumirPorPeriodo(listOf(j), Periodo.DIA, enBolivia).single().inicio)
        assertEquals(LocalDate.of(2026, 11, 10), resumirPorPeriodo(listOf(j), Periodo.DIA, zona).single().inicio)
    }
}

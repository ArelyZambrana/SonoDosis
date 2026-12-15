package com.arely.dosisruido.precision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.util.Locale

class PrecisionTest {
    private val zone = ZoneId.of("America/La_Paz")

    private fun rec(ref: Double, app: Double, raw: Double = app, note: String = "", offset: Double? = null) = PrecisionRecord(
        timeMs = 1_764_950_400_000, // segundos enteros: el CSV guarda la hora sin milisegundos
        phone = "samsung SM-A135F", referenceDba = ref, appRawDba = raw, appDba = app, windowS = 60,
        offsetDb = offset, clipped = false, source = "UNPROCESSED", note = note,
    )

    @Test fun ventanaPromediaEnergiaNoDecibeles() {
        val w = LaeqWindow()
        w.add(80.0, 80.0, 1.0, false)
        w.add(90.0, 90.0, 1.0, false)
        assertEquals(87.4, w.laeq()!!, 0.05) // 10·log10((10^8 + 10^9) / 2), no 85
        assertEquals(2.0, w.seconds, 0.0)
    }

    @Test fun ventanaVaciaYReinicio() {
        val w = LaeqWindow()
        assertNull(w.laeq())
        w.add(70.0, 72.5, 1.0, true)
        assertEquals(70.0, w.rawLaeq()!!, 1e-9) // sin perfil
        assertEquals(72.5, w.laeq()!!, 1e-9) // con la corrección del perfil
        assertTrue(w.clipped)
        w.reset()
        assertNull(w.laeq())
        assertEquals(false, w.clipped)
    }

    @Test fun diferenciaUsaLoQueMuestraLaApp() {
        val r = rec(ref = 84.0, app = 82.5, raw = 80.0, offset = 2.5)
        assertEquals(-1.5, r.differenceDb, 1e-9)
    }

    @Test fun csvIdaYVueltaConComasYComillasEnLaNota() {
        val original = listOf(
            rec(84.0, 81.6, note = "50 cm, ruido \"rosa\""),
            rec(95.2, 96.0, raw = 93.5, offset = 2.5),
        )
        val back = parseCsv(toCsv(original, zone), zone)
        assertEquals(original, back)
    }

    @Test fun csvSirveParaElCalculoDelPerfil() {
        // calibration_fit.py lee telefono, referencia_dba y app_dba (sin perfil).
        val csv = toCsv(listOf(rec(84.0, 82.5, raw = 80.0, offset = 2.5)), zone)
        val lines = csv.trimEnd().split("\r\n")
        assertTrue(lines[0].startsWith("telefono,referencia_dba,app_dba,"))
        assertTrue(lines[1].startsWith("samsung SM-A135F,84.0,80.0,82.5,-1.5,60,2.50,no,UNPROCESSED,"))
    }

    @Test fun csvConPuntoDecimalAunqueElTelefonoEsteEnEspanol() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("es-BO"))
            assertTrue(toCsv(listOf(rec(84.3, 81.7)), zone).contains(",84.3,81.7,"))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test fun filasDanadasSeSaltan() {
        val good = toCsv(listOf(rec(84.0, 81.6)), zone)
        val damaged = good + "basura,sin,columnas\r\n"
        assertEquals(1, parseCsv(damaged, zone).size)
        assertEquals(emptyList<PrecisionRecord>(), parseCsv("otra,cabecera\r\n1,2\r\n", zone))
    }

    @Test fun resumenCuentaLosQueCumplenLaMeta() {
        val s = summarize(listOf(rec(80.0, 81.0), rec(80.0, 77.0), rec(80.0, 82.0)))!!
        assertEquals(3, s.n)
        assertEquals(0.0, s.meanDiffDb, 1e-9) // (+1 −3 +2) / 3
        assertEquals(2.0, s.meanAbsDiffDb, 1e-9)
        assertEquals(3.0, s.maxAbsDiffDb, 1e-9)
        assertEquals(2, s.withinTolerance) // ±2 dB: +1 y +2 sí, −3 no
        assertNull(summarize(emptyList()))
    }

    @Test fun valorDelSonometroAceptaComaYRechazaAbsurdos() {
        assertEquals(84.5, parseReference(" 84,5 ")!!, 1e-9)
        assertEquals(84.5, parseReference("84.5")!!, 1e-9)
        assertNull(parseReference(""))
        assertNull(parseReference("abc"))
        assertNull(parseReference("5"))
        assertNull(parseReference("200"))
    }
}

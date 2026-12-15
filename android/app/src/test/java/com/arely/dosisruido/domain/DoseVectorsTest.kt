package com.arely.dosisruido.domain

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Corre los vectores compartidos con el backend (shared/test-vectors/dose_vectors.json).
 * Si pasan aquí y en Python, ambos calculan lo mismo.
 *
 * Ubicación del archivo: variable de entorno DOSE_VECTORS_PATH, o se busca hacia arriba desde
 * la carpeta del módulo en `shared/test-vectors/` y `hipoacusia-ruido/shared/test-vectors/`.
 */
class DoseVectorsTest {

    private fun locate(): File {
        System.getenv("DOSE_VECTORS_PATH")?.let { return File(it) }
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            for (rel in listOf("shared/test-vectors/dose_vectors.json", "hipoacusia-ruido/shared/test-vectors/dose_vectors.json")) {
                val f = File(dir, rel)
                if (f.isFile) return f
            }
            dir = dir.parentFile
        }
        throw AssertionError("No se encontró dose_vectors.json; define DOSE_VECTORS_PATH.")
    }

    private fun criterion(name: String) = when (name) {
        "nts_002_17" -> NTS_002_17
        "osha_pel" -> OSHA_PEL
        else -> throw AssertionError("Criterio desconocido: $name")
    }

    private fun segments(arr: JSONArray): List<Segment> = (0 until arr.length()).map { i ->
        val s = arr.getJSONObject(i)
        val flags = s.optJSONArray("flags")?.let { f -> (0 until f.length()).map { SegmentFlag.valueOf(f.getString(it).uppercase()) }.toSet() } ?: emptySet()
        Segment(s.getDouble("duration_s"), if (s.isNull("level_dba")) null else s.getDouble("level_dba"), flags)
    }

    @Test
    fun sharedVectors() {
        val root = JSONObject(locate().readText(Charsets.UTF_8))
        val tol = root.getDouble("tolerance")
        val cases = root.getJSONArray("cases")
        assertTrue("Debe haber casos", cases.length() > 0)

        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val name = c.getString("name")
            val mic = c.optJSONObject("mic")?.let {
                val d = MicProfile()
                MicProfile(
                    offsetDb = it.optDouble("offset_db", d.offsetDb),
                    uncertaintyDb = it.optDouble("uncertainty_db", d.uncertaintyDb),
                    saturationDb = it.optDouble("saturation_db", d.saturationDb),
                )
            } ?: MicProfile()
            val expectedDuration = if (c.has("expected_duration_s")) c.getDouble("expected_duration_s") else null
            val r = evaluate(segments(c.getJSONArray("segments")), mic, criterion(c.getString("criterion")), expectedDurationS = expectedDuration)

            val exp = c.getJSONObject("expected")
            for (key in exp.keys()) {
                val where = "$name / $key"
                if (exp.isNull(key)) {
                    when (key) {
                        "dose_pct_low", "dose_pct_high" -> continue // null = no se fija en este caso
                        "twa_db" -> assertNull(where, r.twaDb)
                        else -> throw AssertionError("null no esperado en $where")
                    }
                    continue
                }
                when (key) {
                    "status" -> assertEquals(where, exp.getString(key), r.status.name.lowercase())
                    "dose_pct_low" -> assertEquals(where, exp.getDouble(key), r.dosePctLow, tol)
                    "dose_pct" -> assertEquals(where, exp.getDouble(key), r.dosePct, tol)
                    "dose_pct_high" -> assertEquals(where, exp.getDouble(key), r.dosePctHigh, tol)
                    "twa_db" -> assertEquals(where, exp.getDouble(key), r.twaDb ?: Double.NaN, tol)
                    "coverage" -> assertEquals(where, exp.getDouble(key), r.coverage, tol)
                    "n_pocket_segments" -> assertEquals(where, exp.getInt(key), r.nPocketSegments)
                    "n_saturated_segments" -> assertEquals(where, exp.getInt(key), r.nSaturatedSegments)
                    else -> throw AssertionError("Clave sin comparar: $where") // que un vector nuevo no pase en silencio
                }
            }
        }
    }
}

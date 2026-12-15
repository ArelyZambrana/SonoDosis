package com.arely.dosisruido.net

import com.arely.dosisruido.data.AlertaEntity
import com.arely.dosisruido.data.JornadaDao
import com.arely.dosisruido.data.JornadaEntity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncRepositoryTest {

    private fun row(id: String, closed: Boolean = true, synced: Boolean = false, laeq: Double? = 80.0) = JornadaEntity(
        clientUuid = id, inicioMs = 1_700_000_000_000, finMs = 1_700_000_060_000, cerrada = closed,
        laeqDb = laeq, maxDb = 90.0, dosisLow = 0.1, dosis = 0.2, dosisHigh = 0.5, twaDb = 50.0,
        estado = "determined", cobertura = 1.0, nBolsillo = 7, sinCalibrar = true, fuente = "MIC", sincronizada = synced,
    )

    private class FakeDao(rows: List<JornadaEntity>) : JornadaDao {
        val rows = rows.toMutableList()
        override fun guardar(j: JornadaEntity) { rows.removeAll { it.clientUuid == j.clientUuid }; rows += j }
        override fun todas() = rows.toList()
        override fun cerrarAbiertas() = 0
        override fun pendientes() = rows.filter { it.cerrada && !it.sincronizada }.sortedBy { it.inicioMs }
        override fun marcarSincronizadas(ids: List<String>) {
            rows.replaceAll { if (it.clientUuid in ids) it.copy(sincronizada = true) else it }
        }
        override fun marcarTodasSincronizadas() { rows.replaceAll { it.copy(sincronizada = true) } }
        override fun contarPendientes() = pendientes().size
        override fun borrarTodo() = rows.clear()
        fun synced() = rows.filter { it.sincronizada }.map { it.clientUuid }.toSet()
    }

    private class FakeApi(
        val onDelete: () -> ApiResult<Int> = { ApiResult.Ok(0) },
        val onPost: (List<JSONObject>) -> ApiResult<SyncCounts>,
    ) : Api {
        val calls = mutableListOf<List<JSONObject>>()
        var deleteCalls = 0
        override fun deleteAccount(token: String): ApiResult<Int> {
            deleteCalls++
            return onDelete()
        }
        override fun setConsent(token: String, share: Boolean, name: String?): ApiResult<Boolean> = ApiResult.Ok(share)
        override fun register(signup: Signup): ApiResult<Registration> =
            ApiResult.Ok(Registration(1, "t", null))
        override fun fetchProfile(brand: String, model: String): ApiResult<com.arely.dosisruido.calibration.ProfileLookup> =
            ApiResult.Unreachable("no se usa en estas pruebas")
        override fun postJornadas(token: String, jornadas: List<JSONObject>): ApiResult<SyncCounts> {
            calls += jornadas
            return onPost(jornadas)
        }
    }

    private val ok = { l: List<JSONObject> -> ApiResult.Ok(SyncCounts(l.size, 0)) }

    @Test
    fun sendsOnlyClosedPendingRowsAndMarksThem() {
        val dao = FakeDao(listOf(row("a"), row("b", closed = false), row("c", synced = true), row("d")))
        val api = FakeApi(onPost = ok)
        val r = SyncRepository(api, dao).syncPending("tok")
        assertEquals(SyncReport(sent = 2), r)
        assertEquals(listOf("a", "d"), api.calls.flatten().map { it.getString("client_uuid") })
        assertEquals(setOf("a", "c", "d"), dao.synced())
    }

    @Test
    fun nothingPendingMeansNoRequest() {
        val api = FakeApi(onPost = ok)
        assertEquals(SyncReport(), SyncRepository(api, FakeDao(listOf(row("a", synced = true)))).syncPending("tok"))
        assertTrue(api.calls.isEmpty())
    }

    @Test
    fun networkFailureKeepsEverythingPendingForRetry() {
        val dao = FakeDao(listOf(row("a"), row("b")))
        val r = SyncRepository(FakeApi { ApiResult.Unreachable("sin red") }, dao).syncPending("tok")
        assertEquals(SyncError.UNREACHABLE, r.error)
        assertEquals(2, dao.contarPendientes())
    }

    @Test
    fun rejectedTokenStopsAndReportsUnauthorized() {
        val dao = FakeDao(listOf(row("a")))
        val r = SyncRepository(FakeApi { ApiResult.Rejected(401, "Token de trabajador inválido") }, dao).syncPending("tok")
        assertEquals(SyncError.UNAUTHORIZED, r.error)
        assertEquals(1, dao.contarPendientes())
    }

    @Test
    fun oneInvalidRowDoesNotBlockTheOthers() {
        val dao = FakeDao(listOf(row("a"), row("bad"), row("c")))
        val api = FakeApi { l ->
            if (l.any { it.getString("client_uuid") == "bad" }) ApiResult.Rejected(422, "Datos inválidos") else ApiResult.Ok(SyncCounts(l.size, 0))
        }
        val r = SyncRepository(api, dao).syncPending("tok")
        assertEquals(SyncReport(sent = 2, rejected = 1), r)
        assertEquals(setOf("a", "c"), dao.synced())
        assertEquals(1, dao.contarPendientes())
    }

    @Test
    fun largeBacklogIsSentInBatches() {
        val dao = FakeDao(List(120) { row("j$it").copy(inicioMs = 1_700_000_000_000 + it) })
        val api = FakeApi(onPost = ok)
        val r = SyncRepository(api, dao, batchSize = 50).syncPending("tok")
        assertEquals(120, r.sent)
        assertEquals(0, dao.contarPendientes())
        assertEquals(listOf(50, 50, 20), api.calls.map { it.size }) // una llamada por lote
    }

    @Test
    fun serverErrorStopsWithoutMarkingAnything() {
        val dao = FakeDao(listOf(row("a")))
        val r = SyncRepository(FakeApi { ApiResult.Rejected(500, "") }, dao).syncPending("tok")
        assertEquals(SyncError.SERVER, r.error)
        assertEquals(1, dao.contarPendientes())
    }

    @Test
    fun deletingServerDataMarksLocalHistoryAsProcessedAndKeepsIt() {
        val dao = FakeDao(listOf(row("a"), row("b", synced = true), row("open", closed = false)))
        val api = FakeApi(onDelete = { ApiResult.Ok(7) }, onPost = ok)
        val r = SyncRepository(api, dao).deleteServerData("tok")
        assertEquals(DeleteResult.Deleted(7), r)
        assertEquals(3, dao.todas().size) // el historial del teléfono no se borra
        assertTrue(dao.todas().all { it.sincronizada }) // y nada se reenviará solo
        assertEquals(0, dao.contarPendientes())
    }

    @Test
    fun failedDeletionChangesNothingSoItCanBeRetried() {
        val dao = FakeDao(listOf(row("a")))
        val offline = SyncRepository(FakeApi(onDelete = { ApiResult.Unreachable("sin red") }, onPost = ok), dao).deleteServerData("tok")
        assertEquals(DeleteResult.Failed(SyncError.UNREACHABLE, "sin red"), offline)
        val broken = SyncRepository(FakeApi(onDelete = { ApiResult.Rejected(500, "") }, onPost = ok), dao).deleteServerData("tok")
        assertEquals(DeleteResult.Failed(SyncError.SERVER, ""), broken)
        assertEquals(1, dao.contarPendientes()) // sigue pendiente: no se tocó nada
    }

    @Test
    fun unknownAccountCountsAsAlreadyGone() {
        val dao = FakeDao(listOf(row("a")))
        val r = SyncRepository(FakeApi(onDelete = { ApiResult.Rejected(401, "Token de trabajador inválido") }, onPost = ok), dao).deleteServerData("tok")
        assertEquals(DeleteResult.AlreadyGone, r)
        assertEquals(0, dao.contarPendientes())
    }

    @Test
    fun payloadHasExactlyTheServerFieldsAndNothingElse() {
        val p = row("a").toPayload()
        val keys = p.keys().asSequence().toSet()
        assertEquals(
            setOf("client_uuid", "inicio", "fin", "laeq_db", "dosis_low", "dosis", "dosis_high", "estado", "cobertura", "n_bolsillo", "sin_calibrar"),
            keys,
        )
        assertEquals("2023-11-14T22:13:20Z", p.getString("inicio"))
        assertEquals("2023-11-14T22:14:20Z", p.getString("fin"))
        assertEquals(7, p.getInt("n_bolsillo"))
        assertTrue(p.getBoolean("sin_calibrar"))
    }

    @Test
    fun laeqBelowMicrophoneFloorIsSentAsNull() {
        assertTrue(row("a", laeq = -80.0).toPayload().isNull("laeq_db")) // el servidor exige >= 0
        assertTrue(row("a", laeq = null).toPayload().isNull("laeq_db"))
        assertFalse(row("a", laeq = 84.0).toPayload().isNull("laeq_db"))
        assertNotNull(row("a", laeq = 84.0).toPayload().get("laeq_db"))
    }

    @Test
    fun rangeSentSatisfiesServerRule() {
        val p = row("a").toPayload()
        assertTrue(p.getDouble("dosis_low") <= p.getDouble("dosis") && p.getDouble("dosis") <= p.getDouble("dosis_high"))
    }
    private val alertasDeA = { uuid: String ->
        if (uuid == "a") listOf(
            AlertaEntity(clientUuid = "a", horaMs = 1_700_000_020_000, umbral = 50),
            AlertaEntity(clientUuid = "a", horaMs = 1_700_000_040_000, umbral = 100),
        ) else emptyList()
    }

    @Test
    fun alertsTravelWithTheJornadaOnlyWhenSharing() {
        val api = FakeApi(onPost = ok)
        SyncRepository(api, FakeDao(listOf(row("a"), row("b"))), alertasDe = alertasDeA).syncPending("tok")
        val (a, b) = api.calls.single()
        val alertas = a.getJSONArray("alertas")
        assertEquals(2, alertas.length())
        assertEquals(50, alertas.getJSONObject(0).getInt("umbral"))
        assertEquals("2023-11-14T22:13:40Z", alertas.getJSONObject(0).getString("hora"))
        assertEquals(100, alertas.getJSONObject(1).getInt("umbral"))
        assertFalse(b.has("alertas")) // jornada sin alertas: el campo ni aparece
    }

    @Test
    fun withoutSharingNoAlertsLeaveThePhone() {
        val api = FakeApi(onPost = ok)
        SyncRepository(api, FakeDao(listOf(row("a")))).syncPending("tok") // alertasDe = null: no comparte
        assertFalse(api.calls.single().single().has("alertas"))
    }
}

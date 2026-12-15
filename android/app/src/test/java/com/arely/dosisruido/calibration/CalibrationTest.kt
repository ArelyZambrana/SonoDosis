package com.arely.dosisruido.calibration

import com.arely.dosisruido.dsp.BlockLevel
import com.arely.dosisruido.domain.MeasurementSession
import com.arely.dosisruido.net.Api
import com.arely.dosisruido.net.ApiResult
import com.arely.dosisruido.net.Registration
import com.arely.dosisruido.net.SyncCounts
import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrationTest {

    private val profile = CalibrationProfile(profileId = 7, groupId = 3, offsetDb = 4.5, uncertaintyDb = 2.5, saturationDb = 105.0)

    private fun json(calibrado: Boolean = true, offset: Any = 4.5, unc: Any = 2.5, sat: Any = 105.0) = JSONObject(
        """{"calibrado": $calibrado, "grupo_id": 3,
            "perfil": ${if (calibrado) """{"perfil_id": 7, "offset_db": $offset, "uncertainty_db": $unc, "saturation_db": $sat, "bandas": null}""" else "null"}}""",
    )

    @Test
    fun parsesACalibratedAnswer() {
        assertEquals(ProfileLookup.Calibrated(profile), parseProfileLookup(json()))
    }

    @Test
    fun parsesTheNotCalibratedAnswerThatTheServerSendsForUnknownModels() {
        val unknown = JSONObject("""{"calibrado": false, "grupo_id": null, "perfil": null}""")
        assertEquals(ProfileLookup.NotCalibrated, parseProfileLookup(unknown))
    }

    @Test
    fun outOfRangeOrMissingValuesAreRejectedInsteadOfDistortingEveryDose() {
        assertThrows(JSONException::class.java) { parseProfileLookup(json(offset = 45.0)) }   // > 30 dB
        assertThrows(JSONException::class.java) { parseProfileLookup(json(unc = -1.0)) }
        assertThrows(JSONException::class.java) { parseProfileLookup(json(sat = 30.0)) }
        assertThrows(JSONException::class.java) { parseProfileLookup(JSONObject("""{"calibrado": true, "grupo_id": 3}""")) }
    }

    @Test
    fun rangeLimitsAreInclusiveAndNanIsRejected() {
        assertTrue(CalibrationProfile.isValid(-30.0, 0.0, 60.0))
        assertTrue(CalibrationProfile.isValid(30.0, 20.0, 140.0))
        assertFalse(CalibrationProfile.isValid(Double.NaN, 2.0, 100.0))
        assertFalse(CalibrationProfile.isValid(0.0, Double.POSITIVE_INFINITY, 100.0))
    }

    @Test
    fun profileShiftsLevelAndNarrowsTheRangeComparedWithTheGenericOne() {
        val block = BlockLevel(laeqDbfs = -35.0, peakDbfs = -20.0, clipped = false, durationS = 1.0)
        val generic = MeasurementSession(calibrated = false).onBlock(block)
        val calibrated = MeasurementSession(mic = profile.toMicProfile(), calibrated = true).onBlock(block)

        assertEquals(85.0, generic.levelDba, 1e-9)
        assertEquals(89.5, calibrated.levelDba, 1e-9) // +4,5 dB del perfil
        assertTrue(calibrated.calibrated && !generic.calibrated)
        // La incertidumbre del perfil (±2,5) es menor que la supuesta (±6): el rango es más estrecho.
        val genericWidth = generic.result.dosePctHigh / generic.result.dosePctLow
        val calibratedWidth = calibrated.result.dosePctHigh / calibrated.result.dosePctLow
        assertTrue("$calibratedWidth debería ser < $genericWidth", calibratedWidth < genericWidth)
    }

    @Test
    fun profileSaturationLevelIsUsed() {
        // 100 dB(A) medidos: con el perfil genérico (satura a 100) es saturación; con 105 todavía no.
        val block = BlockLevel(laeqDbfs = -20.0, peakDbfs = -10.0, clipped = false, durationS = 1.0)
        val lowSat = MeasurementSession(mic = profile.copy(offsetDb = 0.0, saturationDb = 100.0).toMicProfile(), calibrated = true).onBlock(block)
        val highSat = MeasurementSession(mic = profile.copy(offsetDb = 0.0, saturationDb = 105.0).toMicProfile(), calibrated = true).onBlock(block)
        assertTrue(lowSat.result.dosePctHigh > highSat.result.dosePctHigh)
    }

    private class MemoryStore(override var profile: CalibrationProfile? = null, override var checkedAtMs: Long = 0) : ProfileStore

    private class FakeApi(var answer: ApiResult<ProfileLookup>) : Api {
        var asked: Pair<String, String>? = null
        override fun fetchProfile(brand: String, model: String): ApiResult<ProfileLookup> {
            asked = brand to model
            return answer
        }
        override fun register(signup: com.arely.dosisruido.net.Signup): ApiResult<Registration> = error("no se usa")
        override fun setConsent(token: String, share: Boolean, name: String?): ApiResult<Boolean> = error("no se usa")
        override fun postJornadas(token: String, jornadas: List<JSONObject>): ApiResult<SyncCounts> = error("no se usa")
        override fun deleteAccount(token: String): ApiResult<Int> = error("no se usa")
    }

    private fun repo(api: Api, store: ProfileStore, now: Long = 1_000) = CalibrationRepository(api, store, "Google", "Pixel 9", now = { now })

    @Test
    fun downloadedProfileIsStoredAndQueriedByBrandAndModelOnly() {
        val api = FakeApi(ApiResult.Ok(ProfileLookup.Calibrated(profile)))
        val store = MemoryStore()
        val out = repo(api, store).refresh()
        assertEquals(CalibrationRepository.Outcome.Calibrated(profile), out)
        assertEquals(profile, store.profile)
        assertEquals(1_000L, store.checkedAtMs)
        assertEquals("Google" to "Pixel 9", api.asked)
    }

    @Test
    fun aWithdrawnProfileStopsBeingApplied() {
        val store = MemoryStore(profile = profile)
        val out = repo(FakeApi(ApiResult.Ok(ProfileLookup.NotCalibrated)), store).refresh()
        assertEquals(CalibrationRepository.Outcome.NotCalibrated, out)
        assertNull(store.profile)
    }

    @Test
    fun aFailedLookupKeepsTheStoredProfileAndDoesNotMarkTheCheckAsDone() {
        for (answer in listOf<ApiResult<ProfileLookup>>(ApiResult.Unreachable("sin red"), ApiResult.Rejected(500, ""))) {
            val store = MemoryStore(profile = profile, checkedAtMs = 5)
            val out = repo(FakeApi(answer), store).refresh()
            assertTrue(out is CalibrationRepository.Outcome.Failed)
            assertEquals(profile, store.profile)
            assertEquals(5L, store.checkedAtMs) // se reintentará la próxima vez
        }
    }

    @Test
    fun automaticRefreshWaitsForTheConfiguredAge() {
        val day = 24L * 3600 * 1000
        assertTrue(repo(FakeApi(ApiResult.Unreachable("")), MemoryStore(checkedAtMs = 0), now = day).isStale(day)) // nunca consultado
        assertFalse(repo(FakeApi(ApiResult.Unreachable("")), MemoryStore(checkedAtMs = 1_000), now = day).isStale(day))
        assertTrue(repo(FakeApi(ApiResult.Unreachable("")), MemoryStore(checkedAtMs = 1_000), now = day + 1_000).isStale(day))
    }
}

package com.arely.dosisruido.net

import com.arely.dosisruido.calibration.ProfileLookup
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Probar una dirección de servidor antes de guardarla (cambio de red). */
class LlegoAlServidorTest {
    @Test
    fun respuestaCorrectaOErrorHttpDelServidorCuentanComoQueLlego() {
        assertTrue(ApiResult.Ok(ProfileLookup.NotCalibrated).llegoAlServidor())
        assertTrue(ApiResult.Rejected(404, "").llegoAlServidor())
        assertTrue(ApiResult.Rejected(500, "").llegoAlServidor())
    }

    @Test
    fun sinConexionOUnaRespuestaQueNoEsDelServidorNoCuentan() {
        assertFalse(ApiResult.Unreachable("no hay conexión").llegoAlServidor())
        assertFalse(ApiResult.Rejected(-1, "Respuesta inesperada del servidor").llegoAlServidor())
    }

    @Test
    fun direccionesDeVariasRedesLocalesSeAceptanEnLaVersionDePruebas() {
        // Casa/universidad (192.168.x), hotspot de Android (192.168.43.x o 10.x) y hotspot de iPhone (172.20.10.x).
        for (u in listOf("http://192.168.1.2:8000", "http://192.168.43.2:8000", "http://10.50.1.7:8000", "http://172.20.10.2:8000")) {
            assertTrue(u, checkServerUrl(u, allowLocalHttp = true) == ServerUrlCheck.OK)
        }
        assertTrue(checkServerUrl("http://192.168.43.2", allowLocalHttp = false) == ServerUrlCheck.HTTP_NOT_ALLOWED)
        assertTrue(checkServerUrl("192.168.43.2:8000", allowLocalHttp = true) == ServerUrlCheck.MISSING_SCHEME)
    }
}

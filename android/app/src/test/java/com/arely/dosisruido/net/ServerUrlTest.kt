package com.arely.dosisruido.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerUrlTest {
    @Test fun httpsSiempreSirve() {
        assertEquals(ServerUrlCheck.OK, checkServerUrl("https://servidor.ejemplo.org", allowLocalHttp = false))
        assertEquals(ServerUrlCheck.OK, checkServerUrl(" https://1.2.3.4:8443/ ", allowLocalHttp = true))
    }

    @Test fun httpSoloHaciaLaRedLocalYEnPruebas() {
        for (url in listOf("http://192.168.1.10:8000", "http://10.0.2.2:8000", "http://172.20.5.3:8000/", "http://localhost:8000", "http://127.0.0.1:8000")) {
            assertEquals(url, ServerUrlCheck.OK, checkServerUrl(url, allowLocalHttp = true))
            assertEquals(url, ServerUrlCheck.HTTP_NOT_ALLOWED, checkServerUrl(url, allowLocalHttp = false))
        }
    }

    @Test fun httpHaciaInternetSeRechaza() {
        for (url in listOf("http://8.8.8.8:8000", "http://ejemplo.org", "http://172.32.0.1", "http://192.169.1.1", "http://192.168.1.10.evil.com")) {
            assertEquals(url, ServerUrlCheck.HTTP_NOT_ALLOWED, checkServerUrl(url, allowLocalHttp = true))
        }
    }

    @Test fun sinEsquemaSePide() {
        assertEquals(ServerUrlCheck.MISSING_SCHEME, checkServerUrl("192.168.1.10:8000", allowLocalHttp = true))
        assertEquals(ServerUrlCheck.MISSING_SCHEME, checkServerUrl("", allowLocalHttp = true))
        assertEquals(ServerUrlCheck.MISSING_SCHEME, checkServerUrl("https://", allowLocalHttp = true))
    }

    @Test fun ipLocalBienFormada() {
        assertTrue(isLocalHost("192.168.0.1"))
        assertFalse(isLocalHost("192.168.0.256"))
        assertFalse(isLocalHost("192.168.0"))
        assertFalse(isLocalHost("192.168..1"))
    }
}

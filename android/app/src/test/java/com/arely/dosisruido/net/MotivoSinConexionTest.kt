package com.arely.dosisruido.net

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Los fallos de red se muestran en español, no con el texto en inglés de Android. */
class MotivoSinConexionTest {
    @Test
    fun cadaFalloTieneSuMotivoEnEspanol() {
        assertEquals("el servidor no responde; revisa que esté encendido y la dirección",
            motivoSinConexion(ConnectException("failed to connect to /192.168.1.2 (port 8000)")))
        assertEquals("no hubo respuesta a tiempo; revisa que el celular esté conectado al mismo WiFi que la laptop y que el servidor esté encendido",
            motivoSinConexion(SocketTimeoutException("timeout")))
        assertEquals("no se encontró esa dirección", motivoSinConexion(UnknownHostException("Unable to resolve host")))
        assertEquals("Android no permite http:// a esa dirección",
            motivoSinConexion(IOException("Cleartext HTTP traffic to example.com not permitted")))
        assertEquals("no hay conexión", motivoSinConexion(IOException("Software caused connection abort")))
    }
}

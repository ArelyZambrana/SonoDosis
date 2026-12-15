package com.arely.dosisruido.net

import com.arely.dosisruido.net.RedLocal.Candidata
import com.arely.dosisruido.net.RedLocal.Tipo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Elegir por qué red del celular ir al servidor (el caso del Xiaomi: WiFi + datos móviles). */
class RedLocalTest {
    private val datos = Candidata("datos", Tipo.OTRA, listOf("10.120.4.7" to 30))
    private val wifi = Candidata("wifi", Tipo.WIFI_O_CABLE, listOf("192.168.1.3" to 24))

    @Test
    fun servidorDeLaRedLocalVaPorElWifiAunqueLosDatosSeanLaRedPorDefecto() {
        assertEquals("wifi", RedLocal.elegir("192.168.1.2", listOf(datos, wifi)))
    }

    @Test
    fun servidorDeInternetSigueLaRedPorDefecto() {
        assertNull(RedLocal.elegir("203.0.113.5", listOf(datos, wifi)))
        assertNull(RedLocal.elegir("servidor.ejemplo.org", listOf(datos, wifi)))
        assertNull(RedLocal.elegir("127.0.0.1", listOf(datos, wifi)))
    }

    @Test
    fun sinWifiSeDejaElegirAAndroid() {
        assertNull(RedLocal.elegir("192.168.1.2", listOf(datos)))
    }

    @Test
    fun emuladorSinSubredComunUsaSuWifi() {
        val wifiEmulador = Candidata("wifi", Tipo.WIFI_O_CABLE, listOf("10.0.2.16" to 24))
        assertEquals("wifi", RedLocal.elegir("192.168.1.2", listOf(wifiEmulador)))
        assertEquals("wifi", RedLocal.elegir("10.0.2.2", listOf(wifiEmulador)))
    }

    @Test
    fun unaVpnConEsaSubredGanaYUnaVpnSinEllaNoSeEstorba() {
        val vpn = Candidata("vpn", Tipo.VPN, listOf("10.255.1.9" to 16))
        assertEquals("vpn", RedLocal.elegir("10.255.1.252", listOf(wifi, vpn)))
        assertEquals("wifi", RedLocal.elegir("192.168.1.2", listOf(wifi, vpn)))
        assertNull(RedLocal.elegir("10.8.0.1", listOf(wifi, vpn))) // la VPN puede ser la que llega: decide Android
    }

    @Test
    fun cuentasDeSubred() {
        val a = RedLocal.ipv4("192.168.1.2")!!
        assertTrue(RedLocal.mismaSubred(a, RedLocal.ipv4("192.168.1.200")!!, 24))
        assertFalse(RedLocal.mismaSubred(a, RedLocal.ipv4("192.168.2.2")!!, 24))
        assertTrue(RedLocal.mismaSubred(a, RedLocal.ipv4("192.168.2.2")!!, 16))
        assertTrue(RedLocal.esPrivada(RedLocal.ipv4("172.20.0.1")!!))
        assertFalse(RedLocal.esPrivada(RedLocal.ipv4("172.32.0.1")!!))
        assertNull(RedLocal.ipv4("192.168.1"))
        assertNull(RedLocal.ipv4("192.168.1.256"))
    }
}

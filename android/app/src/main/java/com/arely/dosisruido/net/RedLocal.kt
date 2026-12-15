package com.arely.dosisruido.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.URL

/**
 * Por qué existe: en un celular real (Xiaomi, HyperOS) el navegador llegaba al servidor de la laptop por WiFi,
 * pero la app no: Android mandaba las conexiones de la app por la red "por defecto", que puede ser la de datos
 * móviles (por ejemplo si el celular cree que ese WiFi no tiene internet, o con la "aceleración" de red de
 * Xiaomi). Por datos móviles una dirección 192.168.x.x no existe y la conexión termina por tiempo agotado.
 *
 * Arreglo: si la dirección del servidor es de red local (10.x, 172.16–31.x, 192.168.x), la conexión se abre por
 * la red WiFi (o cable, o VPN) que tiene esa subred. Si el celular ya usa esa red por defecto, no cambia nada.
 */
object RedLocal {

    /** Lo que importa de cada red del celular para elegir. `direcciones`: IPv4 propia y largo de prefijo. */
    data class Candidata<T>(val red: T, val tipo: Tipo, val direcciones: List<Pair<String, Int>>)

    enum class Tipo { WIFI_O_CABLE, VPN, OTRA }

    /**
     * Red a usar para llegar a [host], o `null` para dejar que Android elija (la red por defecto):
     * 1. si [host] no es una IPv4 privada, `null`;
     * 2. la red WiFi, cable o VPN que tenga [host] dentro de su subred;
     * 3. si ninguna la tiene (por ejemplo el emulador, que llega a la laptop por su propia red), la primera red
     *    WiFi o cable, salvo que haya una VPN activa: esa puede ser la que llega, y se deja elegir a Android.
     */
    fun <T> elegir(host: String, redes: List<Candidata<T>>): T? {
        val destino = ipv4(host) ?: return null
        if (!esPrivada(destino)) return null
        val utiles = redes.filter { it.tipo != Tipo.OTRA }
        utiles.firstOrNull { c -> c.direcciones.any { (ip, prefijo) -> ipv4(ip)?.let { mismaSubred(destino, it, prefijo) } == true } }
            ?.let { return it.red }
        if (utiles.any { it.tipo == Tipo.VPN }) return null
        return utiles.firstOrNull { it.tipo == Tipo.WIFI_O_CABLE }?.red
    }

    /** Abre la conexión por la red elegida; sin permiso o sin redes que convengan, como siempre. */
    fun abrir(context: Context, url: URL): HttpURLConnection {
        val red = try {
            redPara(context.applicationContext, url.host)
        } catch (_: SecurityException) {
            null
        } catch (_: RuntimeException) {
            null
        }
        return (red?.openConnection(url) ?: url.openConnection()) as HttpURLConnection
    }

    private fun redPara(context: Context, host: String): Network? {
        if (ipv4(host)?.let(::esPrivada) != true) return null
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        @Suppress("DEPRECATION") // allNetworks sigue siendo la forma directa de listar las redes conectadas
        val redes = cm.allNetworks.mapNotNull { n ->
            val caps = cm.getNetworkCapabilities(n) ?: return@mapNotNull null
            val tipo = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> Tipo.VPN
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Tipo.WIFI_O_CABLE
                else -> Tipo.OTRA
            }
            val dirs = cm.getLinkProperties(n)?.linkAddresses.orEmpty()
                .filter { it.address is Inet4Address }
                .mapNotNull { la -> la.address.hostAddress?.let { it to la.prefixLength } }
            Candidata(n, tipo, dirs)
        }
        return elegir(host, redes)
    }

    /** "192.168.1.2" → entero de 32 bits; cualquier otra cosa → null. */
    fun ipv4(host: String): Int? {
        val partes = host.split('.')
        if (partes.size != 4) return null
        var valor = 0
        for (p in partes) {
            if (p.isEmpty() || p.length > 3 || !p.all(Char::isDigit)) return null
            val n = p.toInt()
            if (n > 255) return null
            valor = (valor shl 8) or n
        }
        return valor
    }

    private fun octeto(ip: Int, i: Int) = (ip ushr (24 - 8 * i)) and 0xFF

    /** 10.x, 172.16–31.x y 192.168.x (no 127.x: esa es el propio celular). */
    fun esPrivada(ip: Int): Boolean {
        val a = octeto(ip, 0)
        val b = octeto(ip, 1)
        return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168)
    }

    fun mismaSubred(a: Int, b: Int, prefijo: Int): Boolean {
        if (prefijo !in 1..32) return false
        val mascara = if (prefijo == 32) -1 else (-1 shl (32 - prefijo))
        return (a and mascara) == (b and mascara)
    }
}

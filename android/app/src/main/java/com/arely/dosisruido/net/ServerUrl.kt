package com.arely.dosisruido.net

/** Resultado de revisar la dirección del servidor que escribió la persona. */
enum class ServerUrlCheck { OK, MISSING_SCHEME, HTTP_NOT_ALLOWED }

/**
 * Con `https://` se acepta cualquier servidor. Con `http://` (sin cifrar) solo si [allowLocalHttp] (versión de
 * pruebas) y la dirección es del propio equipo o de una red local: 10.x.x.x, 172.16–31.x.x, 192.168.x.x,
 * `localhost`. Así los celulares de prueba pueden usar el servidor de la laptop por WiFi, pero los datos no viajan
 * sin cifrar por internet.
 */
fun checkServerUrl(url: String, allowLocalHttp: Boolean): ServerUrlCheck {
    val u = url.trim()
    val lower = u.lowercase()
    return when {
        lower.startsWith("https://") -> if (hostOf(u.substring(8)).isNotEmpty()) ServerUrlCheck.OK else ServerUrlCheck.MISSING_SCHEME
        lower.startsWith("http://") ->
            if (allowLocalHttp && isLocalHost(hostOf(u.substring(7)))) ServerUrlCheck.OK else ServerUrlCheck.HTTP_NOT_ALLOWED
        else -> ServerUrlCheck.MISSING_SCHEME
    }
}

/** "192.168.1.10:8000/api" → "192.168.1.10". */
private fun hostOf(rest: String): String {
    val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#').substringAfterLast('@')
    return if (authority.startsWith("[")) authority.substringBefore(']') + "]" else authority.substringBefore(':')
}

fun isLocalHost(host: String): Boolean {
    val h = host.lowercase()
    if (h == "localhost" || h == "[::1]") return true
    val parts = h.split('.')
    if (parts.size != 4) return false
    val o = parts.map { p -> p.toIntOrNull()?.takeIf { p.isNotEmpty() && p.length <= 3 && it in 0..255 } ?: return false }
    return o[0] == 127 || o[0] == 10 || (o[0] == 192 && o[1] == 168) || (o[0] == 172 && o[1] in 16..31)
}

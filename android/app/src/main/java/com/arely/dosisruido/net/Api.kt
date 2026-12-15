package com.arely.dosisruido.net

import com.arely.dosisruido.calibration.ProfileLookup
import com.arely.dosisruido.calibration.parseProfileLookup
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>

    /** El servidor contestó con un error HTTP (`code`) y, si lo trae, un mensaje (`detail`). */
    data class Rejected(val code: Int, val detail: String) : ApiResult<Nothing>

    /** No hubo respuesta: sin red, servidor apagado, dirección mal escrita. */
    data class Unreachable(val message: String) : ApiResult<Nothing>
}

/**
 * Datos del alta en el servidor. `shareWithOrganization` es un consentimiento aparte y explícito: solo con él el
 * servidor guarda `name` y la organización puede ver al trabajador por su nombre; sin él, el nombre ni se envía.
 */
data class Signup(
    val alias: String,
    val occupation: String, // el "puesto"
    val shift: String?, // mañana | tarde | noche | rotativo, o null
    val inviteCode: String?,
    val shareWithOrganization: Boolean,
    val name: String?,
) {
    fun toJson(): JSONObject {
        val body = JSONObject().put("alias", alias).put("ocupacion", occupation)
        if (!shift.isNullOrBlank()) body.put("turno", shift)
        if (!inviteCode.isNullOrBlank()) body.put("codigo_invitacion", inviteCode.trim())
        body.put("comparte_con_organizacion", shareWithOrganization)
        // El nombre solo viaja si la persona aceptó compartirlo.
        if (shareWithOrganization && !name.isNullOrBlank()) body.put("nombre", name.trim())
        return body
    }
}

/**
 * ¿La dirección llegó a un servidor de SonoDosis? Sirve para probar una dirección antes de guardarla: cuenta como sí
 * una respuesta correcta o un error HTTP normal del servidor; no cuenta "sin conexión" ni una respuesta que no es
 * del servidor (código -1: no entendió el formato, por ejemplo otra página en esa dirección).
 */
fun ApiResult<*>.llegoAlServidor(): Boolean = when (this) {
    is ApiResult.Ok -> true
    is ApiResult.Rejected -> code > 0
    is ApiResult.Unreachable -> false
}

data class Registration(val workerId: Long, val token: String, val organizationId: Long?, val sharing: Boolean = false)

data class SyncCounts(val accepted: Int, val duplicates: Int)

/** Lo que la app necesita del servidor (informe, RF07). Es una interfaz para poder probar sin red. */
interface Api {
    fun register(signup: Signup): ApiResult<Registration>

    /** Aceptar o retirar que la organización vea el nombre y las jornadas propias. Devuelve el estado que quedó. */
    fun setConsent(token: String, share: Boolean, name: String?): ApiResult<Boolean>
    fun postJornadas(token: String, jornadas: List<JSONObject>): ApiResult<SyncCounts>

    /** Baja voluntaria: el servidor borra la cuenta y todas sus jornadas. Devuelve cuántas jornadas borró. */
    fun deleteAccount(token: String): ApiResult<Int>

    /** Perfil de calibración del modelo de teléfono (informe, RF02). Público: no lleva cuenta ni token. */
    fun fetchProfile(brand: String, model: String): ApiResult<ProfileLookup>
}

/**
 * Cliente HTTP mínimo con `HttpURLConnection`: sin dependencias extra. `abrir` decide por qué red sale la conexión;
 * en el celular se usa [paraTelefono], que va por el WiFi cuando el servidor es de la red local (ver [RedLocal]).
 */
class HttpApi(baseUrl: String, private val abrir: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }) : Api {
    private val base = baseUrl.trim().trimEnd('/')

    override fun register(signup: Signup): ApiResult<Registration> =
        call("/api/v1/trabajadores/registro", "POST", signup.toJson(), token = null) { json ->
            Registration(
                workerId = json.getLong("trabajador_id"),
                token = json.getString("token"),
                organizationId = if (json.isNull("organizacion_id")) null else json.getLong("organizacion_id"),
                sharing = json.optBoolean("comparte_con_organizacion", false),
            )
        }

    override fun setConsent(token: String, share: Boolean, name: String?): ApiResult<Boolean> {
        val body = JSONObject().put("comparte_con_organizacion", share)
        if (share && !name.isNullOrBlank()) body.put("nombre", name.trim())
        return call("/api/v1/trabajadores/yo/consentimiento", "POST", body, token) { json ->
            json.getBoolean("comparte_con_organizacion")
        }
    }

    override fun postJornadas(token: String, jornadas: List<JSONObject>): ApiResult<SyncCounts> {
        val body = JSONObject().put("jornadas", JSONArray(jornadas))
        return call("/api/v1/sync/jornadas", "POST", body, token) { json ->
            SyncCounts(json.getInt("aceptadas"), json.getInt("duplicadas"))
        }
    }

    override fun deleteAccount(token: String): ApiResult<Int> =
        call("/api/v1/trabajadores/yo", "DELETE", body = null, token = token) { json -> json.getInt("jornadas_borradas") }

    override fun fetchProfile(brand: String, model: String): ApiResult<ProfileLookup> {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        return call("/api/v1/calibracion/perfil?marca=${enc(brand)}&modelo=${enc(model)}", "GET", body = null, token = null, parse = ::parseProfileLookup)
    }

    private fun <T> call(path: String, method: String, body: JSONObject?, token: String?, parse: (JSONObject) -> T): ApiResult<T> {
        val conn = try {
            abrir(URL(base + path))
        } catch (e: IOException) {
            return ApiResult.Unreachable(motivoSinConexion(e))
        }
        return try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code in 200..299) ApiResult.Ok(parse(JSONObject(text))) else ApiResult.Rejected(code, detailOf(text))
        } catch (e: IOException) {
            ApiResult.Unreachable(motivoSinConexion(e))
        } catch (e: JSONException) {
            ApiResult.Rejected(-1, "Respuesta inesperada del servidor")
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        fun paraTelefono(context: android.content.Context, baseUrl: String): HttpApi {
            val app = context.applicationContext
            return HttpApi(baseUrl) { url -> RedLocal.abrir(app, url) }
        }
    }

    /** FastAPI devuelve `{"detail": "texto"}` o, en validaciones, `{"detail": [ ... ]}`. */
    private fun detailOf(text: String): String = try {
        val d = JSONObject(text).opt("detail")
        if (d is String) d else "Datos inválidos"
    } catch (_: JSONException) {
        ""
    }
}

/**
 * Motivo en español de un fallo de red. Android describe estos errores en inglés ("failed to connect…"),
 * y ese texto se mostraba tal cual en pantalla.
 */
fun motivoSinConexion(e: IOException): String = when {
    e is java.net.MalformedURLException -> "la dirección no es válida"
    e is java.net.UnknownHostException -> "no se encontró esa dirección"
    e is java.net.SocketTimeoutException ->
        "no hubo respuesta a tiempo; revisa que el celular esté conectado al mismo WiFi que la laptop y que el servidor esté encendido"
    e is java.net.NoRouteToHostException -> "no se llega a esa dirección; revisa que estés en la misma red WiFi"
    e is java.net.ConnectException -> "el servidor no responde; revisa que esté encendido y la dirección"
    e is javax.net.ssl.SSLException -> "falló la conexión segura (HTTPS)"
    e.message?.contains("Cleartext", ignoreCase = true) == true -> "Android no permite http:// a esa dirección"
    else -> "no hay conexión"
}

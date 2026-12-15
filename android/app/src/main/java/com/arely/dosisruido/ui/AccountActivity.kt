package com.arely.dosisruido.ui

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.arely.dosisruido.BuildConfig
import com.arely.dosisruido.R
import com.arely.dosisruido.net.ServerUrlCheck
import com.arely.dosisruido.net.checkServerUrl
import com.arely.dosisruido.calibration.CalibrationRepository
import com.arely.dosisruido.calibration.CalibrationRunner
import com.arely.dosisruido.calibration.PrefsProfileStore
import com.arely.dosisruido.data.AppDatabase
import com.arely.dosisruido.domain.MicProfile
import com.arely.dosisruido.net.ApiResult
import com.arely.dosisruido.net.llegoAlServidor
import com.arely.dosisruido.net.DeleteResult
import com.arely.dosisruido.service.MeasurementBus
import com.arely.dosisruido.net.SyncError
import com.arely.dosisruido.net.SyncReport
import com.arely.dosisruido.net.SyncRunner
import com.arely.dosisruido.net.SyncSettings
import com.arely.dosisruido.net.Signup
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/**
 * Registro opcional y envío de jornadas al servidor (RF07). Mientras la persona no se registre,
 * nada sale del teléfono. Se envían solo resúmenes de jornada, nunca audio.
 */
class AccountActivity : AppCompatActivity() {

    private lateinit var settings: SyncSettings
    private lateinit var panelRegister: View
    private lateinit var panelAccount: View
    private lateinit var etServer: TextInputEditText
    private lateinit var etAlias: TextInputEditText
    private lateinit var etOccupation: TextInputEditText
    private lateinit var etInvite: TextInputEditText
    private lateinit var tvAccount: TextView
    private lateinit var tvPending: TextView
    private lateinit var tvServer: TextView
    private lateinit var tvResult: TextView
    private lateinit var btnRegister: Button
    private lateinit var btnSync: Button
    private lateinit var btnDelete: Button
    private lateinit var tvCalStatus: TextView
    private lateinit var btnCalibration: Button
    private lateinit var spShift: Spinner
    private lateinit var cbShare: CheckBox
    private lateinit var tilName: TextInputLayout
    private lateinit var etName: TextInputEditText
    private lateinit var tvSharing: TextView
    private lateinit var btnConsent: Button

    // Valores que entiende el servidor, en el mismo orden que las etiquetas del selector. El primero es "sin turno".
    private val shiftValues = listOf<String?>(null, "mañana", "tarde", "noche", "rotativo")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_account)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        settings = SyncSettings(this)
        panelRegister = findViewById(R.id.panelRegister)
        panelAccount = findViewById(R.id.panelAccount)
        etServer = findViewById(R.id.etServer)
        etAlias = findViewById(R.id.etAlias)
        etOccupation = findViewById(R.id.etOccupation)
        etInvite = findViewById(R.id.etInvite)
        tvAccount = findViewById(R.id.tvAccount)
        tvPending = findViewById(R.id.tvPending)
        tvServer = findViewById(R.id.tvServer)
        findViewById<Button>(R.id.btnServer).setOnClickListener { askServer() }
        tvResult = findViewById(R.id.tvResult)
        btnRegister = findViewById(R.id.btnRegister)
        btnSync = findViewById(R.id.btnSync)

        spShift = findViewById(R.id.spShift)
        spShift.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item,
            listOf(R.string.turno_ninguno, R.string.turno_manana, R.string.turno_tarde, R.string.turno_noche, R.string.turno_rotativo)
                .map { getString(it) },
        )
        cbShare = findViewById(R.id.cbShare)
        tilName = findViewById(R.id.tilName)
        etName = findViewById(R.id.etName)
        cbShare.setOnCheckedChangeListener { _, checked -> tilName.visibility = if (checked) View.VISIBLE else View.GONE }
        tvSharing = findViewById(R.id.tvSharing)
        btnConsent = findViewById(R.id.btnConsent)
        btnConsent.setOnClickListener { if (settings.sharing) confirmWithdraw() else askNameToShare() }

        etServer.setText(settings.serverUrl)
        findViewById<TextView>(R.id.tvCalDevice).text =
            getString(R.string.calibracion_telefono_fmt, CalibrationRunner.brand, CalibrationRunner.model)
        tvCalStatus = findViewById(R.id.tvCalStatus)
        btnCalibration = findViewById(R.id.btnCalibration)
        btnCalibration.setOnClickListener { searchCalibration() }
        btnRegister.setOnClickListener { register() }
        btnSync.setOnClickListener { sync() }
        btnDelete = findViewById(R.id.btnDelete)
        btnDelete.setOnClickListener {
            if (MeasurementBus.state.running) return@setOnClickListener fail(getString(R.string.borrado_midiendo))
            AlertDialog.Builder(this)
                .setTitle(R.string.borrar_servidor_titulo)
                .setMessage(R.string.borrar_servidor_mensaje)
                .setPositiveButton(R.string.borrar_servidor_confirmar) { _, _ -> deleteServerData() }
                .setNegativeButton(R.string.cancelar, null)
                .show()
        }
        findViewById<Button>(R.id.btnForget).setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle(R.string.dejar_titulo)
                .setMessage(R.string.dejar_mensaje)
                .setPositiveButton(R.string.dejar_confirmar) { _, _ ->
                    settings.forget()
                    tvResult.text = ""
                    refresh()
                }
                .setNegativeButton(R.string.cancelar, null)
                .show()
        }
    }

    override fun onStart() {
        super.onStart()
        refresh()
    }

    private fun refresh() {
        showCalibration()
        val registered = settings.registered
        panelRegister.visibility = if (registered) View.GONE else View.VISIBLE
        panelAccount.visibility = if (registered) View.VISIBLE else View.GONE
        if (!registered) return
        tvAccount.text = getString(
            R.string.cuenta_resumen_fmt,
            settings.alias.orEmpty(),
            settings.occupation.orEmpty(),
            getString(if (settings.inOrganization) R.string.con_organizacion else R.string.sin_organizacion),
        )
        showSharing()
        tvServer.text = getString(R.string.servidor_actual_fmt, settings.serverUrl)
        AppDatabase.io.execute {
            val pending = AppDatabase.get(this).jornadas().contarPendientes()
            runOnUiThread { tvPending.text = resources.getQuantityString(R.plurals.pendientes_fmt, pending, pending) }
        }
    }

    /** Estado del consentimiento. Solo tiene sentido dentro de una organización. */
    private fun showSharing() {
        val inOrg = settings.inOrganization
        tvSharing.visibility = if (inOrg) View.VISIBLE else View.GONE
        btnConsent.visibility = if (inOrg) View.VISIBLE else View.GONE
        if (!inOrg) return
        if (settings.sharing) {
            tvSharing.text = getString(R.string.compartiendo_fmt, settings.sharedName.orEmpty())
            btnConsent.setText(R.string.compartir_retirar)
        } else {
            tvSharing.setText(R.string.no_compartiendo)
            btnConsent.setText(R.string.compartir_activar)
        }
    }

    /**
     * Cambiar la dirección del servidor sin recompilar y sin volver a registrarse: el token de la cuenta sigue valiendo
     * mientras sea el mismo servidor (la misma base de datos), aunque cambie su IP al cambiar de red.
     */
    private fun askServer() {
        val input = android.widget.EditText(this).apply {
            setText(settings.serverUrl)
            setSelectAllOnFocus(true)
            setHint(R.string.campo_servidor)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.servidor_cambiar_titulo)
            .setMessage(R.string.servidor_cambiar_mensaje)
            .setView(input)
            .setPositiveButton(R.string.servidor_probar_guardar) { _, _ -> changeServer(input.text.toString().trim(), probe = true) }
            .setNeutralButton(R.string.servidor_guardar_sin_probar) { _, _ -> changeServer(input.text.toString().trim(), probe = false) }
            .setNegativeButton(R.string.cancelar, null)
            .show()
    }

    private fun changeServer(url: String, probe: Boolean) {
        serverUrlError(url)?.let { return fail(it) }
        if (!probe) {
            settings.serverUrl = url
            refresh()
            tvResult.text = getString(R.string.servidor_guardado_sin_probar)
            return
        }
        tvResult.text = getString(R.string.conectando)
        SyncRunner.probarServidor(this, url, CalibrationRunner.brand, CalibrationRunner.model) { result ->
            when {
                result.llegoAlServidor() -> {
                    settings.serverUrl = url
                    refresh()
                    tvResult.text = getString(R.string.servidor_guardado_ok, url)
                    sync() // de una vez se envía lo pendiente: así se ve que el panel recibe
                }
                result is ApiResult.Unreachable -> fail(getString(R.string.servidor_no_cambio_fmt, result.message))
                else -> fail(getString(R.string.servidor_no_es_sonodosis))
            }
        }
    }

    private fun confirmWithdraw() {
        AlertDialog.Builder(this)
            .setTitle(R.string.compartir_retirar_titulo)
            .setMessage(R.string.compartir_retirar_mensaje)
            .setPositiveButton(R.string.compartir_retirar) { _, _ -> changeConsent(false, null) }
            .setNegativeButton(R.string.cancelar, null)
            .show()
    }

    private fun askNameToShare() {
        val input = android.widget.EditText(this).apply {
            setHint(R.string.campo_nombre)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.compartir_activar_titulo)
            .setMessage(R.string.compartir_activar_mensaje)
            .setView(input)
            .setPositiveButton(R.string.compartir_confirmar) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) fail(getString(R.string.error_compartir_sin_nombre)) else changeConsent(true, name)
            }
            .setNegativeButton(R.string.cancelar, null)
            .show()
    }

    private fun changeConsent(share: Boolean, name: String?) {
        btnConsent.isEnabled = false
        tvResult.text = getString(R.string.conectando)
        SyncRunner.setConsent(this, share, name) { result ->
            btnConsent.isEnabled = true
            when (result) {
                is ApiResult.Ok -> tvResult.text = getString(if (result.value) R.string.compartir_ok else R.string.compartir_retirado)
                is ApiResult.Rejected -> fail(result.detail.ifEmpty { getString(R.string.error_servidor_rechazo, result.code) })
                is ApiResult.Unreachable -> fail(getString(R.string.error_sin_conexion, result.message))
            }
            showSharing()
        }
    }

    private fun showCalibration() {
        val p = PrefsProfileStore(this).profile
        tvCalStatus.text = if (p != null) {
            getString(R.string.calibracion_con_perfil_fmt, p.profileId, p.groupId, p.offsetDb, p.uncertaintyDb, p.saturationDb)
        } else {
            getString(R.string.calibracion_sin_perfil_fmt, MicProfile().uncertaintyDb)
        }
    }

    /** Sin cuenta, la dirección sale del formulario; con cuenta, de la guardada. */
    private fun searchCalibration() {
        val server = (if (settings.registered) settings.serverUrl else etServer.text.toString()).trim()
        serverUrlError(server)?.let { return fail(it) }
        val hadProfile = PrefsProfileStore(this).profile != null
        btnCalibration.isEnabled = false
        tvResult.text = getString(R.string.conectando)
        CalibrationRunner.refresh(this, server) { outcome ->
            btnCalibration.isEnabled = true
            tvResult.text = when (outcome) {
                is CalibrationRepository.Outcome.Calibrated -> getString(R.string.calibracion_encontrado)
                CalibrationRepository.Outcome.NotCalibrated ->
                    getString(if (hadProfile) R.string.calibracion_no_hay_y_retirado else R.string.calibracion_no_hay)
                is CalibrationRepository.Outcome.Failed ->
                    if (outcome.unreachable) getString(R.string.calibracion_sin_conexion, outcome.detail)
                    else outcome.detail.ifEmpty { getString(R.string.error_servidor_rechazo, outcome.code) }
            }
            showCalibration()
        }
    }

    /** `null` si la dirección sirve; si no, el mensaje para la persona. HTTP solo hacia la red local y en pruebas. */
    private fun serverUrlError(server: String): String? = when (checkServerUrl(server, allowLocalHttp = BuildConfig.DEBUG)) {
        ServerUrlCheck.OK -> null
        ServerUrlCheck.MISSING_SCHEME -> getString(R.string.error_servidor)
        ServerUrlCheck.HTTP_NOT_ALLOWED -> getString(R.string.error_servidor_http)
    }

    private fun register() {
        val server = etServer.text.toString().trim()
        val alias = etAlias.text.toString().trim()
        val occupation = etOccupation.text.toString().trim()
        serverUrlError(server)?.let { return fail(it) }
        if (alias.isEmpty() || occupation.isEmpty()) return fail(getString(R.string.error_campos))
        val invite = etInvite.text.toString().trim()
        val share = cbShare.isChecked
        val name = etName.text.toString().trim()
        // El consentimiento se valida aquí para no mandar un alta que el servidor va a rechazar.
        if (share && invite.isEmpty()) return fail(getString(R.string.error_compartir_sin_codigo))
        if (share && name.isEmpty()) return fail(getString(R.string.error_compartir_sin_nombre))
        btnRegister.isEnabled = false
        tvResult.text = getString(R.string.conectando)
        val signup = Signup(
            alias = alias, occupation = occupation, shift = shiftValues[spShift.selectedItemPosition],
            inviteCode = invite.ifEmpty { null }, shareWithOrganization = share, name = if (share) name else null,
        )
        SyncRunner.register(this, server, signup) { result ->
            btnRegister.isEnabled = true
            when (result) {
                is ApiResult.Ok -> {
                    tvResult.text = getString(R.string.registro_ok)
                    refresh()
                    sync()
                }
                is ApiResult.Rejected -> fail(result.detail.ifEmpty { getString(R.string.error_servidor_rechazo, result.code) })
                is ApiResult.Unreachable -> fail(getString(R.string.error_sin_conexion, result.message))
            }
        }
    }

    private fun sync() {
        btnSync.isEnabled = false
        tvResult.text = getString(R.string.conectando)
        SyncRunner.syncNow(this) { report, pending ->
            btnSync.isEnabled = true
            tvResult.text = describe(report)
            tvPending.text = resources.getQuantityString(R.plurals.pendientes_fmt, pending, pending)
        }
    }

    private fun deleteServerData() {
        btnDelete.isEnabled = false
        btnSync.isEnabled = false
        tvResult.text = getString(R.string.conectando)
        SyncRunner.deleteServerData(this) { result ->
            btnDelete.isEnabled = true
            btnSync.isEnabled = true
            when (result) {
                is DeleteResult.Deleted -> tvResult.text = resources.getQuantityString(R.plurals.borrado_ok_fmt, result.jornadas, result.jornadas)
                DeleteResult.AlreadyGone -> tvResult.text = getString(R.string.borrado_ya_no_estaba)
                is DeleteResult.Failed -> tvResult.text = getString(
                    R.string.borrado_falla,
                    if (result.error == SyncError.UNREACHABLE) getString(R.string.borrado_sin_conexion, result.detail)
                    else getString(R.string.error_servidor_generico),
                )
            }
            refresh() // si se borró, vuelve el formulario de registro
        }
    }

    private fun describe(r: SyncReport): String = when (r.error) {
        null -> buildString {
            append(if (r.sent == 0) getString(R.string.nada_que_enviar) else resources.getQuantityString(R.plurals.enviadas_fmt, r.sent, r.sent))
            if (r.rejected > 0) append(" ").append(resources.getQuantityString(R.plurals.rechazadas_fmt, r.rejected, r.rejected))
        }
        SyncError.UNREACHABLE -> getString(R.string.error_sin_conexion, r.detail)
        SyncError.UNAUTHORIZED -> getString(R.string.error_token)
        SyncError.SERVER -> getString(R.string.error_servidor_generico) + if (r.detail.isNotEmpty()) ": ${r.detail}" else ""
    }

    private fun fail(message: String) {
        tvResult.text = message
    }
}

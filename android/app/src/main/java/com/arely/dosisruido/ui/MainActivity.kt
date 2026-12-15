package com.arely.dosisruido.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.arely.dosisruido.BuildConfig
import com.arely.dosisruido.R
import com.arely.dosisruido.alarm.AlarmPlan
import com.arely.dosisruido.alarm.Alarma
import com.arely.dosisruido.calibration.CalibrationRunner
import com.arely.dosisruido.domain.AlertTracker
import com.arely.dosisruido.domain.LEVEL_FLOOR_DBA
import com.arely.dosisruido.domain.Status
import com.arely.dosisruido.service.AlertNotifier
import com.arely.dosisruido.service.MeasurementBus
import com.arely.dosisruido.service.MeasurementService

class MainActivity : AppCompatActivity() {

    private lateinit var tvLevel: TextView
    private lateinit var tvDose: TextView
    private lateinit var tvRange: TextView
    private lateinit var tvRemaining: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvAlert: TextView
    private lateinit var btn: Button
    private var running = false

    private val listener = MeasurementBus.Listener { render(it) }

    private var pendingSimulatedDba: Double? = null

    private lateinit var btnTestAlert: Button
    private lateinit var tvAlarm: TextView
    private lateinit var btnAck: Button

    /** Prueba de alertas en curso: 0 = ninguna, 1 = suena la del 50 %, 2 = suena la del 100 %. */
    private var testStage = 0

    // Mientras suena la alarma se ve «Entendido»: sirve igual si las notificaciones están bloqueadas.
    private val alarmListener = Alarma.Listener { s ->
        val visibility = if (s.active) View.VISIBLE else View.GONE
        tvAlarm.visibility = visibility
        btnAck.visibility = visibility
        if (!s.active && testStage == 2) {
            testStage = 0
            btnTestAlert.setText(R.string.probar_alerta)
            btnTestAlert.isEnabled = true
        }
    }
    private val handler = Handler(Looper.getMainLooper())

    // La prueba de alertas corre igual si la persona niega las notificaciones: la vibración y el sonido no dependen de ellas.
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { testAlerts() }

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // Solo el micrófono es imprescindible. Si la persona niega las notificaciones se mide igual: los avisos
        // siguen vibrando y sonando (ver AlertNotifier), solo faltan los textos en la barra.
        // Se consulta el permiso y no el resultado: si el micrófono ya estaba concedido, no viene en el mapa.
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startMeasuring(pendingSimulatedDba)
        else tvStatus.text = getString(R.string.error_permiso_microfono)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        // Con targetSdk 36 la app se dibuja de borde a borde: se deja espacio para barra de estado y de navegación.
        val root = findViewById<View>(R.id.root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        tvLevel = findViewById(R.id.tvLevel)
        tvDose = findViewById(R.id.tvDose)
        tvRange = findViewById(R.id.tvRange)
        tvRemaining = findViewById(R.id.tvRemaining)
        tvStatus = findViewById(R.id.tvStatus)
        tvAlert = findViewById(R.id.tvAlert)
        btn = findViewById(R.id.btnToggle)
        btn.setOnClickListener { if (running) stopMeasuring() else requestAndStart() }
        if (BuildConfig.DEBUG) {
            // Solo versión de depuración: pulsación larga = medir un tono de 112 dB(A) en vez del micrófono
            // (llega al 50 % a los ~28 s y al 100 % a los ~56 s), para probar los avisos sin ruido real.
            btn.setOnLongClickListener {
                if (!running) requestAndStart(simulatedDba = DEBUG_SIMULATED_DBA)
                true
            }
        }
        findViewById<Button>(R.id.btnHistory).setOnClickListener { startActivity(Intent(this, HistoryActivity::class.java)) }
        findViewById<Button>(R.id.btnAccount).setOnClickListener { startActivity(Intent(this, AccountActivity::class.java)) }
        findViewById<Button>(R.id.btnPrecision).setOnClickListener { startActivity(Intent(this, PrecisionActivity::class.java)) }
        tvAlarm = findViewById(R.id.tvAlarm)
        btnAck = findViewById(R.id.btnAck)
        btnAck.setOnClickListener { Alarma.silenciar(this) }
        Alarma.devolverVolumenPendiente(this)
        btnTestAlert = findViewById(R.id.btnTestAlert)
        btnTestAlert.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else testAlerts()
        }
    }

    /**
     * Demostración en vivo: lanza la alerta real del 50 % (alarma de ~5 s) y, cuando termina, la del 100 % (sigue
     * hasta tocar «Entendido», máximo 30 s), con el mismo sonido, vibración y notificación que en una jornada. Solo
     * llama al avisador: no toca la sesión, la dosis, la base de datos ni el servidor, así que no suma dosis ni deja
     * nada en el historial. Si hay una jornada midiendo, la alarma también pausa esos segundos de medición.
     */
    private fun testAlerts() {
        if (testStage != 0) return
        val notifier = AlertNotifier(this).also { it.ensureChannels() }
        testStage = 1
        btnTestAlert.isEnabled = false
        btnTestAlert.setText(R.string.probar_alerta_mitad)
        notifier.alert(50.0)
        handler.postDelayed({
            testStage = 2
            btnTestAlert.setText(R.string.probar_alerta_limite)
            notifier.alert(100.0)
        }, AlarmPlan.HALF_MS + TEST_ALERT_PAUSE_MS)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        if (!running) CalibrationRunner.refreshIfRegisteredAndStale(this) // el perfil nuevo se aplica en la siguiente jornada
        MeasurementBus.addListener(listener)
        Alarma.addListener(alarmListener)
    }

    override fun onStop() {
        MeasurementBus.removeListener(listener)
        Alarma.removeListener(alarmListener)
        super.onStop()
    }

    private fun requestAndStart(simulatedDba: Double? = null) {
        pendingSimulatedDba = simulatedDba
        val needed = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) startMeasuring(simulatedDba) else permissions.launch(missing.toTypedArray())
    }

    private fun startMeasuring(simulatedDba: Double? = null) {
        val intent = MeasurementService.intent(this, MeasurementService.ACTION_START)
        if (BuildConfig.DEBUG && simulatedDba != null) intent.putExtra(MeasurementService.EXTRA_SIMULATED_DBA, simulatedDba)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopMeasuring() {
        startService(MeasurementService.intent(this, MeasurementService.ACTION_STOP))
    }

    private fun render(state: MeasurementBus.State) {
        running = state.running
        btn.setText(if (running) R.string.detener else R.string.iniciar)
        state.error?.let { tvStatus.text = it }

        val u = state.update
        if (u == null) {
            tvLevel.text = getString(R.string.sin_dato)
            tvDose.text = getString(R.string.sin_dato)
            tvRange.text = ""
            tvRemaining.text = ""
            tvAlert.text = ""
            if (state.error == null) tvStatus.text = getString(if (running) R.string.esperando_primer_bloque else R.string.listo)
            return
        }

        // Por debajo del piso de ruido del micrófono del teléfono el número no significa nada (puede salir negativo).
        tvLevel.text = if (u.levelDba < LEVEL_FLOOR_DBA) getString(R.string.nivel_bajo_fmt, LEVEL_FLOOR_DBA.toInt())
        else getString(R.string.nivel_fmt, u.levelDba)
        tvDose.text = getString(R.string.dosis_fmt, u.result.dosePct)
        tvRange.text = getString(R.string.rango_fmt, u.result.dosePctLow, u.result.dosePctHigh)
        tvRemaining.text = if (u.result.dosePct >= 100) getString(R.string.limite_alcanzado) else formatHours(u.remainingHoursAtLevel)

        val parts = mutableListOf<String>()
        if (state.paused) parts += getString(R.string.medicion_pausada)
        parts += if (u.calibrated) getString(R.string.calibrado_fmt, u.uncertaintyDb) else getString(R.string.sin_calibrar)
        if (u.result.status == Status.INSUFFICIENT_DATA) parts += getString(R.string.datos_insuficientes)
        if (u.clipped) parts += getString(R.string.audio_saturado)
        if (u.inPocket) parts += getString(R.string.en_bolsillo)
        if (!state.pocketDetectable) parts += getString(R.string.sin_sensor_proximidad)
        parts += getString(R.string.fuente_fmt, Fmt.source(this, state.sourceName))
        tvStatus.text = parts.joinToString(" · ")

        // El aviso con vibración y sonido lo da el servicio (también con la pantalla apagada); aquí solo
        // se muestra el estado: si la pantalla se abre después de la alerta, el aviso sigue visible.
        val reached = AlertTracker.highestReached(u.result.dosePct)
        tvAlert.text = if (reached == null) "" else getString(R.string.alerta_fmt, reached.toInt())
    }

    private fun formatHours(h: Double): String {
        if (h > 24) return getString(R.string.restante_mas_de_un_dia)
        val totalMin = (h * 60).toInt()
        return getString(R.string.restante_fmt, totalMin / 60, totalMin % 60)
    }

    private companion object {
        const val DEBUG_SIMULATED_DBA = 112.0

        /** Silencio entre el fin de la alarma del 50 % y el comienzo de la del 100 % en la prueba. */
        const val TEST_ALERT_PAUSE_MS = 1_500L
    }
}

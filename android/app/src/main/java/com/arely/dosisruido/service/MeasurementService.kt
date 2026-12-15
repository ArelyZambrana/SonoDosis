package com.arely.dosisruido.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.arely.dosisruido.R
import com.arely.dosisruido.alarm.Alarma
import com.arely.dosisruido.BuildConfig
import com.arely.dosisruido.calibration.PrefsProfileStore
import com.arely.dosisruido.capture.AudioCapture
import com.arely.dosisruido.capture.Capture
import com.arely.dosisruido.capture.SimulatedCapture
import com.arely.dosisruido.data.AlertaEntity
import com.arely.dosisruido.data.AppDatabase
import com.arely.dosisruido.data.alertasNuevas
import com.arely.dosisruido.data.toEntity
import com.arely.dosisruido.domain.MeasurementSession
import com.arely.dosisruido.domain.NOMINAL_FULL_SCALE_SPL_DB
import com.arely.dosisruido.domain.TimelineRecorder
import com.arely.dosisruido.domain.Update
import com.arely.dosisruido.dsp.LevelMeter
import com.arely.dosisruido.net.SyncRunner
import com.arely.dosisruido.sensors.PocketSensors
import com.arely.dosisruido.ui.MainActivity
import java.util.UUID

/**
 * Servicio en primer plano con tipo `microphone`: Android restringe el micrófono en segundo plano,
 * así que la medición de una jornada solo es posible con la notificación visible.
 */
class MeasurementService : Service() {

    private var capture: Capture? = null
    private var notifier: AlertNotifier? = null

    /** Solo en la versión de depuración: la fuente es un tono generado, no se guarda ni se envía nada. */
    private var simulated = false
    private var session: MeasurementSession? = null
    private var timeline: TimelineRecorder? = null
    private var timelineSavedFrom = 0 // primer minuto que aún hay que (re)escribir
    private var meter: LevelMeter? = null
    private var lastNotifiedSecond = 0L
    private var seconds = 0L
    private var lastUpdate: Update? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pocket: PocketSensors? = null
    private var jornadaUuid = ""
    private var startMs = 0L
    private var source = "-"

    /** Alertas de esta jornada (entidad Alerta). Se escriben junto con la jornada, así no quedan alertas sueltas. */
    @Volatile private var alertas: List<AlertaEntity> = emptyList()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopMeasuring()
            else -> startMeasuring(intent)
        }
        return START_NOT_STICKY // no reiniciar solo: reiniciar sin que el usuario lo sepa abriría el micrófono
    }

    private fun startMeasuring(intent: Intent?) {
        if (capture != null) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            MeasurementBus.publish(MeasurementBus.State(error = getString(R.string.error_permiso_microfono)))
            stopSelf()
            return
        }
        ensureChannel()
        notifier = AlertNotifier(this).also { it.ensureChannels() }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(getString(R.string.notif_midiendo)), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)

        // Con el perfil descargado para este modelo, la sesión se calibra (informe, RF02); sin perfil queda
        // "sin calibrar" y con la incertidumbre supuesta. El perfil se fija al empezar: no cambia a mitad de jornada.
        val profile = PrefsProfileStore(this).profile
        val s = if (profile != null) MeasurementSession(mic = profile.toMicProfile(), calibrated = true)
        else MeasurementSession(calibrated = false)
        val simulatedDba = if (BuildConfig.DEBUG) intent?.getDoubleExtra(EXTRA_SIMULATED_DBA, Double.NaN) else null
        simulated = simulatedDba != null && !simulatedDba.isNaN()
        val cap: Capture = if (simulated) {
            SimulatedCapture(simulatedDba!!, NOMINAL_FULL_SCALE_SPL_DB) { buf, n -> handleSamples(buf, n) }
        } else {
            AudioCapture(
                context = this,
                onSamples = { buf, n -> handleSamples(buf, n) },
                // Puede llamarse desde el hilo de captura: se pasa al principal para detener sin unirse a sí mismo.
                onError = { msg -> mainHandler.post { stopMeasuring(error = msg) } },
            )
        }
        val sensors = PocketSensors(this).also { it.start() }
        pocket = sensors
        session = s
        timeline = TimelineRecorder()
        timelineSavedFrom = 0
        meter = LevelMeter(cap.sampleRate)
        seconds = 0
        lastUpdate = null
        lastNotifiedSecond = 0
        jornadaUuid = UUID.randomUUID().toString()
        startMs = System.currentTimeMillis()
        alertas = emptyList()
        capture = cap
        // Jornadas que quedaron abiertas por un cierre brusco de la app: se cierran con su último guardado.
        val dao = AppDatabase.get(this).jornadas()
        AppDatabase.io.execute { dao.cerrarAbiertas() }
        if (cap.start()) {
            if (simulated) Log.w(TAG, "Fuente SIMULADA: tono de ${simulatedDba} dB(A); la jornada no se guarda.")
            source = cap.sourceName
            MeasurementBus.publish(
                MeasurementBus.State(running = true, sourceName = cap.sourceName, pocketDetectable = sensors.detector.canDetect),
            )
        }
        // Si no arrancó, AudioCapture ya avisó por onError y stopMeasuring cierra el servicio con el mensaje.
    }

    // Se ejecuta en el hilo de captura.
    private fun handleSamples(buf: ShortArray, n: Int) {
        val m = meter ?: return
        val s = session ?: return
        val detector = pocket?.detector
        for (block in m.push(buf, n)) {
            seconds++
            // Mientras suena la alarma (y un instante después, por el eco) el micrófono oye al propio teléfono:
            // ese bloque se descarta. No se suma a la dosis, al nivel ni al detalle por minuto; la jornada sigue
            // abierta y la pantalla muestra "medición en pausa". Es lo mismo que pausar, solo que sin parar el micrófono.
            if (Alarma.bloqueContaminado()) {
                MeasurementBus.publish(
                    MeasurementBus.State(
                        running = true,
                        update = lastUpdate,
                        sourceName = capture?.sourceName ?: "-",
                        pocketDetectable = detector?.canDetect ?: false,
                        paused = true,
                    ),
                )
                continue
            }
            val inPocket = detector?.inPocket(SystemClock.elapsedRealtime()) ?: false
            val update = s.onBlock(block, inPocket)
            lastUpdate = update
            timeline?.add(update.levelDba, inPocket, update.result.dosePct)
            MeasurementBus.publish(
                MeasurementBus.State(
                    running = true,
                    update = update,
                    sourceName = capture?.sourceName ?: "-",
                    pocketDetectable = detector?.canDetect ?: false,
                ),
            )
            if (seconds - lastNotifiedSecond >= 10) {
                lastNotifiedSecond = seconds
                notify(getString(R.string.notif_dosis, update.result.dosePct))
            }
            // Guardado periódico: si la app muere a mitad de jornada, lo medido hasta ahí no se pierde.
            if (seconds % CHECKPOINT_S == 0L) save(s, closed = false)
            // Aviso al cruzar el 50 % y el 100 % (RF05). Si un bloque muy ruidoso cruza ambos a la vez,
            // se avisa solo del más alto: dos avisos seguidos no aportan nada.
            update.newAlerts.maxOrNull()?.let { notifier?.alert(it) }
            if (update.newAlerts.isNotEmpty()) {
                alertas = alertas + alertasNuevas(jornadaUuid, System.currentTimeMillis(), update.newAlerts)
            }
        }
    }

    /** Escribe el estado de la jornada en el historial (en el hilo de la base, no en el actual). */
    private fun save(s: MeasurementSession, closed: Boolean) {
        if (simulated) return // una prueba con tono generado no es una jornada real
        val entity = s.toEntity(jornadaUuid, startMs, System.currentTimeMillis(), closed, source)
        // Detalle por minuto (solo local). Se escribe desde el último minuto guardado: ese se reescribe porque
        // pudo seguir llenándose; así cada guardado cuesta unas pocas filas aunque la jornada dure 8 horas.
        val points = timeline?.pointsSince(timelineSavedFrom).orEmpty()
        points.lastOrNull()?.let { timelineSavedFrom = it.minute }
        val puntos = points.map { it.toEntity(jornadaUuid) }
        val alertasJornada = alertas
        val db = AppDatabase.get(this)
        val dao = db.jornadas()
        val app = applicationContext
        AppDatabase.io.execute {
            dao.guardar(entity)
            if (puntos.isNotEmpty()) db.puntos().guardar(puntos)
            if (alertasJornada.isNotEmpty()) db.alertas().guardar(alertasJornada)
            // Al terminar la jornada se intenta enviar (solo si la persona se registró). Va después de
            // guardar, para que la jornada recién cerrada ya esté en la lista de pendientes.
            if (closed) SyncRunner.syncIfRegistered(app)
        }
    }

    private fun stopMeasuring(error: String? = null) {
        capture?.stop() // espera al hilo de captura: después ya nadie toca `session`
        capture = null
        session?.let { if (it.summary().seconds >= MIN_SAVED_S) save(it, closed = true) }
        pocket?.stop()
        pocket = null
        session = null
        timeline = null
        meter = null
        // Con error, se conserva el mensaje para que la pantalla lo muestre en vez de "Listo para medir".
        MeasurementBus.publish(MeasurementBus.State(running = false, error = error))
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        capture?.stop()
        capture = null
        session?.let { if (it.summary().seconds >= MIN_SAVED_S) save(it, closed = true) }
        session = null
        pocket?.stop()
        pocket = null
        super.onDestroy()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, getString(R.string.canal_nombre), NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sonodosis)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    private fun notify(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(text))
    }

    companion object {
        const val ACTION_START = "com.arely.dosisruido.START"
        const val ACTION_STOP = "com.arely.dosisruido.STOP"

        /** Solo depuración (se ignora en la versión final): nivel dB(A) de un tono generado en vez del micrófono. */
        const val EXTRA_SIMULATED_DBA = "com.arely.dosisruido.SIMULATED_DBA"
        private const val TAG = "MeasurementService"
        private const val CHANNEL_ID = "medicion"
        private const val NOTIFICATION_ID = 1
        private const val CHECKPOINT_S = 30L

        /** Las pruebas de segundos (tocar "iniciar" y "terminar") no ensucian el historial. */
        private const val MIN_SAVED_S = 30.0

        fun intent(context: Context, action: String) = Intent(context, MeasurementService::class.java).setAction(action)
    }
}

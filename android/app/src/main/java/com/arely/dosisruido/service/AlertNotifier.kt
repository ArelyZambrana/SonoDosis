package com.arely.dosisruido.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.arely.dosisruido.R
import com.arely.dosisruido.alarm.Alarma
import com.arely.dosisruido.alarm.AlarmReceiver
import com.arely.dosisruido.ui.MainActivity

/**
 * Avisos de dosis al 50 % y al 100 % (informe, RF05): alarma (sonido + vibración, ver [Alarma]) y notificación
 * arriba de la pantalla con su recomendación y el botón «Entendido».
 *
 * El sonido y la vibración los da la app, por el canal de alarma de Android, no el canal de notificación: así
 * suenan con el teléfono en el bolsillo, en silencio o en vibración, y aunque la persona haya negado el permiso de
 * notificaciones. Por eso los canales de notificación no llevan sonido ni vibración propios (sonaría doble).
 * No se salta el "No molestar": eso lo decide la persona en el sistema.
 *
 * Un aviso no es una medición certificada: el texto lo dice ("estimación").
 */
class AlertNotifier(context: Context) {

    private val app = context.applicationContext
    private val nm = app.getSystemService(NotificationManager::class.java)

    fun ensureChannels() {
        // Los canales anteriores tenían sonido propio y Android no deja cambiarlo: se reemplazan por otros con ID nuevo.
        nm.deleteNotificationChannel(OLD_CHANNEL_HALF)
        nm.deleteNotificationChannel(OLD_CHANNEL_LIMIT)
        createChannel(CHANNEL_HALF, R.string.canal_alerta_mitad)
        createChannel(CHANNEL_LIMIT, R.string.canal_alerta_limite)
    }

    private fun createChannel(id: String, name: Int) {
        if (nm.getNotificationChannel(id) != null) return // el usuario puede haberlo personalizado: no se pisa
        val channel = NotificationChannel(id, app.getString(name), NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(false) // la vibración la da la alarma (ver arriba)
            setSound(null, null) // el sonido lo da la alarma (ver arriba)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    /** Avisa que la dosis alcanzó `thresholdPct` (50 o 100). Puede llamarse desde cualquier hilo. */
    fun alert(thresholdPct: Double) {
        val isLimit = thresholdPct >= 100.0
        Alarma.lanzar(app, thresholdPct)
        val channelId = if (isLimit) CHANNEL_LIMIT else CHANNEL_HALF
        if (canNotify(channelId)) nm.notify(if (isLimit) ID_LIMIT else ID_HALF, buildNotification(channelId, isLimit))
    }

    private fun canNotify(channelId: String): Boolean {
        if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) return false
        val importance = nm.getNotificationChannel(channelId)?.importance ?: NotificationManager.IMPORTANCE_DEFAULT
        return importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun buildNotification(channelId: String, isLimit: Boolean): android.app.Notification {
        val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        // «Entendido» y descartar la notificación hacen lo mismo: callar la alarma.
        val dismiss = PendingIntent.getBroadcast(
            app, 0, Intent(app, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_DISMISS), PendingIntent.FLAG_IMMUTABLE,
        )
        val title = app.getString(if (isLimit) R.string.alerta_limite_titulo else R.string.alerta_mitad_titulo)
        val text = app.getString(if (isLimit) R.string.alerta_limite_texto else R.string.alerta_mitad_texto)
        return NotificationCompat.Builder(app, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH) // aparece arriba de la pantalla (y en Android 8+ lo fija el canal)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setDeleteIntent(dismiss)
            .addAction(0, app.getString(R.string.alarma_entendido), dismiss)
            .build()
    }

    companion object {
        // ID nuevos: los canales con sonido propio (alerta_mitad, alerta_limite) ya no se pueden modificar.
        private const val CHANNEL_HALF = "alerta_mitad_v2"
        private const val CHANNEL_LIMIT = "alerta_limite_v2"
        private const val OLD_CHANNEL_HALF = "alerta_mitad"
        private const val OLD_CHANNEL_LIMIT = "alerta_limite"
        const val ID_HALF = 2
        const val ID_LIMIT = 3
    }
}

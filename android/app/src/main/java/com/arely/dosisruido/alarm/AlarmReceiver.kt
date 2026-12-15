package com.arely.dosisruido.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** El botón «Entendido» de la notificación (o descartarla): calla la alarma y quita los avisos. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DISMISS) return
        Alarma.silenciar(context)
    }

    companion object {
        const val ACTION_DISMISS = "com.arely.dosisruido.ALARM_DISMISS"
    }
}

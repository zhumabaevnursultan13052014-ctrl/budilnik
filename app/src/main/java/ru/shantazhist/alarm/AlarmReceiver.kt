package ru.shantazhist.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Prefs.daily(context)) {
            Scheduler.schedule(context)
        } else {
            Prefs.setEnabled(context, false)
            Prefs.setNext(context, 0L)
        }
        AlarmService.start(context, false)
    }
}

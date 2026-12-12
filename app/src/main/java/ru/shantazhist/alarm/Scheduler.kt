package ru.shantazhist.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.util.Calendar

/** Ставит системный будильник (AlarmManager.setAlarmClock): срабатывает точно и при заблокированном экране. */
object Scheduler {
    private const val ACTION_FIRE = "ru.shantazhist.alarm.FIRE"

    fun nextTrigger(h: Int, m: Int): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, h)
        cal.set(Calendar.MINUTE, m)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        if (cal.timeInMillis <= System.currentTimeMillis() + 1000L) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    private fun firePi(c: Context): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java).setAction(ACTION_FIRE)
        return PendingIntent.getBroadcast(
            c, 1, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun showPi(c: Context): PendingIntent {
        val i = Intent(c, MainActivity::class.java)
        return PendingIntent.getActivity(
            c, 2, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun schedule(c: Context) {
        val trigger = nextTrigger(Prefs.hour(c), Prefs.minute(c))
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setAlarmClock(AlarmManager.AlarmClockInfo(trigger, showPi(c)), firePi(c))
        Prefs.setNext(c, trigger)
        Prefs.setEnabled(c, true)
    }

    fun cancel(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(firePi(c))
        Prefs.setNext(c, 0L)
        Prefs.setEnabled(c, false)
    }
}

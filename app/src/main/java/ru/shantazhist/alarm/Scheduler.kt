package ru.shantazhist.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.util.Calendar

/** Ставит системный будильник (AlarmManager.setAlarmClock): срабатывает точно и при заблокированном экране. */
object Scheduler {
    private const val ACTION_FIRE = "ru.shantazhist.alarm.FIRE"

    /** Ближайшее время звонка в один из выбранных дней (биты: 0 = понедельник ... 6 = воскресенье). */
    fun nextTrigger(h: Int, m: Int, days: Int): Long {
        val mask = if (days and 127 == 0) 127 else days
        val now = System.currentTimeMillis()
        for (add in 0..7) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, add)
            cal.set(Calendar.HOUR_OF_DAY, h)
            cal.set(Calendar.MINUTE, m)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            val bit = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
            if ((mask shr bit) and 1 == 1 && cal.timeInMillis > now + 1000L) {
                return cal.timeInMillis
            }
        }
        return now + 24L * 3600L * 1000L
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

    fun schedule(c: Context): Boolean {
        val trigger = nextTrigger(Prefs.hour(c), Prefs.minute(c), Prefs.days(c))
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(trigger, showPi(c)), firePi(c))
            Prefs.setNext(c, trigger)
            Prefs.setEnabled(c, true)
            true
        } catch (e: Exception) {
            Prefs.setNext(c, 0L)
            Prefs.setEnabled(c, false)
            false
        }
    }

    fun cancel(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(firePi(c))
        Prefs.setNext(c, 0L)
        Prefs.setEnabled(c, false)
    }
}

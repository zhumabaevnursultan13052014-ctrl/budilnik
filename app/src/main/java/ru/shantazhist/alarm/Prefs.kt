package ru.shantazhist.alarm

import android.content.Context
import android.content.SharedPreferences

/** Все настройки и текущее состояние звонка хранятся здесь. */
object Prefs {
    private fun sp(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("blackmail", Context.MODE_PRIVATE)

    fun hour(c: Context): Int = sp(c).getInt("hour", 7)
    fun minute(c: Context): Int = sp(c).getInt("minute", 0)
    fun setTime(c: Context, h: Int, m: Int) {
        sp(c).edit().putInt("hour", h).putInt("minute", m).apply()
    }

    fun enabled(c: Context): Boolean = sp(c).getBoolean("enabled", false)
    fun setEnabled(c: Context, v: Boolean) {
        sp(c).edit().putBoolean("enabled", v).apply()
    }

    fun daily(c: Context): Boolean = sp(c).getBoolean("daily", true)
    fun setDaily(c: Context, v: Boolean) {
        sp(c).edit().putBoolean("daily", v).apply()
    }

    /** Дни недели как биты: 0 = понедельник ... 6 = воскресенье. По умолчанию все дни. */
    fun days(c: Context): Int = sp(c).getInt("days", 127)
    fun setDays(c: Context, v: Int) {
        sp(c).edit().putInt("days", v).apply()
    }

    fun melody(c: Context): Int = sp(c).getInt("melody", 0)
    fun setMelody(c: Context, v: Int) {
        sp(c).edit().putInt("melody", v).apply()
    }

    fun volume(c: Context): Int = sp(c).getInt("volume", 80)
    fun setVolume(c: Context, v: Int) {
        sp(c).edit().putInt("volume", v).apply()
    }

    fun next(c: Context): Long = sp(c).getLong("next", 0L)
    fun setNext(c: Context, v: Long) {
        sp(c).edit().putLong("next", v).apply()
    }

    // Состояние текущего звонка
    fun ringing(c: Context): Boolean = sp(c).getBoolean("ringing", false)
    fun ringStart(c: Context): Long = sp(c).getLong("ringStart", 0L)
    fun taskId(c: Context): String = sp(c).getString("task", "") ?: ""
    fun swaps(c: Context): Int = sp(c).getInt("swaps", 0)
    fun test(c: Context): Boolean = sp(c).getBoolean("test", false)
    fun lastTask(c: Context): String? = sp(c).getString("last", null)

    fun setTest(c: Context, v: Boolean) {
        sp(c).edit().putBoolean("test", v).apply()
    }

    fun startRing(c: Context, at: Long, taskId: String) {
        sp(c).edit()
            .putBoolean("ringing", true)
            .putLong("ringStart", at)
            .putString("task", taskId)
            .putInt("swaps", 0)
            .apply()
    }

    fun setTask(c: Context, taskId: String, swaps: Int) {
        sp(c).edit().putString("task", taskId).putInt("swaps", swaps).apply()
    }

    fun endRing(c: Context) {
        val t = taskId(c)
        sp(c).edit().putBoolean("ringing", false).putString("last", t).apply()
    }
}

package ru.shantazhist.alarm

object Util {
    fun dur(sec: Int): String =
        if (sec >= 60) "${sec / 60} мин ${sec % 60} с" else "$sec с"

    fun time(h: Int, m: Int): String = String.format("%02d:%02d", h, m)
}

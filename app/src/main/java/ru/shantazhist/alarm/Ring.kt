package ru.shantazhist.alarm

import android.content.Context

object Ring {
    /**
     * Завершает текущий звонок: пишет запись в историю и сбрасывает состояние.
     * result: "done" (выполнено), "emergency" (экстренное отключение), "timeout" (без ответа).
     * Возвращает, сколько секунд звонил будильник. Повторный вызов ничего не делает.
     */
    fun finish(c: Context, result: String): Int {
        if (!Prefs.ringing(c)) return 0
        val start = Prefs.ringStart(c)
        val sec = ((System.currentTimeMillis() - start) / 1000).toInt().coerceAtLeast(0)
        HistoryStore.add(
            c,
            HistoryEntry(start, Prefs.taskId(c), result, sec, Prefs.swaps(c), Prefs.test(c))
        )
        Prefs.endRing(c)
        return sec
    }
}

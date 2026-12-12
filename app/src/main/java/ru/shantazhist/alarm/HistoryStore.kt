package ru.shantazhist.alarm

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class HistoryEntry(
    val at: Long,
    val taskId: String,
    val result: String,
    val seconds: Int,
    val swaps: Int,
    val test: Boolean
)

/** История звонков: последние 60 записей в SharedPreferences. */
object HistoryStore {
    private const val KEY = "history"

    private fun raw(c: Context): String =
        c.applicationContext.getSharedPreferences("blackmail", Context.MODE_PRIVATE)
            .getString(KEY, "[]") ?: "[]"

    fun load(c: Context): List<HistoryEntry> {
        val out = ArrayList<HistoryEntry>()
        try {
            val arr = JSONArray(raw(c))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    HistoryEntry(
                        o.getLong("at"),
                        o.getString("task"),
                        o.getString("result"),
                        o.getInt("sec"),
                        o.getInt("swaps"),
                        o.optBoolean("test", false)
                    )
                )
            }
        } catch (e: Exception) {
            // повреждённая запись истории не должна ломать приложение
        }
        return out
    }

    private fun save(c: Context, list: List<HistoryEntry>) {
        val arr = JSONArray()
        for (e in list) {
            val o = JSONObject()
            o.put("at", e.at)
            o.put("task", e.taskId)
            o.put("result", e.result)
            o.put("sec", e.seconds)
            o.put("swaps", e.swaps)
            o.put("test", e.test)
            arr.put(o)
        }
        c.applicationContext.getSharedPreferences("blackmail", Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    fun add(c: Context, e: HistoryEntry) {
        val list = load(c).toMutableList()
        list.add(e)
        save(c, list.takeLast(60))
    }

    fun clear(c: Context) {
        save(c, emptyList())
    }
}

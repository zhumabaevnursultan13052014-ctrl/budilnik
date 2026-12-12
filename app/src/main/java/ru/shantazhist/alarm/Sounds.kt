package ru.shantazhist.alarm

data class Melody(val name: String, val resId: Int)

object Sounds {
    val all: List<Melody> = listOf(
        Melody("Тихий рассвет", R.raw.dawn),
        Melody("Солнечные блики", R.raw.sparkle),
        Melody("Утренний бриз", R.raw.breeze),
        Melody("Колокольчики", R.raw.bells),
        Melody("Настойчивый сигнал", R.raw.urgent)
    )

    fun get(index: Int): Melody = all[index.coerceIn(0, all.size - 1)]
}

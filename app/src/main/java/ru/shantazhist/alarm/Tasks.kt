package ru.shantazhist.alarm

/**
 * Задание на утро. strong: названия, которые считаются попаданием уже при средней уверенности.
 * weak: общие названия, которые принимаются только при высокой уверенности.
 * Названия берутся из стандартной модели ML Kit Image Labeling (английские, в нижнем регистре).
 * Если на тесте окажется, что модель называет предмет иначе, достаточно дописать название сюда:
 * приложение при ошибке показывает, что именно увидела модель.
 */
data class TaskDef(
    val id: String,
    val title: String,
    val hint: String,
    val strong: Set<String>,
    val weak: Set<String>
)

object Tasks {
    private fun t(
        id: String,
        title: String,
        hint: String,
        strong: List<String>,
        weak: List<String>
    ): TaskDef = TaskDef(
        id, title, hint,
        strong.map { it.lowercase() }.toSet(),
        weak.map { it.lowercase() }.toSet()
    )

    val all: List<TaskDef> = listOf(
        t(
            "book", "Книга", "Любая книга: закрытая или раскрытая, с любой стороны",
            listOf("book", "publication", "novel", "textbook", "paperback", "comics", "bookcase"),
            listOf("paper", "text", "magazine", "shelf")
        ),
        t(
            "desk", "Стол", "Письменный, обеденный или журнальный стол целиком или его часть",
            listOf("desk", "table", "writing desk", "coffee table", "computer desk", "dining table", "kitchen & dining room table"),
            listOf("furniture", "wood")
        ),
        t(
            "chair", "Стул", "Стул, табуретка или кресло, можно сбоку или сверху",
            listOf("chair", "office chair", "stool", "armchair", "seat", "folding chair", "windsor chair"),
            listOf("furniture")
        ),
        t(
            "wardrobe", "Шкаф", "Шкаф, комод или полка с дверцами или ящиками",
            listOf("wardrobe", "closet", "cupboard", "cabinetry", "cabinet", "dresser", "drawer", "chest of drawers", "shelf", "shelving", "bookcase", "furniture"),
            listOf("wood", "door")
        ),
        t(
            "lamp", "Лампа", "Настольная лампа, торшер, люстра или светильник",
            listOf("lamp", "lampshade", "light fixture", "lighting", "table lamp", "desk lamp", "chandelier", "lantern", "light bulb", "floor lamp"),
            listOf("light", "lighting accessory")
        ),
        t(
            "window", "Окно", "Окно целиком или его часть: стекло, рама, подоконник",
            listOf("window", "window blind", "windowsill", "sash window", "glass", "daylighting"),
            listOf("fixture", "building", "sky")
        ),
        t(
            "curtain", "Штора", "Штора, занавеска или тюль",
            listOf("curtain", "window treatment", "drapery", "window blind", "textile", "linens"),
            listOf("interior design", "home accessories")
        ),
        t(
            "backpack", "Рюкзак", "Рюкзак или сумка, можно лежащая или висящая",
            listOf("backpack", "bag", "luggage and bags", "handbag", "messenger bag", "satchel", "duffel bag", "shoulder bag"),
            listOf("fashion accessory")
        ),
        t(
            "clock", "Часы", "Настенные, настольные или наручные часы",
            listOf("clock", "wall clock", "alarm clock", "watch", "analog watch", "digital clock", "wristwatch", "watch accessory"),
            listOf("gauge", "circle")
        ),
        t(
            "doorhandle", "Дверная ручка", "Ручка двери или шкафа, лучше крупным планом",
            listOf("door handle", "handle", "door", "doorknob", "lock", "hinge", "door furniture"),
            listOf("hardware", "metal", "wood")
        ),
        t(
            "switch", "Выключатель", "Выключатель света или розетка на стене, лучше крупным планом",
            listOf("light switch", "switch", "electrical switch", "electrical supply", "wall plate", "electronic component", "ac power plugs and sockets", "electrical wiring"),
            listOf("technology", "wall")
        )
    )

    fun byId(id: String): TaskDef? = all.firstOrNull { it.id == id }

    fun random(excludeId: String?): TaskDef {
        val pool = all.filter { it.id != excludeId }
        return pool.random()
    }
}

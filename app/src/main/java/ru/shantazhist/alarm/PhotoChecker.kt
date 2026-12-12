package ru.shantazhist.alarm

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabel
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions

/**
 * Проверка фото искусственным интеллектом прямо на телефоне (ML Kit, без интернета).
 *
 * «Мягкая» проверка для разных ракурсов: модель смотрит не только на весь кадр,
 * но и на его части (центр, левая, правая, верхняя и нижняя половины). Предмет засчитывается,
 * если хотя бы в одном из видов модель назвала подходящее слово с достаточной уверенностью.
 */
object PhotoChecker {
    data class Result(val ok: Boolean, val seen: List<String>)

    private const val STRONG_MIN = 0.30f
    private const val WEAK_MIN = 0.70f

    private val labeler by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder().setConfidenceThreshold(0.15f).build()
        )
    }

    fun check(bitmap: Bitmap, task: TaskDef, onDone: (Result) -> Unit) {
        val views = makeViews(bitmap)
        val scores = HashMap<String, Float>()
        var left = views.size
        for (b in views) {
            labeler.process(InputImage.fromBitmap(b, 0)).addOnCompleteListener { t ->
                if (t.isSuccessful) {
                    val labels: List<ImageLabel>? = t.result
                    if (labels != null) {
                        for (l in labels) {
                            val name = l.text.lowercase()
                            val old = scores[name] ?: 0f
                            if (l.confidence > old) scores[name] = l.confidence
                        }
                    }
                }
                left -= 1
                if (left == 0) onDone(evaluate(scores, task))
            }
        }
    }

    private fun evaluate(scores: Map<String, Float>, task: TaskDef): Result {
        var ok = false
        for ((name, conf) in scores) {
            if (name in task.strong && conf >= STRONG_MIN) ok = true
            if (name in task.weak && conf >= WEAK_MIN) ok = true
        }
        val seen = scores.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key + " " + Math.round(it.value * 100f) + "%" }
        return Result(ok, seen)
    }

    private fun makeViews(src: Bitmap): List<Bitmap> {
        val w = src.width
        val h = src.height
        val list = ArrayList<Bitmap>()
        list.add(src)

        fun crop(x: Float, y: Float, cw: Float, ch: Float) {
            val xi = (w * x).toInt().coerceIn(0, w - 1)
            val yi = (h * y).toInt().coerceIn(0, h - 1)
            val wi = minOf(maxOf(1, (w * cw).toInt()), w - xi)
            val hi = minOf(maxOf(1, (h * ch).toInt()), h - yi)
            list.add(Bitmap.createBitmap(src, xi, yi, wi, hi))
        }

        crop(0.2f, 0.2f, 0.6f, 0.6f)
        crop(0f, 0f, 0.6f, 1f)
        crop(0.4f, 0f, 0.6f, 1f)
        crop(0f, 0f, 1f, 0.6f)
        crop(0f, 0.4f, 1f, 0.6f)
        return list
    }
}

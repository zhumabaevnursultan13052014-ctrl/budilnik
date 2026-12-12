package ru.shantazhist.alarm

import android.Manifest
import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat

/** Экран звонка: показывает задание, встроенную камеру, смену задания и экстренное отключение. */
class AlarmActivity : AppCompatActivity() {

    private lateinit var alarmRoot: FrameLayout
    private lateinit var contentScroll: View
    private lateinit var ringTimeText: TextView
    private lateinit var taskTitle: TextView
    private lateinit var taskHint: TextView
    private lateinit var statusText: TextView
    private lateinit var shootBtn: Button
    private lateinit var swapBtn: Button
    private lateinit var emergencyBtn: Button
    private lateinit var emergencyProgress: ProgressBar
    private lateinit var emergencyHint: TextView
    private lateinit var cameraPanel: View
    private lateinit var previewView: PreviewView
    private lateinit var cameraHint: TextView
    private lateinit var captureBtn: Button
    private lateinit var cameraCancelBtn: Button
    private lateinit var successPanel: View
    private lateinit var successTime: TextView
    private lateinit var closeBtn: Button

    private val handler = Handler(Looper.getMainLooper())
    private var imageCapture: ImageCapture? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var busy = false
    private var holdStart = 0L
    private var pulse: ValueAnimator? = null

    private val holdMs = 8000L

    private val tick = object : Runnable {
        override fun run() {
            val sec = ((System.currentTimeMillis() - Prefs.ringStart(this@AlarmActivity)) / 1000).toInt()
            ringTimeText.text = "Звонит уже " + Util.dur(sec.coerceAtLeast(0))
            handler.postDelayed(this, 1000L)
        }
    }

    private val holdTick = object : Runnable {
        override fun run() {
            val elapsed = SystemClock.uptimeMillis() - holdStart
            emergencyProgress.progress = minOf(100L, elapsed * 100L / holdMs).toInt()
            val left = ((holdMs - elapsed) / 1000L).toInt() + 1
            emergencyHint.text = "Держи ещё $left с"
            if (elapsed >= holdMs) {
                emergencyStop()
            } else {
                handler.postDelayed(this, 50L)
            }
        }
    }

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) openCamera() else openSystemCamera()
        }

    private val systemCamLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
            if (bmp != null) {
                analyze(bmp)
            } else {
                setStatus("Снимок не получен. Попробуй ещё раз.")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupLockscreen()
        setContentView(R.layout.activity_alarm)

        alarmRoot = findViewById(R.id.alarmRoot)
        contentScroll = findViewById(R.id.contentScroll)
        ringTimeText = findViewById(R.id.ringTimeText)
        taskTitle = findViewById(R.id.taskTitle)
        taskHint = findViewById(R.id.taskHint)
        statusText = findViewById(R.id.statusText)
        shootBtn = findViewById(R.id.shootBtn)
        swapBtn = findViewById(R.id.swapBtn)
        emergencyBtn = findViewById(R.id.emergencyBtn)
        emergencyProgress = findViewById(R.id.emergencyProgress)
        emergencyHint = findViewById(R.id.emergencyHint)
        cameraPanel = findViewById(R.id.cameraPanel)
        previewView = findViewById(R.id.previewView)
        cameraHint = findViewById(R.id.cameraHint)
        captureBtn = findViewById(R.id.captureBtn)
        cameraCancelBtn = findViewById(R.id.cameraCancelBtn)
        successPanel = findViewById(R.id.successPanel)
        successTime = findViewById(R.id.successTime)
        closeBtn = findViewById(R.id.closeBtn)

        if (!Prefs.ringing(this)) {
            finish()
            return
        }

        showTask()

        shootBtn.setOnClickListener { onShoot() }
        swapBtn.setOnClickListener { swapTask() }
        captureBtn.setOnClickListener { capture() }
        cameraCancelBtn.setOnClickListener { closeCamera() }
        closeBtn.setOnClickListener { finish() }
        setupEmergency()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Назад закрывает только камеру. Выйти из звонка можно лишь выполнив задание.
                if (cameraPanel.visibility == View.VISIBLE) closeCamera()
            }
        })

        val c1 = ContextCompat.getColor(this, R.color.alarm_deep)
        val c2 = ContextCompat.getColor(this, R.color.alarm_deep_bright)
        val anim = ValueAnimator.ofObject(ArgbEvaluator(), c1, c2)
        anim.duration = 1200L
        anim.repeatMode = ValueAnimator.REVERSE
        anim.repeatCount = ValueAnimator.INFINITE
        anim.addUpdateListener { a -> alarmRoot.setBackgroundColor(a.animatedValue as Int) }
        anim.start()
        pulse = anim
    }

    private fun setupLockscreen() {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onResume() {
        super.onResume()
        if (!Prefs.ringing(this) && successPanel.visibility != View.VISIBLE) {
            finish()
            return
        }
        handler.post(tick)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        pulse?.cancel()
        try {
            cameraProvider?.unbindAll()
        } catch (e: Exception) {
        }
        super.onDestroy()
    }

    private fun showTask() {
        val t = Tasks.byId(Prefs.taskId(this)) ?: Tasks.random(null)
        taskTitle.text = t.title
        taskHint.text = t.hint
        cameraHint.text = "Наведи камеру: " + t.title.lowercase()
    }

    private fun setStatus(text: String) {
        statusText.text = text
    }

    private fun swapTask() {
        if (busy) return
        val next = Tasks.random(Prefs.taskId(this))
        Prefs.setTask(this, next.id, Prefs.swaps(this) + 1)
        showTask()
        setStatus("Задание сменено. Сфотографируй: " + next.title.lowercase())
    }

    private fun onShoot() {
        if (busy) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            openCamera()
        } else {
            permLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun openCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider
                val preview = Preview.Builder().build()
                preview.setSurfaceProvider(previewView.surfaceProvider)
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                imageCapture = capture
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                captureBtn.isEnabled = true
                cameraPanel.visibility = View.VISIBLE
            } catch (e: Exception) {
                openSystemCamera()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun openSystemCamera() {
        setStatus("Камера в приложении недоступна, открываю камеру телефона.")
        try {
            systemCamLauncher.launch(null)
        } catch (e: Exception) {
            setStatus("Не удалось открыть камеру. Разреши камеру в настройках приложения.")
        }
    }

    private fun closeCamera() {
        try {
            cameraProvider?.unbindAll()
        } catch (e: Exception) {
        }
        imageCapture = null
        cameraPanel.visibility = View.GONE
        captureBtn.isEnabled = true
    }

    private fun capture() {
        val cap = imageCapture ?: return
        if (busy) return
        busy = true
        captureBtn.isEnabled = false
        cap.takePicture(
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    var bmp: Bitmap? = null
                    try {
                        val rotation = image.imageInfo.rotationDegrees
                        bmp = prepare(image.toBitmap(), rotation)
                    } catch (e: Exception) {
                        bmp = null
                    } finally {
                        image.close()
                    }
                    closeCamera()
                    if (bmp != null) {
                        analyze(bmp)
                    } else {
                        busy = false
                        setStatus("Не получилось обработать снимок. Попробуй ещё раз.")
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    busy = false
                    captureBtn.isEnabled = true
                    setStatus("Ошибка камеры. Попробуй ещё раз.")
                }
            }
        )
    }

    private fun prepare(raw: Bitmap, rotation: Int): Bitmap {
        val m = Matrix()
        if (rotation != 0) m.postRotate(rotation.toFloat())
        val longSide = maxOf(raw.width, raw.height)
        if (longSide > 1024) {
            val s = 1024f / longSide
            m.postScale(s, s)
        }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
    }

    private fun analyze(bmp: Bitmap) {
        val task = Tasks.byId(Prefs.taskId(this))
        if (task == null) {
            busy = false
            return
        }
        busy = true
        setStatus("Смотрю на фото…")
        PhotoChecker.check(bmp, task) { r ->
            busy = false
            if (r.ok) {
                success()
            } else {
                val seen = if (r.seen.isEmpty()) "ничего узнаваемого" else r.seen.joinToString(", ")
                setStatus(
                    "Не вижу здесь: " + task.title.lowercase() +
                        ". Подойди ближе или сними с другого ракурса, либо смени задание. " +
                        "Модель увидела: " + seen
                )
            }
        }
    }

    private fun success() {
        val sec = Ring.finish(this, "done")
        AlarmService.stop(this)
        handler.removeCallbacks(tick)
        pulse?.cancel()
        alarmRoot.setBackgroundColor(ContextCompat.getColor(this, R.color.bg))
        contentScroll.visibility = View.GONE
        successPanel.visibility = View.VISIBLE
        successTime.text = "Времени на подъём: " + Util.dur(sec)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupEmergency() {
        emergencyBtn.setOnTouchListener { v, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    holdStart = SystemClock.uptimeMillis()
                    handler.post(holdTick)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(holdTick)
                    emergencyProgress.progress = 0
                    emergencyHint.text = "Удерживай кнопку 8 секунд"
                    if (ev.action == MotionEvent.ACTION_UP) v.performClick()
                    true
                }
                else -> false
            }
        }
    }

    private fun emergencyStop() {
        handler.removeCallbacks(holdTick)
        Ring.finish(this, "emergency")
        AlarmService.stop(this)
        finish()
    }
}

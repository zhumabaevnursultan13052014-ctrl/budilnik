package ru.shantazhist.alarm

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var timeText: TextView
    private lateinit var dailySwitch: SwitchCompat
    private lateinit var daysRow: LinearLayout
    private val dayViews = ArrayList<TextView>()
    private lateinit var nextText: TextView
    private lateinit var setBtn: Button
    private lateinit var cancelBtn: Button
    private lateinit var testBtn: Button
    private lateinit var melodyGroup: RadioGroup
    private lateinit var previewBtn: Button
    private lateinit var volumeSeek: SeekBar
    private lateinit var volumeText: TextView
    private lateinit var permBtn: Button
    private lateinit var permText: TextView
    private lateinit var taskList: TextView
    private lateinit var historyList: TextView
    private lateinit var clearHistoryBtn: Button

    private val handler = Handler(Looper.getMainLooper())
    private var preview: MediaPlayer? = null
    private val stopPreview = Runnable { stopPreviewNow() }

    private val poll = object : Runnable {
        override fun run() {
            checkRinging()
            handler.postDelayed(this, 1000L)
        }
    }

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refreshPerms()
            openFullScreenSettingsIfNeeded()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        timeText = findViewById(R.id.timeText)
        dailySwitch = findViewById(R.id.dailySwitch)
        daysRow = findViewById(R.id.daysRow)
        nextText = findViewById(R.id.nextText)
        setBtn = findViewById(R.id.setBtn)
        cancelBtn = findViewById(R.id.cancelBtn)
        testBtn = findViewById(R.id.testBtn)
        melodyGroup = findViewById(R.id.melodyGroup)
        previewBtn = findViewById(R.id.previewBtn)
        volumeSeek = findViewById(R.id.volumeSeek)
        volumeText = findViewById(R.id.volumeText)
        permBtn = findViewById(R.id.permBtn)
        permText = findViewById(R.id.permText)
        taskList = findViewById(R.id.taskList)
        historyList = findViewById(R.id.historyList)
        clearHistoryBtn = findViewById(R.id.clearHistoryBtn)

        timeText.setOnClickListener { pickTime() }
        buildDays()
        dailySwitch.isChecked = Prefs.daily(this)
        dailySwitch.setOnCheckedChangeListener { _, v ->
            Prefs.setDaily(this, v)
            if (Prefs.enabled(this)) Scheduler.schedule(this)
            refreshAlarm()
        }

        setBtn.setOnClickListener {
            Scheduler.schedule(this)
            refreshAlarm()
            Toast.makeText(this, "Будильник включён", Toast.LENGTH_SHORT).show()
            if (!permsOk()) {
                Toast.makeText(this, "Выдай разрешения кнопкой ниже, иначе будильник может не сработать", Toast.LENGTH_LONG).show()
            }
        }
        cancelBtn.setOnClickListener {
            Scheduler.cancel(this)
            refreshAlarm()
        }
        testBtn.setOnClickListener {
            stopPreviewNow()
            AlarmService.start(this, true)
            startActivity(Intent(this, AlarmActivity::class.java))
        }

        buildMelodies()
        previewBtn.setOnClickListener { togglePreview() }

        volumeSeek.max = 100
        volumeSeek.progress = Prefs.volume(this).coerceAtLeast(20)
        volumeText.text = "Громкость будильника: ${volumeSeek.progress}%"
        volumeSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                val v = maxOf(20, p)
                if (fromUser && v != p) s.progress = v
                volumeText.text = "Громкость будильника: $v%"
            }

            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {
                Prefs.setVolume(this@MainActivity, maxOf(20, s.progress))
            }
        })

        permBtn.setOnClickListener { askPerms() }

        taskList.text = Tasks.all.joinToString("\n") { "• " + it.title }

        clearHistoryBtn.setOnClickListener {
            HistoryStore.clear(this)
            refreshHistory()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshAlarm()
        refreshPerms()
        refreshHistory()
        checkRinging()
        handler.postDelayed(poll, 1000L)
    }

    override fun onPause() {
        handler.removeCallbacks(poll)
        stopPreviewNow()
        super.onPause()
    }

    private fun checkRinging() {
        if (!Prefs.ringing(this)) return
        if (AlarmService.running) {
            startActivity(Intent(this, AlarmActivity::class.java))
        } else {
            // служба не работает, а звонок числится активным: закрываем запись
            Ring.finish(this, "timeout")
            refreshHistory()
        }
    }

    private fun buildDays() {
        val names = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
        daysRow.removeAllViews()
        dayViews.clear()
        for (i in 0 until 7) {
            val tv = TextView(this)
            tv.text = names[i]
            tv.gravity = android.view.Gravity.CENTER
            tv.textSize = 14f
            val lp = LinearLayout.LayoutParams(0, 110, 1f)
            lp.marginEnd = if (i < 6) 6 else 0
            tv.layoutParams = lp
            tv.setOnClickListener {
                var d = Prefs.days(this) xor (1 shl i)
                if (d and 127 == 0) {
                    Toast.makeText(this, "Выбери хотя бы один день", Toast.LENGTH_SHORT).show()
                    d = Prefs.days(this)
                }
                Prefs.setDays(this, d)
                if (Prefs.enabled(this)) Scheduler.schedule(this)
                refreshDays()
                refreshAlarm()
            }
            daysRow.addView(tv)
            dayViews.add(tv)
        }
        refreshDays()
    }

    private fun refreshDays() {
        val d = Prefs.days(this)
        for ((i, tv) in dayViews.withIndex()) {
            val on = (d shr i) and 1 == 1
            tv.setBackgroundColor(ContextCompat.getColor(this, if (on) R.color.alarm else R.color.line))
            tv.setTextColor(ContextCompat.getColor(this, if (on) R.color.bg else R.color.muted))
        }
    }

    private fun pickTime() {
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(Prefs.hour(this))
            .setMinute(Prefs.minute(this))
            .setTitleText("Время будильника")
            .build()
        picker.addOnPositiveButtonClickListener {
            Prefs.setTime(this, picker.hour, picker.minute)
            if (Prefs.enabled(this)) Scheduler.schedule(this)
            refreshAlarm()
        }
        picker.show(supportFragmentManager, "time")
    }

    private fun refreshAlarm() {
        timeText.text = Util.time(Prefs.hour(this), Prefs.minute(this))
        if (Prefs.enabled(this) && Prefs.next(this) > 0L) {
            val f = SimpleDateFormat("EEEE, d MMMM, HH:mm", Locale("ru"))
            nextText.text = "Следующий звонок: " + f.format(Date(Prefs.next(this)))
        } else {
            nextText.text = "Будильник выключен"
        }
    }

    private fun buildMelodies() {
        melodyGroup.removeAllViews()
        val sel = Prefs.melody(this)
        for ((i, m) in Sounds.all.withIndex()) {
            val rb = RadioButton(this)
            rb.id = 1000 + i
            rb.text = m.name
            rb.setTextColor(ContextCompat.getColor(this, R.color.text))
            rb.textSize = 16f
            rb.setPadding(8, 16, 8, 16)
            melodyGroup.addView(rb)
        }
        melodyGroup.check(1000 + sel.coerceIn(0, Sounds.all.size - 1))
        melodyGroup.setOnCheckedChangeListener { _, id ->
            Prefs.setMelody(this, id - 1000)
            if (preview != null) {
                stopPreviewNow()
                togglePreview()
            }
        }
    }

    private fun togglePreview() {
        if (preview != null) {
            stopPreviewNow()
            return
        }
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            val afd = resources.openRawResourceFd(Sounds.get(Prefs.melody(this)).resId)
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.isLooping = true
            mp.prepare()
            mp.start()
            preview = mp
            previewBtn.text = "Стоп"
            handler.postDelayed(stopPreview, 8000L)
        } catch (e: Exception) {
            preview = null
        }
    }

    private fun stopPreviewNow() {
        handler.removeCallbacks(stopPreview)
        try {
            preview?.stop()
        } catch (e: Exception) {
        }
        try {
            preview?.release()
        } catch (e: Exception) {
        }
        preview = null
        if (::previewBtn.isInitialized) previewBtn.text = "Послушать"
    }

    private fun hasPerm(p: String): Boolean =
        ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun notifOk(): Boolean = Build.VERSION.SDK_INT < 33 || hasPerm(Manifest.permission.POST_NOTIFICATIONS)

    private fun fullScreenOk(): Boolean {
        if (Build.VERSION.SDK_INT < 34) return true
        val nm = getSystemService(NotificationManager::class.java)
        return nm.canUseFullScreenIntent()
    }

    private fun permsOk(): Boolean = notifOk() && hasPerm(Manifest.permission.CAMERA) && fullScreenOk()

    private fun refreshPerms() {
        if (permsOk()) {
            permText.text = "Все разрешения выданы"
            permBtn.visibility = View.GONE
        } else {
            val missing = ArrayList<String>()
            if (!notifOk()) missing.add("уведомления")
            if (!hasPerm(Manifest.permission.CAMERA)) missing.add("камера")
            if (!fullScreenOk()) missing.add("показ поверх экрана блокировки")
            permText.text = "Не хватает: " + missing.joinToString(", ")
            permBtn.visibility = View.VISIBLE
        }
    }

    private fun askPerms() {
        val list = ArrayList<String>()
        if (!notifOk()) list.add(Manifest.permission.POST_NOTIFICATIONS)
        if (!hasPerm(Manifest.permission.CAMERA)) list.add(Manifest.permission.CAMERA)
        if (list.isNotEmpty()) {
            permLauncher.launch(list.toTypedArray())
        } else {
            openFullScreenSettingsIfNeeded()
        }
    }

    private fun openFullScreenSettingsIfNeeded() {
        if (Build.VERSION.SDK_INT >= 34 && !fullScreenOk()) {
            try {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                        .setData(Uri.parse("package:$packageName"))
                )
            } catch (e: Exception) {
            }
        }
    }

    private fun refreshHistory() {
        val list = HistoryStore.load(this).reversed()
        if (list.isEmpty()) {
            historyList.text = "Пока пусто"
            clearHistoryBtn.visibility = View.GONE
            return
        }
        clearHistoryBtn.visibility = View.VISIBLE
        val f = SimpleDateFormat("d MMM, HH:mm", Locale("ru"))
        val sb = StringBuilder()
        for (e in list.take(30)) {
            val title = Tasks.byId(e.taskId)?.title ?: e.taskId
            val res = when (e.result) {
                "done" -> "выполнено за " + Util.dur(e.seconds)
                "emergency" -> "экстренно выключен"
                else -> "не выключен"
            }
            sb.append(f.format(Date(e.at))).append(" · ").append(title).append(" · ").append(res)
            sb.append(" · смен: ").append(e.swaps)
            if (e.test) sb.append(" (тест)")
            sb.append("\n")
        }
        historyList.text = sb.toString().trimEnd()
    }
}

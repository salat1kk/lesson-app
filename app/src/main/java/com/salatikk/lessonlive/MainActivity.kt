package com.salatikk.lessonlive

import android.Manifest
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.tabs.TabLayout
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    private val days = listOf(
        Calendar.MONDAY to "Пн",
        Calendar.TUESDAY to "Вт",
        Calendar.WEDNESDAY to "Ср",
        Calendar.THURSDAY to "Чт",
        Calendar.FRIDAY to "Пт",
        Calendar.SATURDAY to "Сб"
    )

    private var selectedDay: Int = Calendar.MONDAY
    private lateinit var lessonsContainer: LinearLayout

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            ScheduleService.start(this)
        } else {
            Toast.makeText(this, "Разрешите уведомления в настройках", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        lessonsContainer = findViewById(R.id.container_lessons)
        val tabLayout = findViewById<TabLayout>(R.id.tab_days)

        val today = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        if (days.any { it.first == today }) {
            selectedDay = today
        }

        days.forEachIndexed { index, (dayConst, title) ->
            val tab = tabLayout.newTab().setText(title)
            tabLayout.addTab(tab, dayConst == selectedDay)
        }

        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                selectedDay = days[tab.position].first
                renderLessons()
            }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        findViewById<MaterialButton>(R.id.btn_start_service).setOnClickListener {
            ensurePermissionAndStart()
        }

        findViewById<MaterialButton>(R.id.btn_stop_service).setOnClickListener {
            ScheduleService.stop(this)
            Toast.makeText(this, "Уведомление остановлено", Toast.LENGTH_SHORT).show()
        }

        findViewById<MaterialButton>(R.id.btn_battery_opt).setOnClickListener {
            requestIgnoreBatteryOptimizations()
        }

        findViewById<MaterialButton>(R.id.btn_add_lesson).setOnClickListener {
            showLessonDialog(null)
        }

        findViewById<MaterialButton>(R.id.btn_load_preset).setOnClickListener {
            val preset = ScheduleRepository.defaultPreset()
            ScheduleRepository.saveLessons(this, preset)
            renderLessons()
            ScheduleService.refreshIfEnabled(this)
            Toast.makeText(this, "Шаблон загружен", Toast.LENGTH_SHORT).show()
        }

        renderLessons()
        ensurePermissionAndStart()
    }

    private fun ensurePermissionAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        ScheduleService.start(this)
    }

    private fun requestIgnoreBatteryOptimizations() {
        val pm = getSystemService(PowerManager::class.java)
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        } else {
            Toast.makeText(this, "Ограничения батареи уже отключены", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderLessons() {
        lessonsContainer.removeAllViews()
        val all = ScheduleRepository.getLessons(this)
        val dayList = all.filter { it.day == selectedDay }.sortedBy { it.startMin }

        if (dayList.isEmpty()) {
            val empty = TextView(this).apply {
                text = "На этот день уроков нет. Нажмите «+ Урок»."
                setPadding(8, 32, 8, 32)
                alpha = 0.65f
            }
            lessonsContainer.addView(empty)
            return
        }

        for (lesson in dayList) {
            val card = MaterialCardView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 16
                }
                radius = 24f
            }

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(28, 22, 28, 22)
            }

            val info = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = "${lesson.emoji} ${lesson.subject}
${lesson.formatRange()} · ${lesson.room}"
                textSize = 15f
            }

            val btnDelete = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                text = "✕"
                setOnClickListener {
                    val updated = ScheduleRepository.getLessons(this@MainActivity).filter { it.id != lesson.id }
                    ScheduleRepository.saveLessons(this@MainActivity, updated)
                    renderLessons()
                    ScheduleService.refreshIfEnabled(this@MainActivity)
                }
            }

            row.addView(info)
            row.addView(btnDelete)
            card.addView(row)
            card.setOnClickListener { showLessonDialog(lesson) }
            lessonsContainer.addView(card)
        }
    }

    private fun showLessonDialog(existing: Lesson?) {
        var startMin = existing?.startMin ?: (9 * 60)
        var endMin = existing?.endMin ?: (9 * 60 + 45)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }

        val etEmoji = EditText(this).apply {
            hint = "Эмодзи (например ➗)"
            setText(existing?.emoji ?: "📘")
        }
        val etSubject = EditText(this).apply {
            hint = "Предмет (например Алгебра)"
            setText(existing?.subject ?: "")
        }
        val etRoom = EditText(this).apply {
            hint = "Кабинет (например каб. 3)"
            setText(existing?.room ?: "каб. ")
        }

        val btnStart = MaterialButton(this).apply {
            text = "Начало: ${Lesson.formatTime(startMin)}"
            setOnClickListener {
                TimePickerDialog(this@MainActivity, { _, h, m ->
                    startMin = h * 60 + m
                    text = "Начало: ${Lesson.formatTime(startMin)}"
                }, startMin / 60, startMin % 60, true).show()
            }
        }

        val btnEnd = MaterialButton(this).apply {
            text = "Конец: ${Lesson.formatTime(endMin)}"
            setOnClickListener {
                TimePickerDialog(this@MainActivity, { _, h, m ->
                    endMin = h * 60 + m
                    text = "Конец: ${Lesson.formatTime(endMin)}"
                }, endMin / 60, endMin % 60, true).show()
            }
        }

        layout.addView(etEmoji)
        layout.addView(etSubject)
        layout.addView(etRoom)
        layout.addView(btnStart)
        layout.addView(btnEnd)

        AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Новый урок" else "Редактировать урок")
            .setView(layout)
            .setPositiveButton("Сохранить") { _, _ ->
                val subj = etSubject.text.toString().trim().ifEmpty { "Урок" }
                val room = etRoom.text.toString().trim().ifEmpty { "каб. —" }
                val emoji = etEmoji.text.toString().trim().ifEmpty { "📘" }

                val currentList = ScheduleRepository.getLessons(this).toMutableList()
                if (existing != null) {
                    currentList.removeAll { it.id == existing.id }
                }
                currentList.add(
                    Lesson(
                        id = existing?.id ?: System.currentTimeMillis(),
                        day = selectedDay,
                        startMin = startMin,
                        endMin = endMin,
                        subject = subj,
                        room = room,
                        emoji = emoji
                    )
                )
                ScheduleRepository.saveLessons(this, currentList)
                renderLessons()
                ScheduleService.refreshIfEnabled(this)
            }
            .setNegativeButton("Отмена", null)
            .show()
    }
}

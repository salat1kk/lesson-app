package com.salatikk.lessonlive

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import java.util.Calendar

class ScheduleService : Service() {

    private val channelId = "lesson_live_channel"
    private val notifId = 1001

    private val tickReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateNotification()
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(tickReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(tickReceiver, filter)
        }
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(notifId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(notifId, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        updateNotification()
        return START_STICKY
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(tickReceiver)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(notifId, buildNotification())
    }

    private fun buildNotification(): Notification {
        val allLessons = ScheduleRepository.getLessons(this)
        val cal = Calendar.getInstance()
        val today = cal.get(Calendar.DAY_OF_WEEK)
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        val todayLessons = allLessons.filter { it.day == today }.sortedBy { it.startMin }
        val activeIndex = todayLessons.indexOfFirst { nowMin < it.endMin }

        val (targetList, dayLabel, startIndex) = if (activeIndex != -1) {
            Triple(todayLessons, null, activeIndex)
        } else {
            val (nextDay, label) = findNextSchoolDay(allLessons, today)
            Triple(allLessons.filter { it.day == nextDay }.sortedBy { it.startMin }, label, 0)
        }

        val views = RemoteViews(packageName, R.layout.notification_schedule)

        if (targetList.isNotEmpty()) {
            val current = targetList[startIndex]
            val isOngoing = dayLabel == null && nowMin >= current.startMin

            views.setTextViewText(
                R.id.tv_status_header,
                if (isOngoing) "СЕЙЧАС ИДЁТ" else "СЛЕДУЮЩИЙ УРОК"
            )
            views.setTextViewText(R.id.tv_main_emoji, current.emoji)
            views.setTextViewText(R.id.tv_main_subject, current.subject)
            views.setTextViewText(R.id.tv_main_room, current.room)
            views.setTextViewText(R.id.tv_main_time, current.formatRange())
            views.setTextViewText(
                R.id.tv_main_sub,
                when {
                    dayLabel != null -> dayLabel
                    isOngoing -> "Осталось ${current.endMin - nowMin} мин"
                    else -> "Через ${current.startMin - nowMin} мин"
                }
            )

            val dots = targetList.indices.joinToString(" ") { idx ->
                if (idx == startIndex) "●" else "○"
            }
            views.setTextViewText(R.id.tv_dots, dots)

            val nextSlots = listOf(
                R.id.tv_next1_title to R.id.tv_next1_meta,
                R.id.tv_next2_title to R.id.tv_next2_meta,
                R.id.tv_next3_title to R.id.tv_next3_meta
            )
            nextSlots.forEachIndexed { offset, (titleId, metaId) ->
                val lesson = targetList.getOrNull(startIndex + 1 + offset)
                if (lesson != null) {
                    views.setTextViewText(titleId, "${lesson.emoji} ${lesson.subject}")
                    views.setTextViewText(metaId, "${Lesson.formatTime(lesson.startMin)} · ${lesson.room}")
                } else {
                    views.setTextViewText(titleId, "—")
                    views.setTextViewText(metaId, "Уроков нет")
                }
            }
        } else {
            views.setTextViewText(R.id.tv_status_header, "РАСПИСАНИЕ")
            views.setTextViewText(R.id.tv_main_emoji, "🎉")
            views.setTextViewText(R.id.tv_main_subject, "Уроков нет")
            views.setTextViewText(R.id.tv_main_room, "Отдых")
            views.setTextViewText(R.id.tv_main_time, "— : —")
            views.setTextViewText(R.id.tv_main_sub, "Добавьте уроки в приложении")
            views.setTextViewText(R.id.tv_dots, "●")
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notif_small)
            .setCustomContentView(views)
            .setCustomBigContentView(views)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    private fun findNextSchoolDay(allLessons: List<Lesson>, currentDay: Int): Pair<Int, String> {
        var day = currentDay
        for (step in 1..7) {
            day = if (day == Calendar.SATURDAY) Calendar.SUNDAY else day + 1
            if (allLessons.any { it.day == day }) {
                val label = if (step == 1) "Завтра" else dayName(day)
                return day to label
            }
        }
        return Calendar.MONDAY to "Понедельник"
    }

    private fun dayName(day: Int): String = when (day) {
        Calendar.MONDAY -> "Понедельник"
        Calendar.TUESDAY -> "Вторник"
        Calendar.WEDNESDAY -> "Среда"
        Calendar.THURSDAY -> "Четверг"
        Calendar.FRIDAY -> "Пятница"
        Calendar.SATURDAY -> "Суббота"
        else -> "Воскресенье"
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            channelId,
            "Расписание уроков",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        fun start(context: Context) {
            ScheduleRepository.setServiceEnabled(context, true)
            val intent = Intent(context, ScheduleService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            ScheduleRepository.setServiceEnabled(context, false)
            context.stopService(Intent(context, ScheduleService::class.java))
        }

        fun refreshIfEnabled(context: Context) {
            if (ScheduleRepository.isServiceEnabled(context)) {
                val intent = Intent(context, ScheduleService::class.java)
                context.startForegroundService(intent)
            }
        }
    }
}

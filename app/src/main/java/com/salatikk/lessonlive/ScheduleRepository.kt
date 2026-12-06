package com.salatikk.lessonlive

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object ScheduleRepository {
    private const val PREFS_NAME = "lesson_live_prefs"
    private const val KEY_LESSONS = "lessons_json"
    private const val KEY_ENABLED = "service_enabled"

    fun isServiceEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, true)

    fun setServiceEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getLessons(context: Context): MutableList<Lesson> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_LESSONS, null)
        if (raw == null) {
            val preset = defaultPreset()
            saveLessons(context, preset)
            return preset
        }
        val list = mutableListOf<Lesson>()
        val arr = JSONArray(raw)
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list.add(
                Lesson(
                    id = obj.optLong("id", System.nanoTime() + i),
                    day = obj.getInt("day"),
                    startMin = obj.getInt("startMin"),
                    endMin = obj.getInt("endMin"),
                    subject = obj.getString("subject"),
                    room = obj.getString("room"),
                    emoji = obj.optString("emoji", "📘")
                )
            )
        }
        return list
    }

    fun saveLessons(context: Context, lessons: List<Lesson>) {
        val arr = JSONArray()
        lessons.sortedWith(compareBy({ it.day }, { it.startMin })).forEach { l ->
            val obj = JSONObject().apply {
                put("id", l.id)
                put("day", l.day)
                put("startMin", l.startMin)
                put("endMin", l.endMin)
                put("subject", l.subject)
                put("room", l.room)
                put("emoji", l.emoji)
            }
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LESSONS, arr.toString()).apply()
    }

    fun defaultPreset(): MutableList<Lesson> {
        var seq = 1L
        fun item(day: Int, sh: Int, sm: Int, eh: Int, em: Int, subj: String, room: String, emoji: String) =
            Lesson(seq++, day, sh * 60 + sm, eh * 60 + em, subj, room, emoji)

        val days = listOf(
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
            Calendar.FRIDAY
        )
        val result = mutableListOf<Lesson>()
        for (d in days) {
            result.add(item(d, 9, 0, 9, 45, "Алгебра", "каб. 3", "➗"))
            result.add(item(d, 9, 55, 10, 40, "Геометрия", "каб. 3", "📐"))
            result.add(item(d, 10, 55, 11, 40, "Физика", "каб. 30", "⚛️"))
            result.add(item(d, 11, 55, 12, 40, "Химия", "каб. 24", "🧪"))
            result.add(item(d, 13, 0, 13, 45, "Английский", "каб. 46", "🇬🇧"))
            result.add(item(d, 13, 55, 14, 40, "Русский язык", "каб. 12", "✍️"))
            result.add(item(d, 14, 55, 15, 40, "История", "каб. 55", "🏛️"))
            result.add(item(d, 16, 15, 17, 0, "Информатика", "каб. 18", "💻"))
            result.add(item(d, 17, 15, 20, 5, "ЦДО", "каб. 18", "🚀"))
        }
        return result
    }
}

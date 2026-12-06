package com.salatikk.lessonlive

data class Lesson(
    val id: Long,
    val day: Int,      // Calendar.MONDAY (2) .. Calendar.SATURDAY (7)
    val startMin: Int, // Minutes from 00:00
    val endMin: Int,
    val subject: String,
    val room: String,
    val emoji: String
) {
    fun formatRange(): String = "${formatTime(startMin)} – ${formatTime(endMin)}"

    companion object {
        fun formatTime(totalMin: Int): String = "%d:%02d".format(totalMin / 60, totalMin % 60)
    }
}

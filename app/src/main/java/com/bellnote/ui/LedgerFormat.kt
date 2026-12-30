package com.bellnote.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object LedgerFormat {
    private val fullFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm", Locale.CHINA)
    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)
    private val monthFormatter = DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.CHINA)
    private val weekdays = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    private fun at(epoch: Long) = Instant.ofEpochMilli(epoch).atZone(ZoneId.systemDefault())

    fun full(epoch: Long): String = at(epoch).format(fullFormatter)

    fun short(epoch: Long, now: Long = System.currentTimeMillis()): String {
        val whenDate = at(epoch).toLocalDate()
        val today = at(now).toLocalDate()
        return when (whenDate) {
            today -> "今天 ${at(epoch).format(timeFormatter)}"
            today.minusDays(1) -> "昨天 ${at(epoch).format(timeFormatter)}"
            else -> at(epoch).format(monthFormatter)
        }
    }

    fun todayHeader(now: Long = System.currentTimeMillis()): String {
        val z = at(now)
        return "${z.monthValue}月${z.dayOfMonth}日 · ${weekdays[z.dayOfWeek.value - 1]}"
    }
}

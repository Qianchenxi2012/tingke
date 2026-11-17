package com.tingke.demo.media

import java.util.Locale

object TimeFmt {

    /** 3:07 / 1:02:03，未知返回 --:-- */
    fun clock(ms: Long): String {
        if (ms < 0L) return "--:--"
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }

    /** 第 3 分 7 秒 */
    fun spoken(ms: Long): String {
        if (ms < 0L) return "时间未知"
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) {
            "$h 小时 $m 分 $s 秒"
        } else {
            "第 $m 分 $s 秒"
        }
    }

    /** 1:20 – 1:45 · 25 秒 */
    fun range(startMs: Long, endMs: Long): String {
        val span = (endMs - startMs).coerceAtLeast(0L)
        return "${clock(startMs)} – ${clock(endMs)} · ${span / 1000} 秒"
    }

    /** 距离采集过了多久，用于时间线文案 */
    fun relative(then: Long, now: Long = System.currentTimeMillis()): String {
        val diff = (now - then).coerceAtLeast(0L)
        return when {
            diff < 60_000L -> "刚刚"
            diff < 3_600_000L -> "${diff / 60_000L} 分钟前"
            diff < 86_400_000L -> "${diff / 3_600_000L} 小时前"
            else -> "${diff / 86_400_000L} 天前"
        }
    }
}

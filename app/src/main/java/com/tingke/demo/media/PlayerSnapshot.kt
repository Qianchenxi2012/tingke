package com.tingke.demo.media

import android.graphics.Bitmap

/**
 * 来源平台。由 MediaSession 的包名推断，用于：
 * 1) 卡片上的平台角标；
 * 2) 字段归一策略（不同 App 把「歌手 / UP主」放在不同的 metadata key 里）。
 */
enum class SourcePlatform(val label: String) {
    BILIBILI("B站"),
    NETEASE("网易云"),
    QQ_MUSIC("QQ音乐"),
    KUGOU("酷狗"),
    KUWO("酷我"),
    XIMALAYA("喜马拉雅"),
    APPLE_MUSIC("Apple Music"),
    SPOTIFY("Spotify"),
    YOUTUBE("YouTube"),
    OTHER("其他");

    companion object {
        private val RULES: List<Pair<String, SourcePlatform>> = listOf(
            "tv.danmaku.bili" to BILIBILI,
            "com.bilibili" to BILIBILI,
            "com.netease.cloudmusic" to NETEASE,
            "com.tencent.qqmusic" to QQ_MUSIC,
            "com.kugou.android" to KUGOU,
            "cn.kuwo.player" to KUWO,
            "com.ximalaya.ting.android" to XIMALAYA,
            "com.apple.android.music" to APPLE_MUSIC,
            "com.spotify.music" to SPOTIFY,
            "com.google.android.youtube" to YOUTUBE
        )

        fun fromPackage(pkg: String?): SourcePlatform {
            if (pkg.isNullOrBlank()) return OTHER
            return RULES.firstOrNull { pkg.startsWith(it.first) }?.second ?: OTHER
        }
    }
}

/**
 * 一次「当前播放」的快照。所有字段都可能缺失 —— 不同 App 上报的元数据完整度差别很大。
 */
data class PlayerSnapshot(
    val packageName: String,
    val platform: SourcePlatform,
    val title: String,
    /** 歌手 / UP主 / 播客作者，可能为空 */
    val creator: String?,
    val album: String?,
    /** 总时长，<= 0 表示未知（直播、B站部分稿件、部分 App 不上报） */
    val durationMs: Long,
    val positionMs: Long,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    /** 分P / 曲目序号，1 基；0 表示未知。B站 多分P 视频常用这个 key */
    val trackIndex: Int,
    val trackTotal: Int,
    val cover: Bitmap?,
    /** 采集时刻（elapsedRealtime），仅用于排序 */
    val capturedAt: Long,
    /** 调试面板展示用的原始 metadata 字段 */
    val debugFields: List<Pair<String, String>> = emptyList()
) {
    val hasDuration: Boolean get() = durationMs > 0L
    val isLive: Boolean get() = !hasDuration

    val progress: Float
        get() = if (hasDuration) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    /** 用于 remember key，避免封面主题色被重复计算 */
    val identity: String get() = "$packageName|$title|${creator.orEmpty()}"
}

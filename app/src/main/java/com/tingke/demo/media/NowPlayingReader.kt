package com.tingke.demo.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.util.Log

class NoSessionAccessException : IllegalStateException("未授予「通知使用权」")

/**
 * 读取系统里正在播放的媒体会话。
 *
 * 数据来源全部是公开的 MediaSession API：
 * 元数据（title / artist / album / duration / artwork）、播放状态（state / position / speed）。
 * 不截屏、不读通知内容、不抓包。
 */
class NowPlayingReader(private val context: Context) {

    private val listenerComponent = ComponentName(context, MediaNotificationListener::class.java)

    /** 同一会话的签名没变就不重复打日志，避免每秒一条把 logcat 冲掉 */
    private val lastSignature = HashMap<String, String>()

    private fun logOnce(key: String, line: String) {
        if (lastSignature[key] == line) return
        lastSignature[key] = line
        Log.d(TAG, line)
    }

    /**
     * 返回当前所有活跃会话，按「正在播放」优先排序。
     * @throws NoSessionAccessException 未授权
     */
    fun readAll(): List<PlayerSnapshot> {
        if (!NotificationAccess.isGranted(context)) {
            logOnce("access", "通知使用权未授予，放弃读取")
            throw NoSessionAccessException()
        }

        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            ?: throw IllegalStateException("当前设备不支持 MediaSessionManager")

        val controllers = runCatching { manager.getActiveSessions(listenerComponent) }
            .getOrElse {
                Log.w(TAG, "getActiveSessions 抛异常：${it.javaClass.simpleName} ${it.message}")
                throw IllegalStateException("读取媒体会话失败：${it.message}")
            }

        logOnce(
            "sessions",
            "getActiveSessions → ${controllers.size} 个：" +
                controllers.joinToString { it.packageName }
        )

        return controllers
            .mapNotNull { controller -> runCatching { controller.toSnapshot() }.getOrNull() }
            .sortedWith(
                compareByDescending<PlayerSnapshot> { it.isPlaying }
                    .thenByDescending { it.capturedAt }
            )
    }

    // ---------------------------------------------------------------- 转换

    private fun MediaController.toSnapshot(): PlayerSnapshot {
        val md = metadata
        val pkg = packageName
        val platform = SourcePlatform.fromPackage(pkg)

        val displayTitle = md.stringOf(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        val rawTitle = md.stringOf(MediaMetadata.METADATA_KEY_TITLE)
        val title = firstNotBlank(displayTitle, rawTitle) ?: "未知曲目"

        val subtitle = md.stringOf(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
        val artist = md.stringOf(MediaMetadata.METADATA_KEY_ARTIST)
        val albumArtist = md.stringOf(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
        val album = md.stringOf(MediaMetadata.METADATA_KEY_ALBUM)
        val description = md.stringOf(MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION)

        // B站 把 UP主 塞在 DISPLAY_SUBTITLE（形如「某某UP主 · 12.3万播放」）或 ARTIST 里，
        // 需要先洗掉播放量、弹幕数这类噪声，否则卡片上会出现「12.3万播放」当作者。
        val creator = if (platform == SourcePlatform.BILIBILI) {
            firstNotBlank(
                cleanBilibiliText(subtitle),
                cleanBilibiliText(artist),
                cleanBilibiliText(description),
                album
            )
        } else {
            firstNotBlank(artist, albumArtist, subtitle, album)
        }

        val duration = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val trackIndex = (md?.getLong(MediaMetadata.METADATA_KEY_TRACK_NUMBER) ?: 0L).toInt()
        val trackTotal = (md?.getLong(MediaMetadata.METADATA_KEY_NUM_TRACKS) ?: 0L).toInt()

        val ps = playbackState
        val state = ps?.state ?: PlaybackState.STATE_NONE
        val mediaId = md.stringOf(MediaMetadata.METADATA_KEY_MEDIA_ID)
        val position = estimatedPositionMs(ps, duration)

        // 一行把「平台改了字段格式」这件事暴露出来：
        // 左边是归一后的结果，右侧方括号里是原始字段，B站 变更时一眼能看出是哪个键变了
        logOnce(
            pkg,
            "pkg=$pkg platform=${platform.label} state=${stateName(state)} " +
                "pos=$position/$duration track=$trackIndex/$trackTotal " +
                "→ title=[${title.take(28)}] creator=[${creator?.take(28)}] " +
                "raw=[title=$rawTitle|subtitle=$subtitle|artist=$artist|album=$album|desc=${description?.take(20)}]"
        )

        return PlayerSnapshot(
            packageName = pkg,
            platform = platform,
            title = title,
            creator = creator,
            album = album,
            durationMs = duration,
            positionMs = position,
            isPlaying = state == PlaybackState.STATE_PLAYING,
            isBuffering = state == PlaybackState.STATE_BUFFERING,
            trackIndex = trackIndex,
            trackTotal = trackTotal,
            cover = md.coverBitmap(),
            capturedAt = SystemClock.elapsedRealtime(),
            debugFields = listOfNotNull(
                "package" to pkg,
                "state" to stateName(state),
                rawTitle?.let { "title" to it },
                artist?.let { "artist" to it },
                subtitle?.let { "subtitle" to it },
                album?.let { "album" to it },
                description?.let { "description" to it.take(48) },
                mediaId?.let { "mediaId" to it },
                "duration" to duration.toString()
            )
        )
    }

    /**
     * PlaybackState.position 只是「上次更新那一刻」的快照，
     * 播放中要按 speed 外推，否则进度会一直卡住不动。
     */
    private fun estimatedPositionMs(ps: PlaybackState?, duration: Long): Long {
        if (ps == null) return 0L
        val base = ps.position.coerceAtLeast(0L)
        if (ps.state != PlaybackState.STATE_PLAYING) {
            return if (duration > 0L) base.coerceAtMost(duration) else base
        }
        val elapsed = SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime
        if (elapsed <= 0L) return base
        val advanced = base + (elapsed * ps.playbackSpeed).toLong()
        return if (duration > 0L) advanced.coerceIn(0L, duration) else advanced
    }

    // ---------------------------------------------------------------- 工具

    private fun MediaMetadata?.stringOf(key: String): String? =
        this?.getString(key)?.trim()?.takeIf { it.isNotEmpty() }

    private fun firstNotBlank(vararg values: String?): String? =
        values.firstOrNull { !it.isNullOrBlank() }?.trim()

    private fun cleanBilibiliText(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val noise = listOf("播放", "弹幕", "点赞", "投币", "收藏", "评论", "热度", "人在看")
        val parts = text.split('·', '|', '｜', '•')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filterNot { part -> noise.any { part.contains(it) } }
        return parts.joinToString(" ").ifBlank { null }
    }

    @Suppress("DEPRECATION")
    private fun MediaMetadata?.coverBitmap(): Bitmap? {
        if (this == null) return null
        val raw = getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: return null
        return runCatching {
            val max = 512
            if (raw.width <= max && raw.height <= max) return raw
            val scale = max.toFloat() / maxOf(raw.width, raw.height)
            Bitmap.createScaledBitmap(
                raw,
                (raw.width * scale).toInt().coerceAtLeast(1),
                (raw.height * scale).toInt().coerceAtLeast(1),
                true
            )
        }.getOrDefault(raw)
    }

    private fun stateName(state: Int): String = when (state) {
        PlaybackState.STATE_NONE -> "none"
        PlaybackState.STATE_STOPPED -> "stopped"
        PlaybackState.STATE_PAUSED -> "paused"
        PlaybackState.STATE_PLAYING -> "playing"
        PlaybackState.STATE_FAST_FORWARDING -> "fast_forwarding"
        PlaybackState.STATE_REWINDING -> "rewinding"
        PlaybackState.STATE_BUFFERING -> "buffering"
        PlaybackState.STATE_ERROR -> "error"
        PlaybackState.STATE_CONNECTING -> "connecting"
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS -> "skip_previous"
        PlaybackState.STATE_SKIPPING_TO_NEXT -> "skip_next"
        else -> "unknown($state)"
    }

    companion object {
        /** 统一 tag，方便 `adb logcat -s Tingke` 只看本应用的链路日志 */
        const val TAG = "Tingke"
    }
}

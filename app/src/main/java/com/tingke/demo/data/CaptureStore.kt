package com.tingke.demo.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class Capture(
    val id: String,
    /** 墙钟时间，用于时间线 */
    val createdAt: Long,
    val title: String,
    val creator: String?,
    val platformLabel: String,
    val packageName: String,
    val positionMs: Long,
    val durationMs: Long,
    val segmentStartMs: Long?,
    val segmentEndMs: Long?,
    val note: String,
    val trackIndex: Int,
    val trackTotal: Int
)

/**
 * Demo 阶段的极简持久化：一个 JSON 文件，只存字段不存图片。
 * 正式版应换成 SQLite，并把封面按内容哈希落盘。
 */
class CaptureStore(context: Context) {

    private val file = File(context.filesDir, "captures.json")
    private val lock = Any()

    fun load(): List<Capture> = synchronized(lock) {
        if (!file.exists()) return emptyList()
        runCatching {
            val array = JSONArray(file.readText())
            (0 until array.length()).map { index -> array.getJSONObject(index).toCapture() }
        }.getOrDefault(emptyList())
    }

    fun add(capture: Capture): List<Capture> = synchronized(lock) {
        val merged = (listOf(capture) + load()).take(MAX_ENTRIES)
        runCatching { file.writeText(toJson(merged).toString()) }
        merged
    }

    fun clear(): List<Capture> = synchronized(lock) {
        runCatching { file.delete() }
        emptyList()
    }

    private fun toJson(items: List<Capture>): JSONArray {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("createdAt", item.createdAt)
                    put("title", item.title)
                    put("creator", item.creator ?: "")
                    put("platformLabel", item.platformLabel)
                    put("packageName", item.packageName)
                    put("positionMs", item.positionMs)
                    put("durationMs", item.durationMs)
                    put("segmentStartMs", item.segmentStartMs ?: -1L)
                    put("segmentEndMs", item.segmentEndMs ?: -1L)
                    put("note", item.note)
                    put("trackIndex", item.trackIndex)
                    put("trackTotal", item.trackTotal)
                }
            )
        }
        return array
    }

    private fun JSONObject.toCapture(): Capture = Capture(
        id = optString("id"),
        createdAt = optLong("createdAt"),
        title = optString("title", "未知曲目"),
        creator = optString("creator").takeIf { it.isNotBlank() },
        platformLabel = optString("platformLabel", "其他"),
        packageName = optString("packageName"),
        positionMs = optLong("positionMs"),
        durationMs = optLong("durationMs"),
        segmentStartMs = optLong("segmentStartMs", -1L).takeIf { it >= 0L },
        segmentEndMs = optLong("segmentEndMs", -1L).takeIf { it >= 0L },
        note = optString("note"),
        trackIndex = optInt("trackIndex"),
        trackTotal = optInt("trackTotal")
    )

    private companion object {
        const val MAX_ENTRIES = 100
    }
}

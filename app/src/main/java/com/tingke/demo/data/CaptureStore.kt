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
    val trackTotal: Int,
    /** 封面文件名（相对 covers/ 目录）；旧数据无此键时为 null */
    val coverFile: String? = null,
    /** 标签，最多 5 个；旧数据无此键时为空表 */
    val tags: List<String> = emptyList()
)

/**
 * Demo 阶段的极简持久化：一个 JSON 文件，只存字段不存图片。
 * 正式版应换成 SQLite，并把封面按内容哈希落盘。
 */
class CaptureStore(
    context: Context,
    private val coverStore: CoverStore? = null
) {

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
        val all = listOf(capture) + load()
        val merged = all.take(MAX_ENTRIES)
        if (all.size > MAX_ENTRIES) {
            all.drop(MAX_ENTRIES).forEach { evicted ->
                evicted.coverFile?.let { coverStore?.delete(listOf(it)) }
            }
        }
        runCatching { file.writeText(toJson(merged).toString()) }
        merged
    }

    fun clear(): List<Capture> = synchronized(lock) {
        runCatching { file.delete() }
        coverStore?.clear()
        emptyList()
    }

    /** 按 id 覆盖一条记录（只改文字字段时用），返回最新列表 */
    fun update(updated: Capture): List<Capture> = synchronized(lock) {
        val all = load().map { if (it.id == updated.id) updated else it }
        runCatching { file.writeText(toJson(all).toString()) }
        all
    }

    /** 删除单条，同时清掉它独占的封面文件 */
    fun delete(id: String): List<Capture> = synchronized(lock) {
        val all = load()
        val target = all.firstOrNull { it.id == id }
        val remaining = all.filterNot { it.id == id }
        target?.coverFile?.let { coverStore?.delete(listOf(it)) }
        runCatching { file.writeText(toJson(remaining).toString()) }
        remaining
    }

    /** 所有仍被引用的封面文件名，供启动时 CoverStore.prune 使用 */
    fun referencedCovers(): Set<String> =
        load().mapNotNull { it.coverFile }.toSet()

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
                    put("coverFile", item.coverFile ?: "")
                    put("tags", item.tags.joinToString("|"))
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
        trackTotal = optInt("trackTotal"),
        coverFile = optString("coverFile").takeIf { it.isNotBlank() },
        // 兼容两种历史写法：本应用写的 "a|b"，以及早期夹具里的 JSON 数组
        tags = when (val raw = opt("tags")) {
            is JSONArray -> (0 until raw.length())
                .map { raw.optString(it).trim() }
                .filter { it.isNotBlank() }
            null -> emptyList()
            else -> raw.toString().split("|").map { it.trim() }.filter { it.isNotBlank() }
        }.take(5)
    )

    private companion object {
        const val MAX_ENTRIES = 100
    }
}

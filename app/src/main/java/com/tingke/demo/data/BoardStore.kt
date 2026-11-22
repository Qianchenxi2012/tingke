package com.tingke.demo.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 一张纸在画布上的位置。坐标单位是 dp 的「世界坐标」，
 * 与屏幕像素无关，所以缩放、平移、换机型都不会让布局漂移。
 */
data class ItemPlacement(
    val x: Float,
    val y: Float,
    val rotation: Float = 0f
)

/** 手绘标记的种类。名字直接对应画笔按钮。 */
enum class MarkKind(val label: String, val hint: String) {
    CIRCLE("圈", "圈住一句话"),
    UNDERLINE("线", "划一道"),
    ARROW("箭", "指过去"),
    STAR("星", "点一颗");

    companion object {
        fun of(name: String?): MarkKind = entries.firstOrNull { it.name == name } ?: CIRCLE
    }
}

/** 用户自己盖在画布上的标记。tone: 0 红笔 / 1 铅笔 / 2 彩笔 */
data class Mark(
    val id: String,
    val kind: MarkKind,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val rotation: Float = 0f,
    val tone: Int = 0,
    val seed: Long = 0L
)

/** 整块画布的可持久化状态。 */
data class BoardState(
    val cards: Map<String, ItemPlacement> = emptyMap(),
    val notes: Map<String, ItemPlacement> = emptyMap(),
    val marks: List<Mark> = emptyList(),
    val viewX: Float = 0f,
    val viewY: Float = 0f,
    val viewScale: Float = 1f
) {
    fun without(captureId: String): BoardState = copy(
        cards = cards - captureId,
        notes = notes - captureId
    )
}

/**
 * 画布状态的落盘。很小（几十 KB），不做数据库，直接一个 JSON。
 *
 * 与 CaptureStore 分开的理由：布局只在拖动结束、盖章、删标记时写，
 * 频率远低于记录本身，没必要塞进同一次全量重写。
 */
class BoardStore(context: Context) {

    private val file = File(context.filesDir, "board.json")
    private val lock = Any()

    fun load(): BoardState = synchronized(lock) {
        if (!file.exists()) return BoardState()
        runCatching {
            val root = JSONObject(file.readText())
            BoardState(
                cards = root.optJSONObject("cards").toPlacements(),
                notes = root.optJSONObject("notes").toPlacements(),
                marks = root.optJSONArray("marks").toMarks(),
                viewX = root.optJSONObject("view")?.optDouble("x", 0.0)?.toFloat() ?: 0f,
                viewY = root.optJSONObject("view")?.optDouble("y", 0.0)?.toFloat() ?: 0f,
                viewScale = root.optJSONObject("view")?.optDouble("s", 1.0)?.toFloat() ?: 1f
            )
        }.getOrDefault(BoardState())
    }

    fun save(state: BoardState) = synchronized(lock) {
        runCatching {
            val root = JSONObject()
            root.put("version", 1)
            root.put("cards", state.cards.toJson())
            root.put("notes", state.notes.toJson())
            root.put("marks", JSONArray().also { arr ->
                state.marks.forEach { mark ->
                    arr.put(JSONObject().apply {
                        put("id", mark.id)
                        put("kind", mark.kind.name)
                        put("x", mark.x.toDouble())
                        put("y", mark.y.toDouble())
                        put("w", mark.w.toDouble())
                        put("h", mark.h.toDouble())
                        put("r", mark.rotation.toDouble())
                        put("tone", mark.tone)
                        put("seed", mark.seed)
                    })
                }
            })
            root.put("view", JSONObject().apply {
                put("x", state.viewX.toDouble())
                put("y", state.viewY.toDouble())
                put("s", state.viewScale.toDouble())
            })
            file.writeText(root.toString())
        }
    }

    fun clear() = synchronized(lock) {
        runCatching { file.delete() }
        Unit
    }

    // ------------------------------------------------------------ JSON 转换

    private fun Map<String, ItemPlacement>.toJson(): JSONObject = JSONObject().also { obj ->
        forEach { (id, p) ->
            obj.put(id, JSONObject().apply {
                put("x", p.x.toDouble())
                put("y", p.y.toDouble())
                put("r", p.rotation.toDouble())
            })
        }
    }

    private fun JSONObject?.toPlacements(): Map<String, ItemPlacement> {
        if (this == null) return emptyMap()
        val out = LinkedHashMap<String, ItemPlacement>()
        keys().forEach { key ->
            val o = optJSONObject(key) ?: return@forEach
            out[key] = ItemPlacement(
                x = o.optDouble("x", 0.0).toFloat(),
                y = o.optDouble("y", 0.0).toFloat(),
                rotation = o.optDouble("r", 0.0).toFloat()
            )
        }
        return out
    }

    private fun JSONArray?.toMarks(): List<Mark> {
        if (this == null) return emptyList()
        val out = ArrayList<Mark>(length())
        for (i in 0 until length()) {
            val o = optJSONObject(i) ?: continue
            out += Mark(
                id = o.optString("id"),
                kind = MarkKind.of(o.optString("kind")),
                x = o.optDouble("x", 0.0).toFloat(),
                y = o.optDouble("y", 0.0).toFloat(),
                w = o.optDouble("w", 80.0).toFloat(),
                h = o.optDouble("h", 56.0).toFloat(),
                rotation = o.optDouble("r", 0.0).toFloat(),
                tone = o.optInt("tone", 0),
                seed = o.optLong("seed", 0L)
            )
        }
        return out
    }

    companion object {
        /** 卡片默认宽度（dp）。拍立得几何是 107×88，所以高度随之确定。 */
        const val CARD_W = 208f

        /** 记录里没存过位置时，按序号给一个松散的三列散布位 */
        fun defaultCard(index: Int, seed: Long): ItemPlacement {
            val col = index % 3
            val row = index / 3
            val jitterX = (splitMix(seed xor 0x9E3779B9L, col) - 0.5f) * 34f
            val jitterY = (splitMix(seed xor 0x85EBCA6BL, row + 7) - 0.5f) * 40f
            return ItemPlacement(
                x = 16f + col * 262f + jitterX,
                y = 92f + row * 432f + jitterY,
                rotation = TILT_PRESETS[index % TILT_PRESETS.size]
            )
        }

        /**
         * 便签默认贴在卡片下方偏右，留 4dp 缝。
         * 卡片节点自带 14dp 内边距，视觉上的卡面从 placement + 14 开始，
         * 所以这里的偏移要把这 14dp 算进去，否则会盖住下白边里的标题。
         */
        fun defaultNote(card: ItemPlacement, seed: Long): ItemPlacement {
            val dx = 30f + (splitMix(seed xor 0x27D4EB2FL, 3) - 0.5f) * 16f
            val dy = 14f + CARD_W * 1.216f + 34f
            return ItemPlacement(
                x = card.x + dx,
                y = card.y + dy,
                rotation = -card.rotation * 0.6f + 1.4f
            )
        }

        val TILT_PRESETS = floatArrayOf(-2.6f, 1.8f, -1.1f, 2.9f, -1.9f, 0.9f)

        /** 与 DecorRng.splitMix 同算法的本地副本，保持数据层不依赖 UI 包 */
        private fun splitMix(seed: Long, index: Int): Float {
            var z = seed + index * -0x61c8864680b583ebL
            z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
            z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
            z = z xor (z ushr 31)
            return ((z ushr 40).toInt() and 0xFFFFFF) / 16777216f
        }
    }
}

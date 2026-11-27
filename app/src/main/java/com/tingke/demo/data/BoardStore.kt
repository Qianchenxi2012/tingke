package com.tingke.demo.data

import android.content.Context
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

/** 整块画布的可持久化状态。 */
data class BoardState(
    val cards: Map<String, ItemPlacement> = emptyMap(),
    val notes: Map<String, ItemPlacement> = emptyMap(),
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
 * 与 CaptureStore 分开的理由：布局只在拖动结束、改视图时写，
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

    companion object {
        /** 卡片默认宽度（dp）。拍立得几何是 107×88，所以高度随之确定。 */
        const val CARD_W = 208f

        /** 卡片节点实际占位（含四周 14dp 外环 + 便签预留），用于排布避让 */
        const val NODE_W = CARD_W + 28f
        const val NODE_H = CARD_W * 1.216f + 28f + 130f

        /**
         * 按标签聚簇落位：新记录优先贴在"同标签旧卡片"周围，
         * 以质心为圆心按 5 圈 × 8 个方向找第一个不重叠的位置；
         * 半径逐圈变大，所以既不会挤在一起，也不会飘得太远。
         */
        fun placeNearTag(
            existing: List<ItemPlacement>,
            anchors: List<ItemPlacement>,
            index: Int,
            seed: Long
        ): ItemPlacement {
            fun free(x: Float, y: Float): Boolean = existing.none { p ->
                kotlin.math.abs(p.x - x) < NODE_W + 26f &&
                    kotlin.math.abs(p.y - y) < NODE_H + 34f
            }

            fun tilt(i: Int) = TILT_PRESETS[((i % TILT_PRESETS.size) + TILT_PRESETS.size) % TILT_PRESETS.size]

            if (anchors.isEmpty()) {
                // 没有同标签：顺着已有内容往下排，保持"新的一张贴在桌面下沿"
                val maxY = existing.maxOfOrNull { it.y } ?: 0f
                var y = maxY + NODE_H + 46f
                val x = (40f + (splitMix(seed, 1) - 0.5f) * 70f).coerceAtLeast(16f)
                while (!free(x, y)) y += 48f
                return ItemPlacement(x, y, tilt(index))
            }

            val cx = anchors.map { it.x }.average().toFloat()
            val cy = anchors.map { it.y }.average().toFloat()
            val radii = floatArrayOf(255f, 330f, 415f, 505f, 600f, 700f)

            for ((ring, r) in radii.withIndex()) {
                for (d in 0 until 8) {
                    val angle = Math.toRadians(((ring % 2) * 22.5 + d * 45.0 + (splitMix(seed, d + ring * 9) - 0.5) * 16).toDouble())
                    val x = (cx + kotlin.math.cos(angle).toFloat() * r * 1.18f).coerceAtLeast(16f)
                    val y = (cy + kotlin.math.sin(angle).toFloat() * r).coerceAtLeast(80f)
                    if (free(x, y)) return ItemPlacement(x, y, tilt(index + d))
                }
            }

            // 实在挤不下：退化成往下追加
            var y = (existing.maxOfOrNull { it.y } ?: 0f) + NODE_H + 46f
            var x = 30f
            while (!free(x, y)) {
                y += 52f
                x = 30f + (splitMix(seed, y.toInt()) - 0.5f) * 40f
            }
            return ItemPlacement(x.coerceAtLeast(16f), y, tilt(index))
        }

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

package com.tingke.demo.ui.deco

/**
 * 装饰绘制的确定性伪随机源。
 *
 * 页面重组（recomposition）时若使用 Random()，装饰的倾斜、撕边、抖动会每帧跳变；
 * 这里所有随机量都由「稳定 id + 序号」推导，同一输入永远得到同一输出。
 */

private val Gamma = 0x9E3779B97F4A7C15uL.toLong()
private val MixA = 0xBF58476D1CE4E5B9uL.toLong()
private val MixB = 0x94D049BB133111EBuL.toLong()

/** 全局唯一的四档倾斜角（单位：度）。不要在其他文件另起一份。 */
val Tilts = floatArrayOf(-3.1f, -1.8f, 1.2f, 2.6f)

/** splitmix64 简化版：同 seed+index 永远同结果 */
fun splitMix(seed: Long, index: Int): Float {
    var z = seed + Gamma * (index.toLong() + 1L)
    z = (z xor (z ushr 30)) * MixA
    z = (z xor (z ushr 27)) * MixB
    z = z xor (z ushr 31)
    // 取高 24 位，映射到 [0, 1)
    return (z ushr 40).toFloat() / 16_777_216f
}

/** 组合多个字段成一个 seed */
fun seedOf(vararg parts: Any?): Long {
    var h = -0x340D631B7BDDDCDBL // FNV-1a offset basis
    for (part in parts) {
        h = h xor (part?.hashCode()?.toLong() ?: 0x9E3779B9)
        h *= 0x100000001B3L
    }
    var z = h
    z = (z xor (z ushr 30)) * MixA
    z = (z xor (z ushr 27)) * MixB
    return z xor (z ushr 31)
}

/** 在四档倾斜里取一个（必须与 Tilts 常量一致） */
fun tiltOf(seed: Long): Float {
    val i = (splitMix(seed, 0) * Tilts.size).toInt().coerceIn(0, Tilts.lastIndex)
    return Tilts[i]
}

/** 从 list 里确定性取一个 */
fun <T> pick(list: List<T>, seed: Long, index: Int): T {
    require(list.isNotEmpty()) { "pick 需要非空列表" }
    val i = (splitMix(seed, index) * list.size).toInt().coerceIn(0, list.lastIndex)
    return list[i]
}

/** 装饰类型 */
enum class DecorKind { TAPE, SPARKLE, CANDY_DOTS, SEAL, TORN_EDGE, UNDERLINE }

/** 一屏装饰预算：超过 8 个就会变成“AI 堆叠感”，构建期直接拒绝。 */
data class DecorPlan(val items: List<DecorKind>) {
    init {
        require(items.size <= 8) { "一屏装饰不得超过 8 个，当前 ${items.size}" }
    }
}

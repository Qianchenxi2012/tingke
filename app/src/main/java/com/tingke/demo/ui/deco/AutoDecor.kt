package com.tingke.demo.ui.deco

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tingke.demo.ui.theme.tingkePalette
import kotlin.math.cos
import kotlin.math.sin

/**
 * 自动点缀。
 *
 * 和「用户自己盖章」的区别：这里的装饰由软件按记录 id 确定性生成，
 * 不占交互、不能拖、不抢视线——它只是让纸片看起来像被人随手贴过。
 *
 * 三条自我约束：
 *  1. 每条记录最多 1 个，且约三分之一刻意留白（满屏星星最像模板）；
 *  2. 只出现在纸片的 14dp 外环里，绝不压字；
 *  3. 全部由 splitMix(seed) 决定，重组、重启都不变。
 */
enum class DoodleShape { SPARKLE, DOTS, LEAF, HEART, RING }

private data class DoodleSpec(
    val shape: DoodleShape,
    val anchor: Alignment,
    val dx: Dp,
    val dy: Dp,
    val size: Dp,
    val rotation: Float,
    val colorSlot: Int,
    val alpha: Float
)

private fun specOf(
    seed: Long,
    chance: Float,
    minSize: Dp,
    maxSize: Dp,
    scale: Float,
    avoidEnds: Boolean = false
): DoodleSpec? {
    if (splitMix(seed, 1) > chance) return null
    val shape = DoodleShape.entries[(splitMix(seed, 2) * DoodleShape.entries.size).toInt()
        .coerceIn(0, DoodleShape.entries.size - 1)]
    val slot = (splitMix(seed, 3) * 4).toInt().coerceIn(0, 3)
    val anchor = when (if (avoidEnds && (slot == 0 || slot == 1)) 2 else slot) {
        0 -> Alignment.TopEnd
        1 -> Alignment.BottomEnd
        2 -> Alignment.CenterStart
        else -> Alignment.BottomStart
    }
    // 抖动 ±4dp，避免每张卡的点缀都卡在同一个角
    val jx = (splitMix(seed, 4) - 0.5f) * 8f
    val jy = (splitMix(seed, 5) - 0.5f) * 8f
    val size = (minSize.value + splitMix(seed, 6) * (maxSize.value - minSize.value)) * scale
    return DoodleSpec(
        shape = shape,
        anchor = anchor,
        dx = jx.dp,
        dy = jy.dp,
        size = size.dp,
        rotation = (splitMix(seed, 7) - 0.5f) * 40f,
        colorSlot = (splitMix(seed, 8) * 4).toInt().coerceIn(0, 3),
        alpha = 0.66f + splitMix(seed, 9) * 0.24f
    )
}

/** 卡片外环上的点缀。必须放在卡片节点那个「比纸大 28dp」的 Box 里。 */
@Composable
fun BoxScope.CardDoodle(seedKey: String, avoidEnds: Boolean = false) {
    val palette = tingkePalette
    val seed = seedOf(seedKey, "card-doodle")
    val spec = remember(seed, avoidEnds) {
        specOf(seed, chance = 0.72f, minSize = 16.dp, maxSize = 24.dp, scale = 1f, avoidEnds = avoidEnds)
    } ?: return

    // 往墨色里混一点：浅色主题里纯 primary 会糊得看不见，混墨后才像"压在纸上的颜料"
    val raw = when (spec.colorSlot) {
        0 -> palette.primary
        1 -> palette.secondary
        2 -> palette.accent
        else -> palette.quaternary
    }
    val color = lerp(raw, palette.ink, 0.32f)

    Canvas(
        Modifier
            .align(spec.anchor)
            .offset(x = spec.dx, y = spec.dy)
            .size(spec.size)
            .graphicsLayer { rotationZ = spec.rotation }
            .drawWithCache {
                val path = buildDoodle(spec.shape, size.width, size.height, seed)
                onDrawBehind { drawDoodle(spec.shape, path, color.copy(alpha = spec.alpha), size.minDimension) }
            }
    ) {}
}

/** 便签右上角的小点缀，比卡片上的更小更淡。 */
@Composable
fun BoxScope.NoteDoodle(seedKey: String) {
    val palette = tingkePalette
    val seed = seedOf(seedKey, "note-doodle")
    val spec = remember(seed) { specOf(seed, chance = 0.42f, minSize = 11.dp, maxSize = 14.dp, scale = 1f) } ?: return

    val base = if (spec.colorSlot % 2 == 0) palette.accent else palette.primary
    val color = lerp(base, palette.ink, 0.26f)

    Canvas(
        Modifier
            .align(Alignment.TopEnd)
            .offset(x = 5.dp, y = (-7).dp)
            .size(spec.size)
            .graphicsLayer { rotationZ = spec.rotation }
            .drawWithCache {
                val path = buildDoodle(spec.shape, size.width, size.height, seed)
                onDrawBehind { drawDoodle(spec.shape, path, color.copy(alpha = spec.alpha * 0.9f), size.minDimension) }
            }
    ) {}
}

// ---------------------------------------------------------------- 绘制

private fun buildDoodle(shape: DoodleShape, w: Float, h: Float, seed: Long): Path {
    val cx = w / 2f
    val cy = h / 2f
    val r = minOf(w, h) / 2f

    return when (shape) {
        DoodleShape.SPARKLE -> {
            // 四角星：四条向内凹的贝塞尔，控制点 0.18 让它不像菱形
            Path().apply {
                val k = r * 0.18f
                moveTo(cx, cy - r)
                cubicTo(cx + k, cy - k, cx + k, cy - k, cx + r, cy)
                cubicTo(cx + k, cy + k, cx + k, cy + k, cx, cy + r)
                cubicTo(cx - k, cy + k, cx - k, cy + k, cx - r, cy)
                cubicTo(cx - k, cy - k, cx - k, cy - k, cx, cy - r)
                close()
            }
        }

        DoodleShape.DOTS -> Path()

        DoodleShape.LEAF -> {
            Path().apply {
                moveTo(cx - r * 0.2f, cy + r * 0.9f)
                quadraticBezierTo(cx - r * 1.1f, cy - r * 0.1f, cx + r * 0.1f, cy - r * 0.95f)
                quadraticBezierTo(cx + r * 1.0f, cy + r * 0.1f, cx - r * 0.2f, cy + r * 0.9f)
                close()
            }
        }

        DoodleShape.HEART -> {
            Path().apply {
                moveTo(cx, cy + r * 0.85f)
                cubicTo(cx - r * 1.5f, cy - r * 0.1f, cx - r * 0.55f, cy - r * 1.25f, cx, cy - r * 0.35f)
                cubicTo(cx + r * 0.55f, cy - r * 1.25f, cx + r * 1.5f, cy - r * 0.1f, cx, cy + r * 0.85f)
                close()
            }
        }

        DoodleShape.RING -> {
            // 小圈：26 个点的手绘闭环，半径带 5% 抖动，收笔略过起点
            Path().apply {
                val steps = 26
                for (i in 0..steps) {
                    val t = i / steps.toFloat()
                    val angle = -0.4f + t * 1.06f * 2f * Math.PI.toFloat()
                    val wobble = 1f + (splitMix(seed xor 0x51ED270BL, i) - 0.5f) * 0.1f
                    val x = cx + cos(angle) * r * 0.92f * wobble
                    val y = cy + sin(angle) * r * 0.88f * wobble
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDoodle(
    shape: DoodleShape,
    path: Path,
    color: Color,
    unit: Float
) {
    val stroke = (unit * 0.10f).coerceIn(1.1f, 2.0f)
    when (shape) {
        DoodleShape.DOTS -> {
            val r1 = unit * 0.16f
            drawCircle(color.copy(alpha = color.alpha), radius = r1, center = Offset(unit * 0.30f, unit * 0.62f))
            drawCircle(color.copy(alpha = color.alpha * 0.78f), radius = r1 * 0.78f, center = Offset(unit * 0.62f, unit * 0.44f))
            drawCircle(color.copy(alpha = color.alpha * 0.56f), radius = r1 * 0.56f, center = Offset(unit * 0.84f, unit * 0.72f))
        }

        DoodleShape.LEAF -> {
            drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            // 叶脉
            drawLine(
                color = color.copy(alpha = color.alpha * 0.7f),
                start = Offset(unit * 0.44f, unit * 0.78f),
                end = Offset(unit * 0.56f, unit * 0.24f),
                strokeWidth = stroke * 0.8f,
                cap = StrokeCap.Round
            )
        }

        DoodleShape.RING -> drawPath(
            path, color, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        else -> drawPath(path, color)
    }
}

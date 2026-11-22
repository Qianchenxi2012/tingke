package com.tingke.demo.ui.deco

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.tingke.demo.data.Mark
import com.tingke.demo.data.MarkKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 用户自己盖的标记，全部用路径画，不用图片资源。
 *
 * 手写感来自三件事，缺一不可：
 * 1. 轮廓抖动 —— 每个采样点半径/位置带 ±3% 的确定性扰动；
 * 2. 两遍描边 —— 第二遍错位、更淡，像笔尖回了一下；
 * 3. 不闭合 —— 圈的终点故意越过起点一小段，手画圈不会严丝合缝。
 */
fun Modifier.handMark(mark: Mark, color: Color, canvasScale: Float = 1f): Modifier = drawWithCache {
    // 标记是「批注」，不该随画布缩小而消失：按缩放反向补偿，屏幕上恒为 2dp 左右
    val strokeWidth = (2.dp.toPx() / canvasScale.coerceAtLeast(0.2f))
        .coerceIn(1.8.dp.toPx(), 6.dp.toPx())
    val strokes = buildMark(mark, size.width, size.height, strokeWidth)
    onDrawBehind {
        strokes.forEach { (path, alpha) ->
            drawPath(
                path = path,
                color = color.copy(alpha = alpha),
                style = Stroke(
                    width = strokeWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

/** 返回「路径 + 透明度」的列表，按先后绘制 */
private fun buildMark(
    mark: Mark,
    w: Float,
    h: Float,
    stroke: Float
): List<Pair<Path, Float>> = when (mark.kind) {
    MarkKind.CIRCLE -> roughEllipse(w, h, mark.seed, stroke)
    MarkKind.UNDERLINE -> wobblyLine(w, h, mark.seed, stroke)
    MarkKind.ARROW -> arrow(w, h, mark.seed, stroke)
    MarkKind.STAR -> star(w, h, mark.seed, stroke)
}

private fun roughEllipse(w: Float, h: Float, seed: Long, stroke: Float): List<Pair<Path, Float>> {
    val cx = w / 2f
    val cy = h / 2f
    val rx = (w / 2f - stroke).coerceAtLeast(2f)
    val ry = (h / 2f - stroke).coerceAtLeast(2f)

    fun loop(radiusScale: Float, seedOffset: Int, startAngle: Float, turns: Float): Path {
        val path = Path()
        val steps = 34
        for (i in 0..steps) {
            val progress = i / steps.toFloat()
            val angle = startAngle + progress * turns * 2f * PI.toFloat()
            // 半径扰动 + 轻微椭圆度变化，模拟手腕的不稳
            val wobble = 1f + (splitMix(seed xor seedOffset.toLong(), i) - 0.5f) * 0.055f
            val squash = 1f + (splitMix(seed xor (seedOffset + 31).toLong(), i) - 0.5f) * 0.04f
            val x = cx + cos(angle) * rx * radiusScale * wobble
            val y = cy + sin(angle) * ry * radiusScale * squash
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        return path
    }

    return listOf(
        loop(1f, 11, startAngle = -0.34f, turns = 1.09f) to 0.82f,
        // 第二遍：略大、略淡、起笔角度不同，看着像回了一笔
        loop(1.035f, 71, startAngle = 0.18f, turns = 1.02f) to 0.34f
    )
}

private fun wobblyLine(w: Float, h: Float, seed: Long, stroke: Float): List<Pair<Path, Float>> {
    val inset = stroke
    val baseY = h * 0.58f

    fun pass(offsetY: Float, amp: Float, from: Float, to: Float, seedOffset: Int): Path {
        val path = Path()
        val steps = 26
        for (i in 0..steps) {
            val p = i / steps.toFloat()
            val x = from + (to - from) * p
            // 一条略上扬的线 + 抖动；手写线几乎不会水平
            val drift = -h * 0.10f * p
            val jitter = (splitMix(seed xor seedOffset.toLong(), i) - 0.5f) * amp
            val y = baseY + offsetY + drift + jitter
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        return path
    }

    return listOf(
        pass(0f, 2.2f, inset, w - inset, 13) to 0.80f,
        pass(1.6f, 1.4f, inset + w * 0.06f, w - inset - w * 0.03f, 59) to 0.30f
    )
}

private fun arrow(w: Float, h: Float, seed: Long, stroke: Float): List<Pair<Path, Float>> {
    val startX = stroke
    val startY = h * 0.74f
    val endX = w - stroke
    val endY = h * 0.30f
    val ctrlX = w * 0.46f
    val ctrlY = h * 0.86f

    val shaft = Path().apply {
        moveTo(startX, startY)
        quadraticBezierTo(ctrlX, ctrlY, endX, endY)
    }

    // 箭头方向取自控制点到终点，保证头是顺着杆子长出来的
    val angle = kotlin.math.atan2(endY - ctrlY, endX - ctrlX)
    val headLen = (w * 0.16f).coerceIn(9f, 22f)
    val spread = 0.46f

    val head = Path()
    head.moveTo(endX, endY)
    head.lineTo(
        endX - headLen * cos(angle - spread),
        endY - headLen * sin(angle - spread)
    )
    head.moveTo(endX, endY)
    head.lineTo(
        endX - headLen * cos(angle + spread),
        endY - headLen * sin(angle + spread)
    )

    // 起笔处补一小段回锋，像落笔时的顿点
    val tail = Path().apply {
        moveTo(startX - 1.5f, startY + 1f)
        lineTo(startX + w * 0.08f, startY - h * 0.06f)
    }

    return listOf(
        shaft to 0.80f,
        head to 0.80f,
        tail to 0.34f,
        shaft.toOffsetPathCopy(1.4f, 1.2f) to 0.28f
    )
}

private fun star(w: Float, h: Float, seed: Long, stroke: Float): List<Pair<Path, Float>> {
    val cx = w / 2f
    val cy = h / 2f
    val outer = (minOf(w, h) / 2f - stroke).coerceAtLeast(4f)
    val inner = outer * 0.42f

    fun build(radiusScale: Float, seedOffset: Int): Path {
        val path = Path()
        val points = 10
        for (i in 0..points) {
            val angle = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
            val radius = (if (i % 2 == 0) outer else inner) * radiusScale *
                (1f + (splitMix(seed xor seedOffset.toLong(), i) - 0.5f) * 0.08f)
            val x = cx + cos(angle) * radius
            val y = cy + sin(angle) * radius
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        return path
    }

    return listOf(
        build(1f, 17) to 0.78f,
        build(1.06f, 83) to 0.28f
    )
}

/** Path 没有平移 API，这里用一次矩阵变换生成错位副本 */
private fun Path.toOffsetPathCopy(dx: Float, dy: Float): Path {
    val copy = Path()
    copy.addPath(this, Offset(dx, dy))
    return copy
}

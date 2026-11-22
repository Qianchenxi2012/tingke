package com.tingke.demo.ui.deco

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * 散页装饰：彩带、红笔圈、网格纸。
 * 全部由 Canvas 画出，颜色由调用方传入，不依赖主题层。
 */

/** 网格纸：极淡的方格 + 每 5 条加深一次的横线。铺在页面背景上，不抢内容。 */
fun Modifier.gridPaper(
    line: Color,
    step: Dp = 26.dp,
    majorEvery: Int = 5
): Modifier = drawBehind {
    val stepPx = step.toPx()
    val minor = line.copy(alpha = 0.055f)
    val major = line.copy(alpha = 0.10f)

    var i = 0
    var x = 0f
    while (x <= size.width) {
        drawLine(if (i % majorEvery == 0) major else minor, Offset(x, 0f), Offset(x, size.height), 1f)
        x += stepPx
        i++
    }
    i = 0
    var y = 0f
    while (y <= size.height) {
        drawLine(if (i % majorEvery == 0) major else minor, Offset(0f, y), Offset(size.width, y), 1f)
        y += stepPx
        i++
    }
}

/** 彩带：一条带轻微起伏的纸带，右端做折角，像随手贴上去的拉花。 */
@Composable
fun Ribbon(
    modifier: Modifier = Modifier,
    color: Color,
    edgeColor: Color
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val amplitude = h * 0.16f
        val band = h * 0.30f
        val centerY = h / 2f

        fun center(x: Float) = centerY + sin(x / w * PI.toFloat() * 2f) * amplitude

        val path = Path()
        path.moveTo(0f, center(0f) - band)
        var x = 0f
        val stepPx = (w / 40f).coerceAtLeast(1f)
        while (x <= w) {
            path.lineTo(x, center(x) - band)
            x += stepPx
        }
        x = w
        while (x >= 0f) {
            path.lineTo(x, center(x) + band)
            x -= stepPx
        }
        path.close()

        drawPath(path, color.copy(alpha = 0.78f))

        // 上沿描一道深色，让纸带有一点厚度
        val topEdge = Path()
        topEdge.moveTo(0f, center(0f) - band)
        x = 0f
        while (x <= w) {
            topEdge.lineTo(x, center(x) - band)
            x += stepPx
        }
        drawPath(
            topEdge,
            edgeColor.copy(alpha = 0.35f),
            style = Stroke(width = 1f)
        )
    }
}

/** 红笔圈：两圈略微错位的椭圆，像用圆珠笔随手圈的。 */
@Composable
fun PenCircle(
    modifier: Modifier = Modifier,
    color: Color,
    seed: Long = 0L
) {
    Canvas(modifier) {
        val inset = size.minDimension * 0.06f
        val wobble = (splitMix(seed, 1) - 0.5f) * 0.12f

        rotate(degrees = (splitMix(seed, 2) - 0.5f) * 10f) {
            drawOval(
                color = color.copy(alpha = 0.55f),
                topLeft = Offset(inset, inset * 1.2f),
                size = Size(size.width - inset * 2f, size.height - inset * 2.2f),
                style = Stroke(width = 1.8.dp.toPx())
            )
            drawOval(
                color = color.copy(alpha = 0.32f),
                topLeft = Offset(inset * (1.6f + wobble), inset * 0.8f),
                size = Size(size.width - inset * 2.4f, size.height - inset * 1.8f),
                style = Stroke(width = 1.2.dp.toPx())
            )
        }
    }
}

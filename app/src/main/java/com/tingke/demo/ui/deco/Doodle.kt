package com.tingke.demo.ui.deco

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 手账装饰自绘组件集合。
 *
 * 约定：
 * - 颜色一律由调用方传入，不读取主题、不写死色值；
 * - 所有 Path 在 drawWithCache 内构建，只在尺寸变化时重建，不每帧 new；
 * - 倾斜只用 graphicsLayer.rotationZ，不用 Modifier.rotate（避免重新布局）。
 */

/** a) 和纸胶带：左端平切，右端（或反向）5 段锯齿撕口。 */
@Composable
fun Tape(
    modifier: Modifier = Modifier,
    width: Dp,
    height: Dp = 18.dp,
    color: Color,
    label: String? = null,
    labelColor: Color,
    tornOnRight: Boolean = true,
) {
    Box(
        modifier = modifier.width(width).height(height),
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = this.size.width
                    val h = this.size.height
                    val tooth = 1.2.dp.toPx()
                    val path = Path().apply {
                        if (tornOnRight) {
                            moveTo(0f, 0f)
                            lineTo(w, 0f)
                            for (i in 1..5) {
                                val x = if (i % 2 == 1) w + tooth else w - tooth
                                lineTo(x, h * i / 5f)
                            }
                            lineTo(0f, h)
                        } else {
                            moveTo(0f, 0f)
                            for (i in 1..5) {
                                val x = if (i % 2 == 1) tooth else -tooth
                                lineTo(x, h * i / 5f)
                            }
                            lineTo(w, h)
                            lineTo(w, 0f)
                        }
                        close()
                    }
                    val fiber = labelColor.copy(alpha = 0.05f)
                    val fiberWidth = 1.dp.toPx()
                    onDrawBehind {
                        drawPath(path, color.copy(alpha = 0.82f))
                        drawLine(fiber, Offset(w * 0.30f, 0f), Offset(w * 0.30f, h), fiberWidth)
                        drawLine(fiber, Offset(w * 0.70f, 0f), Offset(w * 0.70f, h), fiberWidth)
                    }
                }
        ) {}

        if (label != null) {
            Text(
                text = label,
                modifier = Modifier.padding(start = 8.dp),
                color = labelColor,
                fontSize = 9.sp,
                letterSpacing = 1.2.sp,
                maxLines = 1,
            )
        }
    }
}

/** b) 四角星：四条对称三次贝塞尔凹边，用于马卡龙主题的闪光点。 */
@Composable
fun Sparkle(
    modifier: Modifier = Modifier,
    size: Dp = 9.dp,
    color: Color,
    alpha: Float = 0.55f,
) {
    Canvas(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val w = this.size.width
                val h = this.size.height
                val cx = w / 2f
                val cy = h / 2f
                val r = minOf(w, h) / 2f
                val k = r * 0.18f
                val path = Path().apply {
                    moveTo(cx, cy - r)
                    cubicTo(cx + k, cy - k, cx + k, cy - k, cx + r, cy)
                    cubicTo(cx + k, cy + k, cx + k, cy + k, cx, cy + r)
                    cubicTo(cx - k, cy + k, cx - k, cy + k, cx - r, cy)
                    cubicTo(cx - k, cy - k, cx - k, cy - k, cx, cy - r)
                    close()
                }
                onDrawBehind { drawPath(path, color.copy(alpha = alpha)) }
            }
    ) {}
}

/** c) 糖果点：三颗递减圆点，小清新主题的呼吸空白。 */
@Composable
fun CandyDots(
    modifier: Modifier = Modifier,
    color: Color,
    dotDiameter: Dp = 5.dp,
) {
    val gap = 6.dp
    val totalWidth = dotDiameter * (1f + 0.75f + 0.56f) + gap * 2
    Canvas(
        modifier = modifier
            .width(totalWidth)
            .height(dotDiameter)
            .drawWithCache {
                val unit = dotDiameter.toPx()
                val gapPx = gap.toPx()
                val r1 = unit / 2f
                val r2 = unit * 0.75f / 2f
                val r3 = unit * 0.56f / 2f
                val cy = this.size.height / 2f
                val x1 = r1
                val x2 = r1 * 2f + gapPx + r2
                val x3 = x2 + r2 + gapPx + r3
                onDrawBehind {
                    drawCircle(color.copy(alpha = 0.38f), r1, Offset(x1, cy))
                    drawCircle(color.copy(alpha = 0.30f), r2, Offset(x2, cy))
                    drawCircle(color.copy(alpha = 0.22f), r3, Offset(x3, cy))
                }
            }
    ) {}
}

/** d) 朱文印章：双框 + 竖排二字，整体微斜，水粉主题的落款。 */
@Composable
fun Seal(
    modifier: Modifier = Modifier,
    text: String = "听刻",
    color: Color,
    size: Dp = 40.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = -8f },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val corner = 2.dp.toPx()
            val outerStroke = 1.5.dp.toPx()
            drawRoundRect(
                color = color.copy(alpha = 0.80f),
                topLeft = Offset(outerStroke / 2f, outerStroke / 2f),
                size = Size(w - outerStroke, h - outerStroke),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = outerStroke),
            )
            val inset = outerStroke + 2.dp.toPx()
            drawRoundRect(
                color = color.copy(alpha = 0.35f),
                topLeft = Offset(inset, inset),
                size = Size(w - inset * 2f, h - inset * 2f),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            text.trim().take(2).forEach { ch ->
                Text(
                    text = ch.toString(),
                    color = color.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    lineHeight = 12.sp,
                    fontFamily = FontFamily.Serif,
                    maxLines = 1,
                )
            }
        }
    }
}

/** e) 撕边：盖在纸片下沿，横向 10–14 段随机深度的折线。 */
@Composable
fun TornEdge(
    modifier: Modifier = Modifier,
    color: Color,
    seed: Long,
    height: Dp = 3.dp,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .drawWithCache {
                val w = this.size.width
                val h = this.size.height
                val segments = 10 + (splitMix(seed, 0) * 5f).toInt()
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w, 0f)
                    for (i in segments downTo 0) {
                        val x = w * i / segments
                        val depth = (0.8f + splitMix(seed, i + 1) * 1.4f).dp.toPx()
                        lineTo(x, depth.coerceAtMost(h))
                    }
                    close()
                }
                onDrawBehind { drawPath(path, color) }
            }
    ) {}
}

/** f) 手抖下划线：每 6dp 采样一次，纵向 ±0.8dp，二次贝塞尔连成一条不直的线。 */
@Composable
fun WobbleUnderline(
    modifier: Modifier = Modifier,
    color: Color,
    seed: Long = 0L,
    strokeWidth: Dp = 1.2.dp,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(strokeWidth + 2.dp)
            .drawWithCache {
                val w = this.size.width
                val cy = this.size.height / 2f
                val step = 6.dp.toPx()
                val amplitude = 0.8.dp.toPx()
                val path = Path()
                if (w > 0f) {
                    val samples = (w / step).toInt().coerceAtLeast(1)
                    var prevX = 0f
                    var prevY = cy + (splitMix(seed, 0) * 2f - 1f) * amplitude
                    path.moveTo(prevX, prevY)
                    for (i in 1..samples) {
                        val x = (i * step).coerceAtMost(w)
                        val y = cy + (splitMix(seed, i) * 2f - 1f) * amplitude
                        path.quadraticBezierTo((prevX + x) / 2f, prevY, x, y)
                        prevX = x
                        prevY = y
                    }
                }
                val stroke = strokeWidth.toPx()
                onDrawBehind {
                    drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
                }
            }
    ) {}
}

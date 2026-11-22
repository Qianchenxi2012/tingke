package com.tingke.demo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tingke.demo.data.Capture
import com.tingke.demo.media.TimeFmt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 手账：把记录摊开成一页纸。
 *
 * 设计取向：不做"列表"，做"贴满纸片的日记本"。
 * - 底色是暖白纸，带极淡的横向纸纹；
 * - 每条记录是一张略微倾斜的纸片，左上角压一条和平台同色的和纸胶带；
 * - 日期用手账页眉的方式分隔（大号衬线数字 + 虚线）；
 * - 时间是一条刻度线，像票根；感受是主角，用衬线字放大。
 */
@Composable
fun JournalScreen(vm: CaptureViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsState()
    var askClear by remember { mutableStateOf(false) }

    // 手账页永远是浅色纸，状态栏图标固定用深色
    SystemBarAppearance(darkIcons = true)

    val captures = state.captures
    val grouped = remember(captures) { groupByDay(captures) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Paper.bg)
            .drawBehind { paperTexture() }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().systemBarsPadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 48.dp)
        ) {
            item { TopBar(onBack) }
            item { JournalHead(captures) }

            if (captures.isEmpty()) {
                item { BlankPage(Modifier.fillParentMaxHeight(0.52f)) }
            } else {
                grouped.forEach { day ->
                    item(key = "day-${day.date}") { DayDivider(day.date, day.items.size) }
                    items(items = day.items, key = { it.id }) { capture ->
                        val index = captures.indexOfFirst { it.id == capture.id }
                        JournalEntry(
                            capture = capture,
                            no = (captures.size - index).coerceAtLeast(1),
                            tilt = TILTS[index % TILTS.size]
                        )
                    }
                }
                item { Footer(captures.size) { askClear = true } }
            }
        }
    }

    if (askClear) {
        AlertDialog(
            onDismissRequest = { askClear = false },
            containerColor = Paper.sheet,
            titleContentColor = Paper.ink,
            textContentColor = Paper.inkSoft,
            shape = RoundedCornerShape(8.dp),
            title = {
                Text(
                    "清空全部记录？",
                    fontFamily = FontFamily.Serif,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.5.sp
                )
            },
            text = {
                Text(
                    "这会删掉 ${captures.size} 条记录，无法恢复。",
                    fontFamily = FontFamily.Serif,
                    fontSize = 13.sp,
                    lineHeight = 21.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearCaptures()
                    askClear = false
                }) {
                    Text("清空", color = Paper.seal, fontFamily = FontFamily.SansSerif, fontSize = 13.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { askClear = false }) {
                    Text("算了", color = Paper.inkSoft, fontFamily = FontFamily.SansSerif, fontSize = 13.sp)
                }
            }
        )
    }
}

// ---------------------------------------------------------------- 页头

@Composable
private fun TopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.clickable(onClick = onBack).padding(vertical = 6.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹", fontFamily = FontFamily.Serif, fontSize = 22.sp, color = Paper.inkSoft)
            Spacer(Modifier.width(4.dp))
            Text(
                "回到记录",
                fontFamily = FontFamily.SansSerif,
                fontSize = 12.sp,
                color = Paper.inkSoft,
                letterSpacing = 0.5.sp
            )
        }
    }
}

@Composable
private fun JournalHead(captures: List<Capture>) {
    val monthLabel = remember(captures) {
        val newest = captures.firstOrNull() ?: return@remember "还没有记录"
        val date = newest.createdAt.toLocalDate()
        "${date.year} 年 ${date.monthValue} 月"
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "听刻手账",
                fontFamily = FontFamily.Serif,
                fontSize = 27.sp,
                fontWeight = FontWeight.Medium,
                color = Paper.ink,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(18.dp).height(1.dp).background(Paper.rule))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (captures.isEmpty()) monthLabel else "$monthLabel · 共 ${captures.size} 条",
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                    color = Paper.inkFaint,
                    letterSpacing = 0.4.sp
                )
            }
        }
        SealStamp()
    }
}

/** 朱文印章：竖排两字，微旋转，模拟盖上去的样子 */
@Composable
private fun SealStamp() {
    Box(
        modifier = Modifier
            .rotate(-8f)
            .border(1.5.dp, Paper.seal.copy(alpha = 0.75f), RoundedCornerShape(3.dp))
            .padding(horizontal = 5.dp, vertical = 4.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "听",
                fontFamily = FontFamily.Serif,
                fontSize = 13.sp,
                color = Paper.seal.copy(alpha = 0.85f),
                lineHeight = 14.sp
            )
            Text(
                "刻",
                fontFamily = FontFamily.Serif,
                fontSize = 13.sp,
                color = Paper.seal.copy(alpha = 0.85f),
                lineHeight = 14.sp
            )
        }
    }
}

// ---------------------------------------------------------------- 日期分隔

@Composable
private fun DayDivider(date: LocalDate, count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text = "%02d.%02d".format(date.monthValue, date.dayOfMonth),
            fontFamily = FontFamily.Serif,
            fontSize = 19.sp,
            fontWeight = FontWeight.Medium,
            color = Paper.ink,
            letterSpacing = 0.5.sp
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = weekday(date),
            fontFamily = FontFamily.SansSerif,
            fontSize = 10.sp,
            color = Paper.inkFaint,
            modifier = Modifier.padding(bottom = 3.dp)
        )
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .weight(1f)
                .padding(bottom = 5.dp)
                .height(1.dp)
                .drawBehind {
                    drawLine(
                        color = Paper.inkFaint.copy(alpha = 0.75f),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, 0f),
                        strokeWidth = 1.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 3f))
                    )
                }
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "$count 条",
            fontFamily = FontFamily.SansSerif,
            fontSize = 10.sp,
            color = Paper.inkFaint,
            modifier = Modifier.padding(bottom = 2.dp)
        )
    }
}

// ---------------------------------------------------------------- 纸片

@Composable
private fun JournalEntry(capture: Capture, no: Int, tilt: Float) {
    val tapeColor = tapeColorOf(capture.platformLabel)

    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        // 垫在下面的那张纸：铺满整宽，颜色更深、角度略歪，
        // 由于上面的卡片右下各内缩了几 dp，会露出一条边，形成"叠了两张"的厚度感
        Box(
            Modifier
                .matchParentSize()
                .rotate(tilt + 1.4f)
                .background(Paper.sheetBack, RoundedCornerShape(3.dp))
        )

        Column(
            Modifier
                .fillMaxWidth()
                .padding(end = 8.dp, bottom = 7.dp)
                .rotate(tilt)
                .shadow(2.dp, RoundedCornerShape(3.dp), clip = false)
                .background(Paper.sheet, RoundedCornerShape(3.dp))
                .border(0.5.dp, Paper.edge, RoundedCornerShape(3.dp))
                .padding(start = 15.dp, end = 15.dp, top = 20.dp, bottom = 13.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = capture.title,
                        fontFamily = FontFamily.Serif,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        color = Paper.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = buildString {
                            capture.creator?.let { append(it).append("   ") }
                            append(capture.createdAt.toClockText())
                        },
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 10.sp,
                        color = Paper.inkFaint,
                        letterSpacing = 0.3.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "No." + no.toString().padStart(2, '0'),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    color = Paper.inkFaint.copy(alpha = 0.8f)
                )
            }

            Spacer(Modifier.height(11.dp))
            TimeRuler(capture)
            Spacer(Modifier.height(11.dp))

            if (capture.note.isNotBlank()) {
                Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(
                        Modifier
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(Paper.seal.copy(alpha = 0.55f), RoundedCornerShape(1.dp))
                    )
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = capture.note,
                        fontFamily = FontFamily.Serif,
                        fontSize = 15.sp,
                        lineHeight = 24.sp,
                        color = Paper.ink,
                        letterSpacing = 0.3.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 1.dp)
                    )
                }
            } else {
                Text(
                    text = "（没有留下文字）",
                    fontFamily = FontFamily.Serif,
                    fontSize = 12.sp,
                    color = Paper.inkFaint
                )
            }

            if (capture.segmentStartMs != null && capture.segmentEndMs != null) {
                Spacer(Modifier.height(9.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(3.dp).background(Paper.inkSoft, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "片段 " + TimeFmt.range(capture.segmentStartMs, capture.segmentEndMs),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        color = Paper.inkSoft
                    )
                }
            }
        }

        // 和纸胶带：压在纸片左上角，只覆盖边框，不压到标题
        Tape(capture.platformLabel, tapeColor, Modifier.offset(x = 6.dp, y = (-10).dp))
    }
}

@Composable
private fun Tape(label: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .rotate(-3.5f)
            .background(color.copy(alpha = 0.82f), RoundedCornerShape(1.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.SansSerif,
            fontSize = 9.sp,
            color = Paper.ink.copy(alpha = 0.72f),
            letterSpacing = 1.2.sp
        )
    }
}

/** 像票根上的刻度：一条细线，已播放段加粗并带一个墨点 */
@Composable
private fun TimeRuler(capture: Capture) {
    val hasDuration = capture.durationMs > 0
    val fraction = if (hasDuration) {
        (capture.positionMs.toFloat() / capture.durationMs).coerceIn(0f, 1f)
    } else 0f

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = TimeFmt.clock(capture.positionMs),
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = Paper.inkSoft
        )
        Box(
            Modifier
                .weight(1f)
                .padding(horizontal = 9.dp)
                .height(8.dp)
                .drawBehind {
                    val y = size.height / 2f
                    drawLine(Paper.rule, Offset(0f, y), Offset(size.width, y), 1f)
                    if (hasDuration && fraction > 0f) {
                        val end = size.width * fraction
                        drawLine(Paper.ink.copy(alpha = 0.75f), Offset(0f, y), Offset(end, y), 2f)
                        drawCircle(Paper.ink.copy(alpha = 0.85f), radius = 2.2.dp.toPx(), center = Offset(end, y))
                    }
                    if (!hasDuration) {
                        drawCircle(Paper.inkFaint, radius = 1.6.dp.toPx(), center = Offset(size.width - 2.dp.toPx(), y))
                    }
                }
        )
        Text(
            text = if (hasDuration) TimeFmt.clock(capture.durationMs) else "未知",
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = Paper.inkFaint
        )
    }
}

// ---------------------------------------------------------------- 空页 / 页尾

@Composable
private fun BlankPage(modifier: Modifier = Modifier) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 26.dp)
            .then(modifier)
            .drawBehind {
                drawRoundRect(
                    color = Paper.rule,
                    cornerRadius = CornerRadius(5.dp.toPx()),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 7f))
                    )
                )
            },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "这一页还是空白",
            fontFamily = FontFamily.Serif,
            fontSize = 17.sp,
            color = Paper.inkSoft,
            letterSpacing = 1.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "在播放页写下第一条，它就会出现在这里",
            fontFamily = FontFamily.SansSerif,
            fontSize = 11.sp,
            color = Paper.inkFaint
        )
    }
}

@Composable
private fun Footer(count: Int, onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(26.dp).height(1.dp).background(Paper.rule))
            Spacer(Modifier.width(10.dp))
            Text(
                "共 $count 条 · 一直都在",
                fontFamily = FontFamily.Serif,
                fontSize = 11.sp,
                color = Paper.inkFaint
            )
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(26.dp).height(1.dp).background(Paper.rule))
        }
        Spacer(Modifier.height(14.dp))
        TextButton(onClick = onClear) {
            Text(
                "清空全部记录",
                fontFamily = FontFamily.SansSerif,
                fontSize = 10.sp,
                color = Paper.inkFaint.copy(alpha = 0.8f)
            )
        }
    }
}

// ---------------------------------------------------------------- 纸张 / 工具

private object Paper {
    val bg = Color(0xFFF4EEE1)
    val sheet = Color(0xFFFDFAF2)
    val sheetBack = Color(0xFFE7DBC1)
    val edge = Color(0xFFE2D6BE)
    val ink = Color(0xFF2F2A24)
    val inkSoft = Color(0xFF6E6558)
    val inkFaint = Color(0xFF9C9283)
    val rule = Color(0xFFD8CCB2)
    val seal = Color(0xFFB23A2E)
}

private val TILTS = listOf(-2.2f, 1.4f, -1.0f, 2.2f, -1.6f, 0.8f)

private fun DrawScope.paperTexture() {
    val step = 7.dp.toPx()
    var y = 0f
    while (y <= size.height) {
        drawLine(
            color = Paper.ink.copy(alpha = 0.022f),
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1f
        )
        y += step
    }
}

private fun tapeColorOf(platform: String): Color = when {
    platform.contains("B站") -> Color(0xFFF0C2CE)
    platform.contains("网易云") -> Color(0xFFEFC3BA)
    platform.contains("QQ") -> Color(0xFFCCE0BE)
    platform.contains("酷狗") || platform.contains("酷我") -> Color(0xFFC9D9EC)
    else -> Color(0xFFE4D9C0)
}

private data class DayGroup(val date: LocalDate, val items: List<Capture>)

private fun groupByDay(captures: List<Capture>): List<DayGroup> =
    captures
        .groupBy { it.createdAt.toLocalDate() }
        .map { (date, items) -> DayGroup(date, items.sortedByDescending { it.createdAt }) }
        .sortedByDescending { it.date }

private fun Long.toLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

private fun Long.toClockText(): String =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm"))

private fun weekday(date: LocalDate): String = when (date.dayOfWeek.value) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    else -> "周日"
}

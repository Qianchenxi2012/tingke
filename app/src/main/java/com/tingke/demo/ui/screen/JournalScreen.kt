package com.tingke.demo.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tingke.demo.data.Capture
import com.tingke.demo.ui.CaptureViewModel
import com.tingke.demo.ui.UiState
import com.tingke.demo.ui.card.NoteStrip
import com.tingke.demo.ui.card.PolaroidCard
import com.tingke.demo.ui.card.PolaroidModel
import com.tingke.demo.ui.component.SectionLabel
import com.tingke.demo.ui.deco.CandyDots
import com.tingke.demo.ui.deco.Seal
import com.tingke.demo.ui.deco.Sparkle
import com.tingke.demo.ui.deco.Tilts
import com.tingke.demo.ui.theme.TingkeShapes
import com.tingke.demo.ui.theme.TingkeThemeId
import com.tingke.demo.ui.theme.TingkeType
import com.tingke.demo.ui.theme.tingkePalette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun JournalScreen(
    state: UiState,
    vm: CaptureViewModel,
    listState: LazyListState,
    modifier: Modifier = Modifier
) {
    val palette = tingkePalette
    val captures = state.captures
    val grouped = remember(captures) { groupByDay(captures) }
    var askClear by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.paper)
            .systemBarsPadding(),
        state = listState,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 32.dp)
    ) {
        item { JournalHead(captures) }

        if (captures.isEmpty()) {
            item { BlankPage() }
        } else {
            grouped.forEach { day ->
                item(key = "day-${day.date}") { DayDivider(day.date, day.items.size) }
                items(items = day.items, key = { it.id }) { capture ->
                    val index = captures.indexOfFirst { it.id == capture.id }
                    JournalEntry(
                        capture = capture,
                        number = (captures.size - index).coerceAtLeast(1),
                        index = index
                    )
                }
            }
            item { Footer(captures.size) { askClear = true } }
        }
    }

    if (askClear) {
        AlertDialog(
            onDismissRequest = { askClear = false },
            containerColor = palette.sheet,
            titleContentColor = palette.ink,
            textContentColor = palette.inkSoft,
            shape = TingkeShapes.Card,
            title = { Text("清空全部记录？", style = TingkeType.Sub) },
            text = { Text("这会删掉 ${captures.size} 条记录，连同封面，无法恢复。", style = TingkeType.Body) },
            confirmButton = {
                Text(
                    text = "清空",
                    modifier = Modifier.clickable {
                        vm.clearCaptures()
                        askClear = false
                    }.padding(8.dp),
                    style = TingkeType.Body.copy(fontSize = 13.sp),
                    color = palette.seal
                )
            },
            dismissButton = {
                Text(
                    text = "算了",
                    modifier = Modifier.clickable { askClear = false }.padding(8.dp),
                    style = TingkeType.Body.copy(fontSize = 13.sp),
                    color = palette.inkSoft
                )
            }
        )
    }
}

@Composable
private fun JournalHead(captures: List<Capture>) {
    val palette = tingkePalette
    val monthLabel = remember(captures) {
        val newest = captures.firstOrNull() ?: return@remember "还没有记录"
        val date = newest.createdAt.toLocalDate()
        "${date.year} 年 ${date.monthValue} 月 · 共 ${captures.size} 条"
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("手账", style = TingkeType.Display, color = palette.ink)
            Spacer(Modifier.height(6.dp))
            SectionLabel(monthLabel)
        }
        when (palette.id) {
            TingkeThemeId.MACARON -> Sparkle(color = palette.accent, size = 16.dp)
            TingkeThemeId.FRESH -> CandyDots(color = palette.secondary)
            TingkeThemeId.GOUACHE -> Seal(text = "听刻", color = palette.seal, size = 34.dp)
        }
    }
}

@Composable
private fun DayDivider(date: LocalDate, count: Int) {
    val palette = tingkePalette
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text = "%02d.%02d".format(date.monthValue, date.dayOfMonth),
            style = TingkeType.Sub,
            color = palette.ink
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = weekday(date),
            style = TingkeType.Body.copy(fontSize = 10.sp),
            color = palette.inkFaint,
            modifier = Modifier.padding(bottom = 3.dp)
        )
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier
                .weight(1f)
                .padding(bottom = 6.dp)
                .height(1.dp)
                .drawBehind {
                    drawLine(
                        color = palette.inkFaint.copy(alpha = 0.55f),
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
            style = TingkeType.Meta,
            color = palette.inkFaint,
            modifier = Modifier.padding(bottom = 2.dp)
        )
    }
}

@Composable
private fun JournalEntry(capture: Capture, number: Int, index: Int) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cardWidth = maxWidth * 0.64f
        val indent = if (index % 2 == 0) 0.dp else 22.dp

        Column(Modifier.padding(start = indent, top = 8.dp, bottom = 18.dp)) {
            PolaroidCard(
                model = PolaroidModel(
                    title = capture.title,
                    creator = capture.creator,
                    platform = capture.platformLabel,
                    number = number,
                    positionMs = capture.positionMs,
                    durationMs = capture.durationMs,
                    coverFile = capture.coverFile,
                    seedKey = capture.id
                ),
                width = cardWidth,
                tilt = Tilts[index % Tilts.size]
            )
            if (capture.note.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                NoteStrip(
                    note = capture.note,
                    modifier = Modifier.padding(start = 18.dp).width(cardWidth * 0.92f),
                    tilt = -Tilts[index % Tilts.size] * 0.5f,
                    seedKey = capture.id
                )
            }
            if (capture.segmentStartMs != null && capture.segmentEndMs != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "片段 " + com.tingke.demo.media.TimeFmt.range(
                        capture.segmentStartMs,
                        capture.segmentEndMs
                    ),
                    style = TingkeType.Meta,
                    color = tingkePalette.inkFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BlankPage() {
    val palette = tingkePalette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
            .height(300.dp)
            .drawBehind {
                drawRoundRect(
                    color = palette.rule,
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
        Text("这一页还空着", style = TingkeType.Sub, color = palette.inkSoft)
        Spacer(Modifier.height(8.dp))
        Text(
            "在播放页写下第一条，它就会贴在这里",
            style = TingkeType.Body,
            color = palette.inkFaint
        )
    }
}

@Composable
private fun Footer(count: Int, onClear: () -> Unit) {
    val palette = tingkePalette
    Column(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(24.dp).height(1.dp).background(palette.rule))
            Spacer(Modifier.width(10.dp))
            Text("共 $count 条", style = TingkeType.Sub.copy(fontSize = 12.sp), color = palette.inkFaint)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(24.dp).height(1.dp).background(palette.rule))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "清空全部记录",
            modifier = Modifier.clickable(onClick = onClear).padding(8.dp),
            style = TingkeType.Body.copy(fontSize = 10.sp),
            color = palette.inkFaint
        )
    }
}

private data class DayGroup(val date: LocalDate, val items: List<Capture>)

private fun groupByDay(captures: List<Capture>): List<DayGroup> =
    captures
        .groupBy { it.createdAt.toLocalDate() }
        .map { (date, items) -> DayGroup(date, items.sortedByDescending { it.createdAt }) }
        .sortedByDescending { it.date }

private fun Long.toLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

private fun weekday(date: LocalDate): String = when (date.dayOfWeek.value) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    else -> "周日"
}

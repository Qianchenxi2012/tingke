package com.tingke.demo.ui.screen

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.tingke.demo.data.Capture
import com.tingke.demo.ui.theme.TingkeShapes
import com.tingke.demo.ui.theme.TingkeType
import com.tingke.demo.ui.theme.tingkePalette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val MONTH_DAY = DateTimeFormatter.ofPattern("MM.dd")

private data class DayStack(
    val date: LocalDate,
    val items: List<Capture>,
    val tags: List<String>
)

/**
 * 时光机：把记录按天摞成一叠"标签页"，越新的越靠上、越靠右。
 * 点某一天即把画布筛到那天，再点一次取消。
 */
@Composable
fun TimeMachineDialog(
    captures: List<Capture>,
    selected: LocalDate?,
    onPick: (LocalDate?) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = tingkePalette
    val days = remember(captures) {
        captures.groupBy { it.createdAt.toLocalDate() }
            .map { (date, items) ->
                DayStack(
                    date = date,
                    items = items.sortedByDescending { it.createdAt },
                    tags = items.flatMap { it.tags }.distinct().take(4)
                )
            }
            .sortedByDescending { it.date }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 340.dp)
                .shadow(6.dp, TingkeShapes.Card, clip = false)
                .background(palette.sheet, TingkeShapes.Card)
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("时光机", style = TingkeType.Display.copy(fontSize = 21.sp), color = palette.ink)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${days.size} 天 · ${captures.size} 条",
                        style = TingkeType.Meta,
                        color = palette.inkFaint
                    )
                }
                if (selected != null) {
                    Text(
                        text = "看全部",
                        modifier = Modifier.clickable { onPick(null) }.padding(6.dp),
                        style = TingkeType.Label.copy(fontSize = 11.sp),
                        color = palette.accent
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Column(
                Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                days.forEachIndexed { index, day ->
                    val isSelected = selected == day.date
                    DayTab(
                        day = day,
                        index = index,
                        selected = isSelected,
                        onClick = { onPick(if (isSelected) null else day.date) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "点一天，画布只留下那天的纸片；再点一次回到全部",
                style = TingkeType.Body.copy(fontSize = 10.sp),
                color = palette.inkFaint
            )
        }
    }
}

@Composable
private fun DayTab(day: DayStack, index: Int, selected: Boolean, onClick: () -> Unit) {
    val palette = tingkePalette
    // 每层往右错一点、往下压一点，形成"一叠"的错觉
    val indent = (index % 4) * 7
    var expanded by remember(day.date) { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = indent.dp)
            .graphicsLayer { rotationZ = if (selected) 0f else ((index % 3) - 1) * 0.5f }
            .shadow(if (selected) 3.dp else 1.dp, TingkeShapes.Paper, clip = false)
            .background(
                if (selected) palette.paper else palette.sheet,
                TingkeShapes.Paper
            )
            .clickable {
                expanded = !expanded
                onClick()
            }
            .animateContentSize(tween(320, easing = FastOutSlowInEasing))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 左侧用一条"页签"颜色区分月份内序号
        Box(
            Modifier
                .width(3.dp)
                .height(26.dp)
                .background(
                    if (selected) palette.accent else palette.rule,
                    TingkeShapes.Paper
                )
        )
        Spacer(Modifier.width(10.dp))

        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = day.date.format(MONTH_DAY),
                    style = TingkeType.Sub.copy(fontSize = 16.sp),
                    color = palette.ink
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = weekdayOf(day.date),
                    style = TingkeType.Meta,
                    color = palette.inkFaint
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${day.items.size} 条",
                    style = TingkeType.Meta,
                    color = palette.inkFaint
                )
            }

            if (day.tags.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = day.tags.joinToString("  ") { "#" + it },
                    style = TingkeType.Label.copy(fontSize = 9.sp),
                    color = palette.inkSoft,
                    maxLines = 1
                )
            }

            if (expanded) {
                Spacer(Modifier.height(6.dp))
                day.items.take(4).forEach { item ->
                    Text(
                        text = "· " + (item.note.ifBlank { item.title }),
                        style = TingkeType.Body.copy(fontSize = 11.sp),
                        color = palette.inkSoft,
                        maxLines = 1
                    )
                }
                if (day.items.size > 4) {
                    Text(
                        text = "… 还有 ${day.items.size - 4} 条",
                        style = TingkeType.Meta,
                        color = palette.inkFaint
                    )
                }
            }
        }
    }
}

internal fun Long.toLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

internal fun weekdayOf(date: LocalDate): String = when (date.dayOfWeek.value) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    else -> "周日"
}

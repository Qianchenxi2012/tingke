package com.tingke.demo.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tingke.demo.data.Capture
import com.tingke.demo.ui.deco.Seal
import com.tingke.demo.ui.deco.Sparkle
import com.tingke.demo.ui.deco.Tape
import com.tingke.demo.ui.deco.WobbleUnderline
import com.tingke.demo.ui.theme.TingkeShapes
import com.tingke.demo.ui.theme.TingkeType
import com.tingke.demo.ui.theme.tingkePalette
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DAY_LABEL = DateTimeFormatter.ofPattern("MM.dd")

private data class PosterStats(
    val total: Int,
    val days: Int,
    val rangeLabel: String,
    val noteCount: Int,
    val creators: List<Pair<String, Int>>,
    val tags: List<Pair<String, Int>>,
    val slots: List<Int>,
    val platforms: List<Pair<String, Int>>,
    val peakLabel: String
)

private fun buildStats(all: List<Capture>): PosterStats {
    val sorted = all.sortedByDescending { it.createdAt }
    val window = if (sorted.size >= 3) sorted.take(40) else sorted
    val dates = window.map { it.createdAt.toLocalDate() }.distinct().sorted()

    val creators = window.mapNotNull { it.creator?.takeIf { c -> c.isNotBlank() } }
        .groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.take(3)
        .map { it.key to it.value }

    val tags = window.flatMap { it.tags }
        .groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.take(4)
        .map { it.key to it.value }

    val slots = IntArray(4)
    window.forEach {
        val hour = java.time.Instant.ofEpochMilli(it.createdAt)
            .atZone(java.time.ZoneId.systemDefault()).hour
        slots[when (hour) {
            in 0..5 -> 0
            in 6..11 -> 1
            in 12..17 -> 2
            else -> 3
        }]++
    }

    val platforms = window.groupingBy { it.platformLabel }.eachCount()
        .entries.sortedByDescending { it.value }.take(3)
        .map { it.key to it.value }

    val peak = listOf("凌晨", "上午", "下午", "夜晚")[slots.indices.maxByOrNull { slots[it] } ?: 3]

    return PosterStats(
        total = window.size,
        days = dates.size,
        rangeLabel = if (dates.isEmpty()) "—"
        else "${dates.first().format(DAY_LABEL)} — ${dates.last().format(DAY_LABEL)}",
        noteCount = window.count { it.note.isNotBlank() },
        creators = creators,
        tags = tags,
        slots = slots.toList(),
        platforms = platforms,
        peakLabel = peak
    )
}

/**
 * 海报页：把最近的记录压成一张可以看的海报。
 * 所有数字与条形都随进入动画一起长出来，切换到这个标签时会重放一次。
 */
@Composable
fun PosterScreen(
    captures: List<Capture>,
    modifier: Modifier = Modifier
) {
    val palette = tingkePalette
    val stats = remember(captures) { buildStats(captures) }
    var entered by remember(captures) { mutableStateOf(false) }

    LaunchedEffect(captures) {
        entered = false
        delay(60)
        entered = true
    }

    Column(
        modifier
            .fillMaxSize()
            .background(palette.paper)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(18.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("海报", style = TingkeType.Display, color = palette.ink)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "最近的耳朵，压成一张纸",
                    style = TingkeType.Body.copy(fontSize = 11.sp),
                    color = palette.inkFaint
                )
            }
            Sparkle(color = palette.accent, size = 14.dp)
        }

        Spacer(Modifier.height(14.dp))

        if (stats.total == 0) {
            EmptyPoster()
            Spacer(Modifier.height(30.dp))
            return@Column
        }

        PosterSheet(stats = stats, entered = entered)

        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun PosterSheet(stats: PosterStats, entered: Boolean) {
    val palette = tingkePalette
    val total by animateIntAsState(
        targetValue = if (entered) stats.total else 0,
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "total"
    )

    Box(
        Modifier
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(3.dp), clip = false)
            .background(palette.sheet, RoundedCornerShape(3.dp))
            .border(0.5.dp, palette.edge, RoundedCornerShape(3.dp))
    ) {
        // 四角胶带
        Tape(
            modifier = Modifier.align(Alignment.TopStart).padding(start = 10.dp).graphicsLayerRotate(-6f),
            width = 54.dp,
            color = palette.tapes[0].copy(alpha = 0.9f),
            labelColor = palette.ink
        )
        Tape(
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 10.dp).graphicsLayerRotate(5f),
            width = 54.dp,
            color = palette.tapes[1].copy(alpha = 0.9f),
            labelColor = palette.ink
        )

        Column(Modifier.padding(horizontal = 20.dp, vertical = 34.dp)) {
            // ---- 抬头 ----
            Reveal(entered, 0) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "听刻 · 最近",
                        style = TingkeType.Label.copy(fontSize = 10.sp, letterSpacing = 2.sp),
                        color = palette.inkFaint
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = stats.rangeLabel,
                        style = TingkeType.Meta.copy(fontSize = 10.sp),
                        color = palette.inkFaint
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // ---- 大数字 ----
            Reveal(entered, 70) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = total.toString(),
                        style = TingkeType.Display.copy(fontSize = 76.sp),
                        color = palette.ink
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.padding(bottom = 14.dp)) {
                        Text("条", style = TingkeType.Sub.copy(fontSize = 15.sp), color = palette.ink)
                        Text(
                            "${stats.days} 天",
                            style = TingkeType.Meta.copy(fontSize = 10.sp),
                            color = palette.inkFaint
                        )
                    }
                }
            }

            Reveal(entered, 130) {
                Text(
                    text = "把 ${stats.noteCount} 个瞬间写成了字，最常出现在${stats.peakLabel}。",
                    style = TingkeType.Body.copy(fontSize = 12.sp, lineHeight = 19.sp),
                    color = palette.inkSoft
                )
                Spacer(Modifier.height(8.dp))
                WobbleUnderline(
                    modifier = Modifier.fillMaxWidth(0.5f).height(3.dp),
                    color = palette.accent.copy(alpha = 0.5f),
                    seed = 77L
                )
            }

            Spacer(Modifier.height(22.dp))

            // ---- 听得最多的人 ----
            SectionTitle("听得最多的人", entered, 190)
            stats.creators.forEachIndexed { index, (name, count) ->
                Reveal(entered, 210 + index * 70) {
                    RankRow(
                        rank = index + 1,
                        name = name,
                        count = count,
                        max = stats.creators.first().second,
                        delay = 300 + index * 80
                    )
                }
            }
            if (stats.creators.isEmpty()) {
                Reveal(entered, 210) {
                    Text("这几条没带歌手信息", style = TingkeType.Body.copy(fontSize = 11.sp), color = palette.inkFaint)
                }
            }

            Spacer(Modifier.height(20.dp))

            // ---- 标签 ----
            SectionTitle("常贴的标签", entered, 330)
            Reveal(entered, 350) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    stats.tags.take(3).forEach { (tag, count) ->
                        Row(
                            Modifier
                                .background(palette.tapes[2].copy(alpha = 0.75f), TingkeShapes.Paper)
                                .padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "#$tag",
                                style = TingkeType.Label.copy(fontSize = 10.sp),
                                color = palette.ink
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("$count", style = TingkeType.Meta.copy(fontSize = 9.sp), color = palette.inkSoft)
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // ---- 时段 ----
            SectionTitle("什么时候听", entered, 410)
            Reveal(entered, 430) {
                SlotChart(stats.slots, entered)
            }

            Spacer(Modifier.height(20.dp))

            // ---- 平台 ----
            SectionTitle("在哪儿听", entered, 500)
            stats.platforms.forEachIndexed { index, (label, count) ->
                Reveal(entered, 520 + index * 60) {
                    RankRow(
                        rank = 0,
                        name = label,
                        count = count,
                        max = stats.platforms.first().second,
                        delay = 460 + index * 70
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            Reveal(entered, 620) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(0.5.dp).background(palette.rule))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = LocalDate.now().format(DAY_LABEL),
                        style = TingkeType.Meta.copy(fontSize = 9.sp),
                        color = palette.inkFaint
                    )
                    Spacer(Modifier.width(10.dp))
                    Seal(text = "听刻", color = palette.seal, size = 30.dp)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, entered: Boolean, delayMs: Int) {
    val palette = tingkePalette
    Reveal(entered, delayMs) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = text,
                    style = TingkeType.Sub.copy(fontSize = 13.sp),
                    color = palette.ink
                )
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f).height(0.5.dp).background(palette.rule))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun RankRow(rank: Int, name: String, count: Int, max: Int, delay: Int) {
    val palette = tingkePalette
    val ratio by animateFloatAsState(
        targetValue = if (max > 0) count.toFloat() / max else 0f,
        animationSpec = tween(700, delayMillis = delay, easing = FastOutSlowInEasing),
        label = "ratio"
    )

    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (rank > 0) {
            Text(
                text = "0$rank",
                style = TingkeType.Meta.copy(fontSize = 9.sp),
                color = palette.inkFaint,
                modifier = Modifier.width(20.dp)
            )
        } else {
            Spacer(Modifier.width(20.dp))
        }
        Text(
            text = name,
            style = TingkeType.Body.copy(fontSize = 11.sp),
            color = palette.inkSoft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(96.dp)
        )
        Box(
            Modifier
                .weight(1f)
                .height(6.dp)
                .clip(TingkeShapes.Paper)
                .background(palette.paper)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(ratio.coerceIn(0.02f, 1f))
                    .height(6.dp)
                    .background(palette.accent.copy(alpha = 0.55f), TingkeShapes.Paper)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text("$count", style = TingkeType.Meta.copy(fontSize = 10.sp), color = palette.inkFaint)
    }
}

@Composable
private fun SlotChart(slots: List<Int>, entered: Boolean) {
    val palette = tingkePalette
    val max = (slots.maxOrNull() ?: 0).coerceAtLeast(1)
    val labels = listOf("凌晨", "上午", "下午", "夜晚")

    Row(
        Modifier.fillMaxWidth().height(78.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        labels.forEachIndexed { index, label ->
            val ratio by animateFloatAsState(
                targetValue = if (entered) slots.getOrElse(index) { 0 }.toFloat() / max else 0f,
                animationSpec = tween(620, delayMillis = 480 + index * 70, easing = FastOutSlowInEasing),
                label = "slot$index"
            )
            Column(
                Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    text = "${slots.getOrElse(index) { 0 }}",
                    style = TingkeType.Meta.copy(fontSize = 9.sp),
                    color = palette.inkFaint
                )
                Spacer(Modifier.height(3.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((44 * ratio.coerceAtLeast(0.06f)).dp)
                        .clip(TingkeShapes.Paper)
                        .background(
                            if (label == "夜晚") palette.primary.copy(alpha = 0.65f)
                            else palette.secondary.copy(alpha = 0.55f)
                        )
                )
                Spacer(Modifier.height(4.dp))
                Text(label, style = TingkeType.Meta.copy(fontSize = 9.sp), color = palette.inkSoft)
            }
        }
    }
}

@Composable
private fun Reveal(entered: Boolean, delayMs: Int, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = entered,
        enter = fadeIn(tween(460, delayMillis = delayMs, easing = FastOutSlowInEasing)) +
            slideInVertically(tween(460, delayMillis = delayMs, easing = FastOutSlowInEasing)) { it / 5 }
    ) {
        content()
    }
}

@Composable
private fun EmptyPoster() {
    val palette = tingkePalette
    Column(
        Modifier
            .fillMaxWidth()
            .background(palette.sheet, TingkeShapes.Card)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("海报还没法排版", style = TingkeType.Sub, color = palette.inkSoft)
        Spacer(Modifier.height(8.dp))
        Text(
            "先记下几条，这里会把最近的耳朵压成一张纸。",
            style = TingkeType.Body.copy(fontSize = 11.sp),
            color = palette.inkFaint
        )
    }
}

private fun Modifier.graphicsLayerRotate(deg: Float): Modifier =
    this.graphicsLayer { rotationZ = deg }

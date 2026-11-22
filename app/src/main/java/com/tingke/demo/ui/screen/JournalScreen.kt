package com.tingke.demo.ui.screen

import android.widget.Toast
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tingke.demo.data.Capture
import com.tingke.demo.media.TimeFmt
import com.tingke.demo.ui.CaptureActionSheet
import com.tingke.demo.ui.CaptureEditDialog
import com.tingke.demo.ui.CaptureViewModel
import com.tingke.demo.ui.UiState
import com.tingke.demo.ui.card.NoteStrip
import com.tingke.demo.ui.card.PolaroidCard
import com.tingke.demo.ui.card.PolaroidModel
import com.tingke.demo.ui.component.SectionLabel
import com.tingke.demo.ui.deco.CandyDots
import com.tingke.demo.ui.deco.PenCircle
import com.tingke.demo.ui.deco.Ribbon
import com.tingke.demo.ui.deco.Seal
import com.tingke.demo.ui.deco.Sparkle
import com.tingke.demo.ui.deco.Tilts
import com.tingke.demo.ui.deco.WobbleUnderline
import com.tingke.demo.ui.deco.gridPaper
import com.tingke.demo.ui.shareCardImage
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
    val context = LocalContext.current
    val captures = state.captures
    val grouped = remember(captures) { groupByDay(captures) }

    var actionTarget by remember { mutableStateOf<Capture?>(null) }
    var editTarget by remember { mutableStateOf<Capture?>(null) }
    var deleteTarget by remember { mutableStateOf<Capture?>(null) }
    var exportTarget by remember { mutableStateOf<Capture?>(null) }
    var exporting by remember { mutableStateOf(false) }
    val exportLayer = rememberGraphicsLayer()

    // 导出：先把目标卡切到"录制"状态，等两帧把内容画进 layer 再取图
    LaunchedEffect(exportTarget?.id, exporting) {
        val target = exportTarget ?: return@LaunchedEffect
        if (!exporting) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        val image = runCatching { exportLayer.toImageBitmap() }.getOrNull()
        exporting = false
        exportTarget = null
        if (image != null && image.width > 4) {
            shareCardImage(context, image.asAndroidBitmap(), target.title)
        } else {
            Toast.makeText(context, "这张没导出成功，再试一次", Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.paper)
            .gridPaper(line = palette.ink, step = 26.dp)
            .systemBarsPadding(),
        state = listState,
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 30.dp)
    ) {
        item { JournalHead(captures) }

        if (captures.isEmpty()) {
            item { BlankPage() }
        } else {
            grouped.forEachIndexed { dayIndex, day ->
                item(key = "day-${day.date}") {
                    DayDivider(date = day.date, count = day.items.size, decorate = dayIndex == 0)
                }
                items(items = day.items, key = { it.id }) { capture ->
                    val index = captures.indexOfFirst { it.id == capture.id }
                    ScatterEntry(
                        capture = capture,
                        number = (captures.size - index).coerceAtLeast(1),
                        index = index,
                        recordInto = if (exportTarget?.id == capture.id) exportLayer else null,
                        onLongClick = { actionTarget = capture }
                    )
                }
            }
            item { Footer(captures.size) { vm.clearCaptures() } }
        }
    }

    actionTarget?.let { target ->
        CaptureActionSheet(
            title = target.title,
            onEdit = {
                actionTarget = null
                editTarget = target
            },
            onShare = {
                actionTarget = null
                exportTarget = target
                exporting = true
            },
            onDelete = {
                actionTarget = null
                deleteTarget = target
            },
            onDismiss = { actionTarget = null }
        )
    }

    editTarget?.let { target ->
        CaptureEditDialog(
            initialTitle = target.title,
            initialNote = target.note,
            onSave = { title, note ->
                vm.updateCapture(target.id, title, note)
                editTarget = null
            },
            onDismiss = { editTarget = null }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = palette.sheet,
            titleContentColor = palette.ink,
            textContentColor = palette.inkSoft,
            shape = TingkeShapes.Card,
            title = { Text("删掉这一条？", style = TingkeType.Sub) },
            text = { Text("只删这一条，连同它的封面，无法恢复。", style = TingkeType.Body) },
            confirmButton = {
                Text(
                    text = "删掉",
                    modifier = Modifier.clickable {
                        vm.deleteCapture(target.id)
                        deleteTarget = null
                    }.padding(8.dp),
                    style = TingkeType.Body.copy(fontSize = 13.sp),
                    color = palette.seal
                )
            },
            dismissButton = {
                Text(
                    text = "算了",
                    modifier = Modifier.clickable { deleteTarget = null }.padding(8.dp),
                    style = TingkeType.Body.copy(fontSize = 13.sp),
                    color = palette.inkSoft
                )
            }
        )
    }
}

// ---------------------------------------------------------------- 页头

@Composable
private fun JournalHead(captures: List<Capture>) {
    val palette = tingkePalette
    val monthLabel = remember(captures) {
        val newest = captures.firstOrNull() ?: return@remember "还没有记录"
        val date = newest.createdAt.toLocalDate()
        "${date.year} 年 ${date.monthValue} 月 · 共 ${captures.size} 条"
    }

    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("手账", style = TingkeType.Display, color = palette.ink)
                Spacer(Modifier.height(4.dp))
                SectionLabel(monthLabel)
                Spacer(Modifier.height(2.dp))
                WobbleUnderline(
                    modifier = Modifier.width(74.dp).height(3.dp),
                    color = palette.accent.copy(alpha = 0.45f),
                    seed = 5L
                )
            }
            when (palette.id) {
                TingkeThemeId.MACARON -> Sparkle(color = palette.accent, size = 16.dp)
                TingkeThemeId.FRESH -> CandyDots(color = palette.secondary)
                TingkeThemeId.GOUACHE -> Seal(text = "听刻", color = palette.seal, size = 34.dp)
            }
        }
    }
}

@Composable
private fun DayDivider(date: LocalDate, count: Int, decorate: Boolean) {
    val palette = tingkePalette
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (decorate) {
                PenCircle(
                    modifier = Modifier.matchParentSize(),
                    color = palette.seal,
                    seed = date.dayOfMonth.toLong()
                )
            }
            Text(
                text = "%02d.%02d".format(date.monthValue, date.dayOfMonth),
                style = TingkeType.Sub,
                color = palette.ink,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = weekday(date),
            style = TingkeType.Label.copy(fontSize = 10.sp),
            color = palette.inkFaint
        )
        Spacer(Modifier.width(8.dp))

        if (decorate) {
            Ribbon(
                modifier = Modifier
                    .width(78.dp)
                    .height(16.dp)
                    .graphicsLayer { rotationZ = -7f },
                color = palette.primary.copy(alpha = 0.62f),
                edgeColor = palette.ink
            )
            Spacer(Modifier.width(10.dp))
        } else {
            Box(Modifier.width(26.dp).height(1.dp).background(palette.rule))
            Spacer(Modifier.width(10.dp))
        }

        Spacer(Modifier.weight(1f))
        Text(text = "$count 条", style = TingkeType.Meta, color = palette.inkFaint)
    }
}

// ---------------------------------------------------------------- 散布的纸片

private data class Scatter(
    val anchor: Alignment,
    val widthFraction: Float,
    val dx: Dp,
    val gapTop: Dp,
    val tilt: Float
)

/** 左 / 中 / 右交替，宽度与纵向间距都不同，打散单列堆叠的整齐感 */
private fun scatterOf(index: Int): Scatter = when (index % 5) {
    0 -> Scatter(Alignment.TopStart, 0.64f, 0.dp, 10.dp, Tilts[0])
    1 -> Scatter(Alignment.TopEnd, 0.60f, 0.dp, 14.dp, Tilts[2])
    2 -> Scatter(Alignment.TopCenter, 0.62f, 0.dp, 6.dp, Tilts[1])
    3 -> Scatter(Alignment.TopStart, 0.58f, 18.dp, 16.dp, Tilts[3])
    else -> Scatter(Alignment.TopEnd, 0.63f, (-14).dp, 8.dp, Tilts[0])
}

@Composable
private fun ScatterEntry(
    capture: Capture,
    number: Int,
    index: Int,
    recordInto: GraphicsLayer?,
    onLongClick: () -> Unit
) {
    val palette = tingkePalette
    val plan = scatterOf(index)

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cardWidth = maxWidth * plan.widthFraction
        // 导出时摆正：旋转会让四角超出录制范围被裁掉
        val tilt = if (recordInto != null) 0f else plan.tilt

        Box(Modifier.fillMaxWidth().padding(top = plan.gapTop, bottom = 16.dp)) {
            Box(
                Modifier
                    .align(plan.anchor)
                    .offset(x = plan.dx)
                    .padding(14.dp)
                    .then(
                        if (recordInto != null) {
                            Modifier.drawWithContent {
                                recordInto.record { this@drawWithContent.drawContent() }
                                // 录制只为了导出，随后把内容正常画一遍到屏幕上
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                Column(Modifier.width(cardWidth)) {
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
                        tilt = tilt,
                        onLongClick = onLongClick
                    )

                    if (capture.note.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        NoteStrip(
                            note = capture.note,
                            modifier = Modifier.padding(start = 14.dp).width(cardWidth * 0.94f),
                            tilt = -tilt * 0.5f,
                            seedKey = capture.id
                        )
                    }

                    if (capture.segmentStartMs != null && capture.segmentEndMs != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "片段 " + TimeFmt.range(capture.segmentStartMs, capture.segmentEndMs),
                            style = TingkeType.Meta,
                            color = palette.inkFaint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 空页 / 页尾

@Composable
private fun BlankPage() {
    val palette = tingkePalette
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 26.dp)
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
        Text("在播放页写下第一条，它就会贴在这里", style = TingkeType.Body, color = palette.inkFaint)
    }
}

@Composable
private fun Footer(count: Int, onClear: () -> Unit) {
    val palette = tingkePalette
    Column(
        Modifier.fillMaxWidth().padding(top = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(24.dp).height(1.dp).background(palette.rule))
            Spacer(Modifier.width(10.dp))
            Text("共 $count 条", style = TingkeType.Sub.copy(fontSize = 12.sp), color = palette.inkFaint)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(24.dp).height(1.dp).background(palette.rule))
        }
        Spacer(Modifier.height(8.dp))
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

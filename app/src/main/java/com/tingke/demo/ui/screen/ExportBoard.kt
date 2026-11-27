package com.tingke.demo.ui.screen

import android.widget.Toast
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.tingke.demo.data.Capture
import com.tingke.demo.ui.card.PolaroidCard
import com.tingke.demo.ui.card.PolaroidModel
import com.tingke.demo.ui.shareCardImage
import com.tingke.demo.ui.theme.TingkeShapes
import com.tingke.demo.ui.theme.TingkeType
import com.tingke.demo.ui.theme.tingkePalette
import java.time.LocalDate

/**
 * 自动排版的导出画布：两列、等宽、按记录顺序铺开，纸条在卡片下方。
 * 只画纸面与内容，不带画布的网格坐标与工具条。
 */
@Composable
fun ExportBoard(
    captures: List<Capture>,
    modifier: Modifier = Modifier,
    width: Dp = 340.dp,
    heading: String = "听刻手账"
) {
    val palette = tingkePalette
    val cellWidth = (width - 32.dp - 12.dp) / 2

    Column(
        modifier
            .width(width)
            .background(palette.paper)
            .drawBehind {
                val step = 22.dp.toPx()
                var x = 0f
                while (x <= size.width) {
                    drawLine(
                        color = palette.rule.copy(alpha = 0.35f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1f
                    )
                    x += step
                }
                var y = 0f
                while (y <= size.height) {
                    drawLine(
                        color = palette.rule.copy(alpha = 0.35f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                    y += step
                }
            }
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(heading, style = TingkeType.Display.copy(fontSize = 20.sp), color = palette.ink)
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${captures.size} 条 · " + LocalDate.now().toString(),
                    style = TingkeType.Meta,
                    color = palette.inkFaint
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        captures.chunked(2).forEach { pair ->
            Row(
                Modifier.fillMaxWidth().padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEachIndexed { i, capture ->
                    Column(Modifier.width(cellWidth)) {
                        PolaroidCard(
                            model = PolaroidModel(
                                title = capture.title,
                                creator = capture.creator,
                                platform = capture.platformLabel,
                                positionMs = capture.positionMs,
                                durationMs = capture.durationMs,
                                coverFile = capture.coverFile,
                                seedKey = capture.id
                            ),
                            width = cellWidth,
                            tilt = if ((captures.indexOf(capture) + i) % 2 == 0) -1.2f else 1.0f,
                            showTape = true
                        )
                        if (capture.note.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = capture.note,
                                style = TingkeType.Sub.copy(fontSize = 12.sp, lineHeight = 18.sp),
                                color = palette.ink,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (capture.tags.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = capture.tags.joinToString(" ") { "#" + it },
                                style = TingkeType.Label.copy(fontSize = 9.sp),
                                color = palette.inkSoft,
                                maxLines = 1
                            )
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.width(cellWidth))
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = "听刻 · 把这一秒留下来",
            style = TingkeType.Meta.copy(fontSize = 9.sp),
            color = palette.inkFaint
        )
    }
}

/**
 * 导出：先预览排版，再分享成一张 PNG。
 * 录制对象是整块 ExportBoard，所以图片高度随记录数增长，不受对话框滚动影响。
 */
@Composable
fun ExportDialog(
    captures: List<Capture>,
    heading: String,
    onDismiss: () -> Unit
) {
    val palette = tingkePalette
    val context = LocalContext.current
    val layer = rememberGraphicsLayer()
    var exporting by remember { mutableStateOf(false) }

    LaunchedEffect(exporting) {
        if (!exporting) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        val image = runCatching { layer.toImageBitmap() }.getOrNull()
        exporting = false
        if (image != null && image.width > 4) {
            shareCardImage(context, image.asAndroidBitmap(), heading)
        } else {
            Toast.makeText(context, "导出失败，换个数量再试", Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 360.dp)
                .heightIn(max = 560.dp)
                .shadow(6.dp, TingkeShapes.Card, clip = false)
                .background(palette.sheet, TingkeShapes.Card)
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "导出预览",
                    style = TingkeType.Sub.copy(fontSize = 15.sp),
                    color = palette.ink,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "分享",
                    modifier = Modifier
                        .background(palette.ink, TingkeShapes.Paper)
                        .clickable { exporting = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    style = TingkeType.Label.copy(fontSize = 11.sp),
                    color = palette.paper
                )
            }

            Spacer(Modifier.height(10.dp))

            Box(Modifier.weight(1f, fill = false)) {
                Column(
                    Modifier
                        .heightIn(max = 470.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    ExportBoard(
                        captures = captures,
                        heading = heading,
                        modifier = Modifier.drawWithContent {
                            layer.record { this@drawWithContent.drawContent() }
                            this@drawWithContent.drawContent()
                        }
                    )
                }
            }
        }
    }
}

/** 选范围：全部 / 今天 / 某个标签 */
@Composable
fun ExportPickerDialog(
    captures: List<Capture>,
    onPick: (heading: String, items: List<Capture>) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = tingkePalette
    val today = LocalDate.now()
    val tags = remember(captures) {
        captures.asSequence().flatMap { it.tags.asSequence() }
            .groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }
            .take(6)
    }
    val todayCount = captures.count { it.createdAt.toLocalDate() == today }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 320.dp)
                .background(palette.sheet, TingkeShapes.Card)
                .padding(16.dp)
        ) {
            Text("导出哪一些", style = TingkeType.Sub.copy(fontSize = 16.sp), color = palette.ink)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "按当前顺序自动两列排版",
                style = TingkeType.Body.copy(fontSize = 10.sp),
                color = palette.inkFaint
            )
            Spacer(Modifier.height(12.dp))

            OptionRow("全部 ${captures.size} 条") {
                onPick("听刻手账", captures)
            }

            if (todayCount > 0) {
                OptionRow("今天 $todayCount 条") {
                    onPick("今天的手账", captures.filter { it.createdAt.toLocalDate() == today })
                }
            }

            tags.forEach { entry ->
                OptionRow("#${entry.key} · ${entry.value} 条") {
                    onPick("#${entry.key}", captures.filter { entry.key in it.tags })
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "算了",
                modifier = Modifier.clickable(onClick = onDismiss).padding(vertical = 8.dp),
                style = TingkeType.Body.copy(fontSize = 12.sp),
                color = palette.inkFaint
            )
        }
    }
}

@Composable
private fun OptionRow(label: String, onClick: () -> Unit) {
    val palette = tingkePalette
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = TingkeType.Label.copy(fontSize = 13.sp), color = palette.ink)
        Spacer(Modifier.weight(1f))
        Text("›", style = TingkeType.Body, color = palette.inkFaint)
    }
}

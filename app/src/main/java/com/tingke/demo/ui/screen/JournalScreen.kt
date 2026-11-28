package com.tingke.demo.ui.screen

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tingke.demo.data.BoardState
import com.tingke.demo.data.Capture
import com.tingke.demo.data.ItemPlacement
import com.tingke.demo.ui.CaptureActionSheet
import com.tingke.demo.ui.CaptureEditDialog
import com.tingke.demo.ui.CaptureViewModel
import com.tingke.demo.ui.UiState
import com.tingke.demo.ui.UpdatePhase
import com.tingke.demo.ui.card.NoteStrip
import com.tingke.demo.ui.card.PolaroidCard
import com.tingke.demo.ui.card.PolaroidModel
import com.tingke.demo.ui.component.SectionLabel
import com.tingke.demo.ui.deco.CandyDots
import com.tingke.demo.ui.deco.CardDoodle
import com.tingke.demo.ui.deco.NoteDoodle
import com.tingke.demo.ui.deco.Seal
import com.tingke.demo.ui.deco.Sparkle
import com.tingke.demo.ui.deco.WobbleUnderline
import com.tingke.demo.ui.shareCardImage
import com.tingke.demo.ui.theme.TingkePalette
import com.tingke.demo.ui.theme.TingkeShapes
import com.tingke.demo.ui.theme.TingkeThemeId
import com.tingke.demo.ui.theme.TingkeType
import com.tingke.demo.ui.theme.tingkePalette
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

private const val MIN_SCALE = 0.45f
private const val MAX_SCALE = 1.9f
private val GridStep = 26.dp
private val CardWidth = 208.dp
private val NoteWidth = 184.dp

/**
 * 手账 = 一块无限延伸的网格画布。
 *
 * 三层结构，从下到上：
 *  1. 网格（在 drawBehind 里按当前平移/缩放实时算，所以画布无边）；
 *  2. 盖章层（选中笔后点空白处，盖一个手绘标记）；
 *  3. 纸片层（拍立得 + 便签，各自独立拖动）。
 *
 * 所有位置存的是 dp 世界坐标，平移缩放只影响「看哪里」，不改动纸片本身。
 */
@Composable
fun JournalScreen(
    state: UiState,
    vm: CaptureViewModel,
    modifier: Modifier = Modifier
) {
    val palette = tingkePalette
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val captures = state.captures
    val board by vm.board

    var scale by remember { mutableStateOf(board.viewScale.coerceIn(MIN_SCALE, MAX_SCALE)) }
    var pan by remember { mutableStateOf(Offset(board.viewX, board.viewY)) }
    var showHint by remember { mutableStateOf(true) }
    var dayFilter by remember { mutableStateOf<LocalDate?>(null) }
    var showTimeMachine by remember { mutableStateOf(false) }
    var showExportPicker by remember { mutableStateOf(false) }
    var exportSet by remember { mutableStateOf<List<Capture>?>(null) }
    var exportHeading by remember { mutableStateOf("听刻手账") }

    // 画布上实际显示的记录：时光机选中某天时只留那天
    val visible = remember(captures, dayFilter) {
        if (dayFilter == null) captures else captures.filter { it.createdAt.toLocalDate() == dayFilter }
    }

    var actionTarget by remember { mutableStateOf<Capture?>(null) }
    var editTarget by remember { mutableStateOf<Capture?>(null) }
    var deleteTarget by remember { mutableStateOf<Capture?>(null) }
    var exportTarget by remember { mutableStateOf<Capture?>(null) }
    var exporting by remember { mutableStateOf(false) }
    val exportLayer = rememberGraphicsLayer()

    LaunchedEffect(captures) { vm.ensurePlacements() }

    // 提示只在刚进来时出现一会儿，之后不再占画面
    LaunchedEffect(Unit) {
        delay(6000)
        showHint = false
    }

    // 视图状态去抖落盘：拖的时候不写盘，停手 0.8 秒才写
    LaunchedEffect(pan, scale) {
        delay(800)
        vm.setView(pan.x, pan.y, scale, persist = true)
    }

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

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(palette.paper)
            .drawBehind { drawGrid(palette, pan, scale, GridStep.toPx()) }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, panDelta, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
                    val k = newScale / scale
                    pan = Offset(
                        centroid.x - (centroid.x - pan.x) * k + panDelta.x,
                        centroid.y - (centroid.y - pan.y) * k + panDelta.y
                    )
                    scale = newScale
                }
            }
            .systemBarsPadding()
    ) {
        val viewW = with(LocalDensity.current) { maxWidth.toPx() }
        val viewH = with(LocalDensity.current) { maxHeight.toPx() }

        // 以视口中心为锚点缩放，避免缩放后内容跑出屏幕
        fun zoomAround(factor: Float) {
            val next = (scale * factor).coerceIn(MIN_SCALE, MAX_SCALE)
            val k = next / scale
            val cx = viewW / 2f
            val cy = viewH / 2f
            pan = Offset(cx - (cx - pan.x) * k, cy - (cy - pan.y) * k)
            scale = next
        }

        // 用帧循环做缓出，避免引入额外的动画依赖
        suspend fun animateViewTo(targetPan: Offset, targetScale: Float) {
            val startPan = pan
            val startScale = scale
            val frames = 30
            for (i in 1..frames) {
                val t = i / frames.toFloat()
                // 三次缓出：起步快、收尾更稳，接近系统级转场的手感
                val e = 1f - (1f - t) * (1f - t) * (1f - t)
                pan = startPan + (targetPan - startPan) * e
                scale = startScale + (targetScale - startScale) * e
                withFrameNanos { }
            }
        }

        // 刚保存的那条：把视图飞过去，落在屏幕中心
        LaunchedEffect(state.focusId) {
            val id = state.focusId ?: return@LaunchedEffect
            val placement = vm.board.value.cards[id] ?: return@LaunchedEffect
            val targetScale = 0.82f
            val target = Offset(
                viewW / 2f - (placement.x + CardWidth.value / 2f) * density * targetScale,
                viewH / 2f - (placement.y + 150f) * density * targetScale
            )
            animateViewTo(target, targetScale)
        }

        // 切换日期筛选时，把当天内容框进视口
        LaunchedEffect(dayFilter) {
            if (dayFilter == null) return@LaunchedEffect
            val fit = fitToContent(visible, vm.board.value, viewW, viewH, density) ?: return@LaunchedEffect
            animateViewTo(Offset(fit.first, fit.second), fit.third)
        }

        // ---- 纸片层：整层做一次平移缩放变换 ----
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = pan.x
                    translationY = pan.y
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                    clip = false
                }
        ) {
            visible.forEachIndexed { index, capture ->
                val card = board.cards[capture.id] ?: return@forEachIndexed
                val note = board.notes[capture.id]

                CardNode(
                    capture = capture,
                    placement = card,
                    number = visible.size - index,
                    density = density,
                    recordInto = if (exportTarget?.id == capture.id) exportLayer else null,
                    onMove = { dx, dy -> vm.moveCardBy(capture.id, dx, dy) },
                    onCommit = { vm.commitBoard() },
                    onRotate = { vm.rotateCardBy(capture.id, 2.5f) },
                    onLongClick = { actionTarget = capture }
                )

                if (note != null) {
                    NoteNode(
                        capture = capture,
                        placement = note,
                        density = density,
                        onMove = { dx, dy -> vm.moveNoteBy(capture.id, dx, dy) },
                        onCommit = { vm.commitBoard() },
                        onRotate = { vm.rotateNoteBy(capture.id, 2.5f) },
                        onLongClick = { actionTarget = capture }
                    )
                }
            }
        }

        // ---- 空态 ----
        if (visible.isEmpty()) {
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("这一页还空着", style = TingkeType.Sub, color = palette.inkSoft)
                Spacer(Modifier.height(8.dp))
                Text(
                    "在播放页写下第一条，它就会贴到这块画布上",
                    style = TingkeType.Body,
                    color = palette.inkFaint
                )
            }
        }

        // ---- 日期筛选指示 ----
        dayFilter?.let { day ->
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 4.dp)
                    .background(palette.sheet, TingkeShapes.Button)
                    .clickable { dayFilter = null }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "%02d.%02d · %d 条".format(day.monthValue, day.dayOfMonth, visible.size),
                    style = TingkeType.Label.copy(fontSize = 10.sp),
                    color = palette.inkSoft
                )
                Spacer(Modifier.width(6.dp))
                Text("×", style = TingkeType.Meta, color = palette.inkFaint)
            }
        }

        // ---- 更新提示：下载中/已就绪各一条，不打断操作 ----
        when (state.updatePhase) {
            UpdatePhase.DOWNLOADING -> UpdateBanner(
                text = "正在下载新版本 ${state.updateProgress}%",
                onClick = null,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 54.dp)
            )
            UpdatePhase.READY -> UpdateBanner(
                text = "新版 ${state.updateInfo?.version} 已就绪 · 安装",
                onClick = { vm.installUpdate() },
                modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 54.dp)
            )
            else -> Unit
        }

        // ---- 页头 ----
        BoardHeader(
            count = visible.size,
            scale = scale,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 8.dp, top = 6.dp)
                .background(palette.paper.copy(alpha = 0.90f), TingkeShapes.Paper)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        )

        // ---- 右上角：缩放与回到内容（做成一条小工具条，避免文字直接浮在卡片上）----
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .padding(end = 10.dp, top = 6.dp)
                .width(54.dp)
                .background(palette.sheet, TingkeShapes.Paper)
                .border(0.5.dp, palette.edge, TingkeShapes.Paper)
                .padding(vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "${(scale * 100).roundToInt()}%",
                style = TingkeType.Meta.copy(fontSize = 9.sp),
                color = palette.inkFaint
            )
            Box(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp).height(0.5.dp).background(palette.rule))
            MiniButton("放大") { zoomAround(1.25f) }
            MiniButton("缩小") { zoomAround(0.8f) }
            Box(Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(0.5.dp).background(palette.rule))
            MiniButton("定位") {
                val fit = fitToContent(visible, board, viewW, viewH, density)
                if (fit != null) {
                    pan = Offset(fit.first, fit.second)
                    scale = fit.third
                } else {
                    pan = Offset.Zero
                    scale = 1f
                }
            }
        }

        // ---- 底部：时光机与导出 ----
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (showHint && visible.isNotEmpty()) {
                Text(
                    text = "拖动纸片摆放 · 双指缩放 · 双击轻转",
                    modifier = Modifier
                        .background(palette.paper.copy(alpha = 0.92f), TingkeShapes.Paper)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    style = TingkeType.Body.copy(fontSize = 10.sp),
                    color = palette.inkFaint
                )
                Spacer(Modifier.height(6.dp))
            }
            Row(
                Modifier
                    .shadow(2.dp, TingkeShapes.Button, clip = false)
                    .background(palette.paper, TingkeShapes.Button)
                    .border(0.5.dp, palette.edge, TingkeShapes.Button)
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomChip("时光机") { showTimeMachine = true }
                Box(Modifier.width(0.5.dp).height(16.dp).background(palette.rule))
                BottomChip("导出") { showExportPicker = true }
            }
        }
    }

    // ---- 各种弹窗（沿用采集页的同一套） ----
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
        PaperConfirm(
            title = "删掉这一条？",
            body = "只删这一条，连同它的封面，无法恢复。",
            confirm = "删掉",
            onConfirm = {
                vm.deleteCapture(target.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }

    if (showTimeMachine) {
        TimeMachineDialog(
            captures = captures,
            selected = dayFilter,
            onPick = { picked ->
                dayFilter = picked
                if (picked != null) showTimeMachine = false
            },
            onDismiss = { showTimeMachine = false }
        )
    }

    if (showExportPicker) {
        ExportPickerDialog(
            captures = captures,
            onPick = { heading, items ->
                showExportPicker = false
                exportHeading = heading
                exportSet = items
            },
            onDismiss = { showExportPicker = false }
        )
    }

    exportSet?.let { items ->
        ExportDialog(
            captures = items,
            heading = exportHeading,
            onDismiss = { exportSet = null }
        )
    }
}


/**
 * 纸片的手势：拖动 / 长按 / 双击三件事必须由一个循环裁决。
 * 分成两个 pointerInput 时，长按检测会 consume 掉 down，拖动就随机失效。
 */
private fun Modifier.paperGestures(
    key: Any?,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onLongPress: () -> Unit,
    onDoubleTap: () -> Unit
): Modifier = pointerInput(key) {
    var lastUpAt = 0L
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
        val startAt = System.currentTimeMillis()
        var dragging = false
        var longPressFired = false
        var travelled = Offset.Zero

        while (true) {
            // 按住不动时不会有事件，用超时来判定长按
            val waitMs = if (dragging) 600L else (viewConfiguration.longPressTimeoutMillis - (System.currentTimeMillis() - startAt)).coerceAtLeast(1L)
            val event = withTimeoutOrNull(waitMs) { awaitPointerEvent() }
            if (event == null) {
                if (!dragging && !longPressFired) {
                    longPressFired = true
                    onLongPress()
                }
                continue
            }

            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break

            val delta = change.positionChange()
            travelled += delta
            change.consume()

            if (!dragging && travelled.getDistance() > viewConfiguration.touchSlop) dragging = true
            if (dragging) onDrag(delta)
        }

        if (dragging) {
            onDragEnd()
        } else if (!longPressFired) {
            val now = System.currentTimeMillis()
            if (now - lastUpAt < viewConfiguration.doubleTapTimeoutMillis) {
                onDoubleTap()
                lastUpAt = 0L
            } else {
                lastUpAt = now
            }
        }
    }
}

// ---------------------------------------------------------------- 纸片节点

@Composable
private fun CardNode(
    capture: Capture,
    placement: ItemPlacement,
    number: Int,
    density: Float,
    recordInto: GraphicsLayer?,
    onMove: (Float, Float) -> Unit,
    onCommit: () -> Unit,
    onRotate: () -> Unit,
    onLongClick: () -> Unit
) {
    // 拖动过程只改本地偏移，抬手才写回数据模型 —— 拖一张卡不会让整页重组
    var drag by remember(capture.id) { mutableStateOf(Offset.Zero) }
    // 导出时摆正：旋转会让四角超出录制范围
    val rotation = if (recordInto != null) 0f else placement.rotation

    fun settle() {
        val d = drag
        onMove(d.x / density, d.y / density)
        drag = Offset.Zero
        onCommit()
    }

    Box(
        Modifier
            .offset {
                IntOffset(
                    (placement.x * density + drag.x).roundToInt(),
                    (placement.y * density + drag.y).roundToInt()
                )
            }
            .width(CardWidth + 28.dp)
    ) {
        // 外面留一圈 14dp 的"桌面"，自动点缀落在这里，绝不会压到字
        Box(Modifier.padding(14.dp)) {
        Box(
            Modifier
                .width(CardWidth)
                .graphicsLayer { rotationZ = rotation }
                .paperGestures(
                    key = capture.id,
                    onDrag = { d -> drag += d },
                    onDragEnd = { settle() },
                    onLongPress = { onLongClick() },
                    onDoubleTap = { onRotate() }
                )
                .then(
                    if (recordInto != null) {
                        Modifier.drawWithContent {
                            recordInto.record { this@drawWithContent.drawContent() }
                            this@drawWithContent.drawContent()
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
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
                width = CardWidth,
                tilt = 0f
            )
        }
        }
        CardDoodle(capture.id, avoidEnds = capture.tags.isNotEmpty())
        if (capture.tags.isNotEmpty()) {
            // 压在纸面右上角（不是飘在外面）：只盖住画面的一角，永远不会和上一行打架
            TagSticker(
                tags = capture.tags,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 20.dp, end = 18.dp)
                    .graphicsLayer { rotationZ = 3.4f }
            )
        }
    }
}

/** 贴在卡片右下角的一小条标签纸，最多显示两个，多出来的折成 +n */
@Composable
private fun TagSticker(tags: List<String>, modifier: Modifier = Modifier) {
    val palette = tingkePalette
    Row(
        modifier
            .widthIn(max = 118.dp)
            .shadow(1.5.dp, TingkeShapes.Paper, clip = false)
            .background(palette.tapes[0].copy(alpha = 0.95f), TingkeShapes.Paper)
            .border(0.5.dp, palette.edge.copy(alpha = 0.8f), TingkeShapes.Paper)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tags.take(2).forEachIndexed { index, tag ->
            if (index > 0) {
                Text("·", style = TingkeType.Meta.copy(fontSize = 8.sp), color = palette.inkFaint)
            }
            Text(
                text = "#" + tag,
                style = TingkeType.Label.copy(fontSize = 9.sp, letterSpacing = 0.2.sp),
                color = palette.ink.copy(alpha = 0.86f),
                maxLines = 1
            )
        }
        if (tags.size > 2) {
            Text(
                text = " +${tags.size - 2}",
                style = TingkeType.Meta.copy(fontSize = 8.sp),
                color = palette.inkFaint
            )
        }
    }
}

@Composable
private fun NoteNode(
    capture: Capture,
    placement: ItemPlacement,
    density: Float,
    onMove: (Float, Float) -> Unit,
    onCommit: () -> Unit,
    onRotate: () -> Unit,
    onLongClick: () -> Unit
) {
    if (capture.note.isBlank()) return

    var drag by remember(capture.id, capture.note) { mutableStateOf(Offset.Zero) }

    fun settle() {
        val d = drag
        onMove(d.x / density, d.y / density)
        drag = Offset.Zero
        onCommit()
    }

    Box(
        Modifier
            .offset {
                IntOffset(
                    (placement.x * density + drag.x).roundToInt(),
                    (placement.y * density + drag.y).roundToInt()
                )
            }
            .width(NoteWidth)
            .graphicsLayer { rotationZ = placement.rotation }
            .paperGestures(
                key = capture.id to capture.note,
                onDrag = { d -> drag += d },
                onDragEnd = { settle() },
                onLongPress = { onLongClick() },
                onDoubleTap = { onRotate() }
            )
    ) {
        NoteStrip(
            note = capture.note,
            modifier = Modifier.fillMaxWidth(),
            tilt = 0f,
            seedKey = capture.id
        )
        NoteDoodle(capture.id)
    }
}

// ---------------------------------------------------------------- 页头

@Composable
private fun BoardHeader(count: Int, scale: Float, modifier: Modifier = Modifier) {
    val palette = tingkePalette
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text("手账", style = TingkeType.Display.copy(fontSize = 19.sp), color = palette.ink)
        Spacer(Modifier.width(8.dp))
        Column {
            Text("共 $count 条", style = TingkeType.Meta, color = palette.inkSoft)
            Spacer(Modifier.height(2.dp))
            WobbleUnderline(
                modifier = Modifier.width(48.dp).height(2.5.dp),
                color = palette.accent.copy(alpha = 0.40f),
                seed = 11L
            )
        }
        Spacer(Modifier.width(10.dp))
        when (palette.id) {
            TingkeThemeId.MACARON -> Sparkle(color = palette.accent, size = 12.dp)
            TingkeThemeId.FRESH -> CandyDots(color = palette.secondary, dotDiameter = 4.dp)
            TingkeThemeId.GOUACHE -> Seal(text = "听刻", color = palette.seal, size = 26.dp)
        }
    }
}

@Composable
private fun PaperConfirm(
    title: String,
    body: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = tingkePalette
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.sheet,
        titleContentColor = palette.ink,
        textContentColor = palette.inkSoft,
        shape = TingkeShapes.Card,
        title = { Text(title, style = TingkeType.Sub) },
        text = { Text(body, style = TingkeType.Body) },
        confirmButton = {
            Text(
                text = confirm,
                modifier = Modifier
                    .clickable(onClick = onConfirm)
                    .padding(8.dp),
                style = TingkeType.Body.copy(fontSize = 13.sp),
                color = palette.seal
            )
        },
        dismissButton = {
            Text(
                text = "算了",
                modifier = Modifier
                    .clickable(onClick = onDismiss)
                    .padding(8.dp),
                style = TingkeType.Body.copy(fontSize = 13.sp),
                color = palette.inkSoft
            )
        }
    )
}

// ---------------------------------------------------------------- 绘制与工具

/** 网格按屏幕像素直接画，并根据世界坐标判断每 5 条加深一次 —— 所以它是"无限"的 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGrid(
    palette: TingkePalette,
    pan: Offset,
    scale: Float,
    stepPx: Float
) {
    val step = stepPx * scale
    if (step < 9f) return

    val minor = palette.rule.copy(alpha = 0.42f)
    val major = palette.rule.copy(alpha = 0.78f)

    val x0 = ceil(-pan.x / step).toInt()
    val x1 = ceil((size.width - pan.x) / step).toInt()
    for (n in x0..x1) {
        val x = pan.x + n * step
        val isMajor = n % 5 == 0
        drawLine(
            color = if (isMajor) major else minor,
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = if (isMajor) 1.1f else 0.65f
        )
    }

    val y0 = ceil(-pan.y / step).toInt()
    val y1 = ceil((size.height - pan.y) / step).toInt()
    for (n in y0..y1) {
        val y = pan.y + n * step
        val isMajor = n % 5 == 0
        drawLine(
            color = if (isMajor) major else minor,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = if (isMajor) 1.1f else 0.65f
        )
    }
}

private fun fitToContent(
    captures: List<Capture>,
    board: BoardState,
    viewW: Float,
    viewH: Float,
    density: Float
): Triple<Float, Float, Float>? {
    val cards = captures.mapNotNull { board.cards[it.id] }
    if (cards.isEmpty()) return null

    val minX = cards.minOf { it.x } - 30f
    val minY = cards.minOf { it.y } - 40f
    val maxX = cards.maxOf { it.x } + CardWidth.value + 30f
    val maxY = cards.maxOf { it.y } + CardWidth.value * 1.216f + 120f

    val worldW = (maxX - minX) * density
    val worldH = (maxY - minY) * density
    // 上下都有浮动控件，按可用区域算，避免第一张卡被页头压住
    val usableW = viewW * 0.88f
    val usableH = viewH * 0.72f
    val fit = min(usableW / worldW, usableH / worldH).coerceIn(MIN_SCALE, 1.2f)
    val panX = viewW / 2f - ((minX + maxX) / 2f) * density * fit
    val panY = viewH * 0.53f - ((minY + maxY) / 2f) * density * fit
    return Triple(panX, panY, fit)
}

/** 更新提示条：下载中只展示进度，就绪后点一下交给系统安装 */
@Composable
private fun UpdateBanner(text: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val palette = tingkePalette
    Text(
        text = text,
        modifier = modifier
            .shadow(2.dp, TingkeShapes.Button, clip = false)
            .background(palette.accent.copy(alpha = 0.94f), TingkeShapes.Button)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        style = TingkeType.Label.copy(fontSize = 10.sp),
        color = palette.onPrimary
    )
}

/** 画布底部的小胶囊按钮 */
@Composable
private fun BottomChip(label: String, onClick: () -> Unit) {
    val palette = tingkePalette
    Text(
        text = label,
        modifier = Modifier
            .clip(TingkeShapes.Paper)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        style = TingkeType.Label.copy(fontSize = 11.sp),
        color = palette.inkSoft
    )
}

/** 工具条里的一行：整行可点，文字居中 */
@Composable
private fun MiniButton(label: String, onClick: () -> Unit) {
    val palette = tingkePalette
    Text(
        text = label,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        style = TingkeType.Label.copy(fontSize = 11.sp),
        color = palette.inkSoft,
        textAlign = TextAlign.Center
    )
}

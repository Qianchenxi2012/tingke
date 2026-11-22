package com.tingke.demo.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tingke.demo.data.Capture
import com.tingke.demo.media.NotificationAccess
import com.tingke.demo.media.TimeFmt

@Composable
fun MainScreen(vm: CaptureViewModel = viewModel(), onOpenJournal: () -> Unit = {}) {
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // 采集页跟随系统深浅色，状态栏图标随之切换（否则从手账页返回后会看不见）
    SystemBarAppearance(darkIcons = !isSystemInDarkTheme())

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.onResumeCheck()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.savedTick) {
        if (state.savedTick > 0) {
            Toast.makeText(context, "已记下", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        Header(onOpenJournal)
        Spacer(Modifier.height(16.dp))

        if (!state.permissionGranted) {
            PermissionCard { openNotificationSettings(context) }
            Spacer(Modifier.height(12.dp))
        }

        PreviewControls(
            state = state,
            onWidthChange = vm::setContainerWidth,
            onToggleTheme = vm::toggleCardTheme
        )

        Spacer(Modifier.height(14.dp))

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.width(state.containerWidthDp.dp)) {
                PureCard(
                    snapshot = state.current,
                    note = state.note.ifBlank { null },
                    segment = state.segment,
                    dark = state.cardDark
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = sourceLine(state),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (state.sessions.size > 1) {
            Spacer(Modifier.height(10.dp))
            SessionPicker(state, vm::selectSession)
        }

        Spacer(Modifier.height(20.dp))
        CaptureEditor(state, vm)
        Spacer(Modifier.height(8.dp))
        DebugPanel(state, vm::toggleDebug, vm::refreshNow)
        Spacer(Modifier.height(16.dp))
        Timeline(state, vm::clearCaptures)
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun Header(onOpenJournal: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "听刻",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 24.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "读取系统媒体会话 · 自绘纯净卡 · 不截屏",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
        }
        Spacer(Modifier.width(12.dp))
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.clickable(onClick = onOpenJournal)
        ) {
            Row(
                modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "手账",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    letterSpacing = 0.5.sp
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = "›",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 15.sp
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(onOpenSettings: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = "还需要一步：允许读取播放信息",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Android 不允许普通应用直接窥探别人的播放状态，需要你在系统设置里授予「通知使用权」。本应用只用它读取歌名、歌手、封面和进度，不读取任何通知内容。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
            Spacer(Modifier.height(12.dp))
            Button(onClick = onOpenSettings) {
                Text("去开启通知使用权")
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "设置 → 通知使用权 → 听刻",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun PreviewControls(
    state: UiState,
    onWidthChange: (Float) -> Unit,
    onToggleTheme: () -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "预览容器宽度",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "${state.containerWidthDp.toInt()} dp",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Slider(
            value = state.containerWidthDp,
            onValueChange = onWidthChange,
            valueRange = 260f..440f
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(300f, 320f, 380f).forEach { width ->
                FilterChip(
                    selected = state.containerWidthDp == width,
                    onClick = { onWidthChange(width) },
                    label = { Text("${width.toInt()}dp", fontSize = 11.sp) }
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.cardDark,
                onClick = { if (!state.cardDark) onToggleTheme() },
                label = { Text("深色卡", fontSize = 11.sp) }
            )
            FilterChip(
                selected = !state.cardDark,
                onClick = { if (state.cardDark) onToggleTheme() },
                label = { Text("浅色卡", fontSize = 11.sp) }
            )
        }
    }
}

@Composable
private fun SessionPicker(state: UiState, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        state.sessions.forEach { session ->
            FilterChip(
                selected = state.current?.packageName == session.packageName,
                onClick = { onSelect(session.packageName) },
                label = {
                    Text(
                        text = "${session.platform.label} · ${session.title}",
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }
    }
}

@Composable
private fun CaptureEditor(state: UiState, vm: CaptureViewModel) {
    val enabled = state.current != null
    Column {
        Text(
            text = "此刻的感受",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = state.note,
            onValueChange = vm::updateNote,
            modifier = Modifier.fillMaxWidth(),
            placeholder = {
                Text(
                    text = if (enabled) "几个字就够，比如「这句副歌想哭」" else "先到别的 App 里播放一首歌",
                    fontSize = 13.sp
                )
            },
            enabled = enabled,
            maxLines = 3,
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = vm::markSegmentStart,
                enabled = enabled
            ) {
                Text(
                    text = if (state.segmentStartMs == null) "标记片段起点" else "重新标记起点",
                    fontSize = 12.sp
                )
            }
            if (state.segmentStartMs != null) {
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = vm::clearSegment) {
                    Text("清除", fontSize = 12.sp)
                }
            }
            Spacer(Modifier.weight(1f))
            Button(onClick = vm::save, enabled = enabled) {
                Text("记下来")
            }
        }
        Text(
            text = "计数 ${state.note.length}/60",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun DebugPanel(state: UiState, onToggle: () -> Unit, onRefresh: () -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onToggle) {
                Text(
                    text = if (state.showDebug) "收起调试信息" else "调试信息",
                    fontSize = 12.sp
                )
            }
            if (state.showDebug) {
                TextButton(onClick = onRefresh) { Text("刷新一次", fontSize = 12.sp) }
            }
        }
        if (!state.showDebug) return

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(12.dp)) {
                DebugLine("活跃会话", state.sessions.size.toString())
                DebugLine("读取状态", state.error ?: "正常")
                state.current?.let { snapshot ->
                    DebugLine("包名", snapshot.packageName)
                    snapshot.debugFields.forEach { (key, value) ->
                        DebugLine(key, value)
                    }
                }
            }
        }
    }
}

@Composable
private fun DebugLine(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            text = key,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            modifier = Modifier.width(88.dp)
        )
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun Timeline(state: UiState, onClear: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "最近的记录",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.weight(1f))
            if (state.captures.isNotEmpty()) {
                TextButton(onClick = onClear) { Text("清空", fontSize = 12.sp) }
            }
        }
        if (state.captures.isEmpty()) {
            Text(
                text = "还没有记录。写几个字，点「记下来」试试。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
        } else {
            state.captures.take(8).forEach { capture ->
                CaptureRow(capture)
            }
        }
    }
}

@Composable
private fun CaptureRow(capture: Capture) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = capture.platformLabel,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 10.sp
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = capture.title,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = TimeFmt.clock(capture.positionMs),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )
        }
        val detail = buildString {
            capture.creator?.let { append(it).append(" · ") }
            if (capture.segmentStartMs != null && capture.segmentEndMs != null) {
                append("片段 ").append(TimeFmt.range(capture.segmentStartMs, capture.segmentEndMs)).append(" · ")
            }
            append(TimeFmt.relative(capture.createdAt))
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (capture.note.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = capture.note,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )
    }
}

private fun sourceLine(state: UiState): String {
    val snapshot = state.current
    return when {
        !state.permissionGranted -> "未授权：只能看到空卡片"
        snapshot == null -> "没有读到活跃会话 —— 请先在其他 App 里播放"
        else -> "来源 ${snapshot.packageName} · 会话状态 ${
            if (snapshot.isPlaying) "播放中" else if (snapshot.isBuffering) "缓冲中" else "已暂停"
        }"
    }
}

private fun openNotificationSettings(context: Context) {
    val ok = runCatching {
        context.startActivity(NotificationAccess.settingsIntent(context))
    }.isSuccess
    if (!ok) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

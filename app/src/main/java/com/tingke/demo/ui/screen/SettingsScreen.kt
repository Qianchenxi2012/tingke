package com.tingke.demo.ui.screen

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tingke.demo.media.NotificationAccess
import com.tingke.demo.ui.CaptureViewModel
import com.tingke.demo.ui.UpdatePhase
import com.tingke.demo.ui.UiState
import com.tingke.demo.ui.component.InkButton
import com.tingke.demo.ui.component.SectionLabel
import com.tingke.demo.ui.deco.WobbleUnderline
import com.tingke.demo.ui.theme.TingkeShapes
import com.tingke.demo.ui.theme.TingkeThemeId
import com.tingke.demo.ui.theme.TingkeType
import com.tingke.demo.ui.theme.tingkePalette

@Composable
fun SettingsScreen(
    state: UiState,
    vm: CaptureViewModel,
    onOpenDev: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = tingkePalette
    val context = LocalContext.current
    val scroll = rememberScrollState()
    var askClear by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.paper)
            .systemBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(20.dp))
        Text("设置", style = TingkeType.Display, color = palette.ink)
        Spacer(Modifier.height(6.dp))
        SectionLabel("纸、字、与一点规矩")
        Spacer(Modifier.height(22.dp))

        SectionLabel("纸样")
        Spacer(Modifier.height(12.dp))
        TingkeThemeId.entries.forEach { id ->
            ThemeRow(
                id = id,
                selected = state.themeId == id,
                onClick = { vm.setTheme(id) }
            )
        }

        Spacer(Modifier.height(26.dp))
        SectionLabel("记录")
        Spacer(Modifier.height(10.dp))
        SettingLine("已写下", "${state.captures.size} 条")
        SettingLine(
            label = "通知使用权",
            value = if (state.permissionGranted) "已开启" else "未开启",
            action = if (state.permissionGranted) null else "去开启",
            onAction = { openNotificationSettings(context) }
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "清空全部记录",
            modifier = Modifier.clickable { askClear = true }.padding(vertical = 8.dp),
            style = TingkeType.Body.copy(fontSize = 12.sp),
            color = palette.seal
        )

        Spacer(Modifier.height(26.dp))
        SectionLabel("更新")
        Spacer(Modifier.height(10.dp))
        val phase = state.updatePhase
        SettingLine(
            label = "检查更新",
            value = when (phase) {
                UpdatePhase.CHECKING -> "检查中…"
                UpdatePhase.DOWNLOADING -> "下载中 ${state.updateProgress}%"
                UpdatePhase.READY -> "已就绪 ${state.updateInfo?.version}"
                UpdatePhase.INSTALLING -> "等系统确认"
                UpdatePhase.ERROR -> "没连上"
                UpdatePhase.IDLE -> if (state.updateInfo != null) "已是最新" else "点一下检查"
            },
            action = when (phase) {
                UpdatePhase.DOWNLOADING, UpdatePhase.CHECKING -> null
                UpdatePhase.READY -> "安装"
                else -> "检查"
            },
            onAction = {
                if (phase == UpdatePhase.READY) vm.installUpdate() else vm.checkUpdate()
            }
        )

        if (phase == UpdatePhase.DOWNLOADING) {
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(palette.rule, TingkeShapes.Paper)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(state.updateProgress / 100f)
                        .height(2.dp)
                        .background(palette.accent, TingkeShapes.Paper)
                )
            }
        }

        Text(
            text = when {
                phase == UpdatePhase.READY ->
                    "新版本已经下载好，点「安装」交给系统确认即可，记录不会丢。"
                phase == UpdatePhase.ERROR ->
                    "这次没连上更新源，稍后再试。当前 ${appVersion(context)}"
                state.updateNeedsPermission ->
                    "还需要允许听刻「安装未知应用」，授权后会自动继续。"
                else ->
                    "每天启动时静默检查一次，有新版本会在后台下好，不用你去找链接。当前 ${appVersion(context)}"
            },
            style = TingkeType.Body.copy(fontSize = 11.sp),
            color = palette.inkFaint,
            modifier = Modifier.padding(top = 6.dp)
        )

        Spacer(Modifier.height(26.dp))
        SectionLabel("关于")
        Spacer(Modifier.height(10.dp))
        Text(
            text = "听刻只读系统媒体会话里的歌名、歌手、封面和进度，不截屏、不读通知内容。所有记录与封面都存在本机，不上传。",
            style = TingkeType.Body,
            color = palette.inkSoft
        )
        Spacer(Modifier.height(12.dp))
        VersionLine(
            version = appVersion(context),
            onUnlock = { vm.unlockDeveloper() }
        )

        state.updateInfo?.takeIf { !it.isNewer }?.let { info ->
            AlertDialog(
                onDismissRequest = { vm.dismissUpdate() },
                containerColor = palette.sheet,
                titleContentColor = palette.ink,
                textContentColor = palette.inkSoft,
                shape = TingkeShapes.Card,
                title = {
                    Text(
                        text = if (info.isNewer) "有新版本 ${info.version}" else "已经是最新",
                        style = TingkeType.Sub
                    )
                },
                text = {
                    Text(
                        text = if (info.isNewer) {
                            info.notes.ifBlank { "去 Release 页面看看改了什么。" } +
                                if (info.sizeBytes > 0) "\n\n安装包 ${info.sizeBytes / 1024 / 1024} MB" else ""
                        } else {
                            "当前 ${appVersion(context)}，没有更新的版本。"
                        },
                        style = TingkeType.Body
                    )
                },
                confirmButton = {},
                dismissButton = {
                    Text(
                        text = "算了",
                        modifier = Modifier.clickable { vm.dismissUpdate() }.padding(8.dp),
                        style = TingkeType.Body.copy(fontSize = 13.sp),
                        color = palette.inkSoft
                    )
                }
            )
        }

        if (state.devUnlocked) {
            Spacer(Modifier.height(18.dp))
            Text(
                text = "开发者选项",
                modifier = Modifier.clickable(onClick = onOpenDev).padding(vertical = 8.dp),
                style = TingkeType.Body.copy(fontSize = 12.sp),
                color = palette.inkSoft
            )
        }

        Spacer(Modifier.height(30.dp))
    }

    if (askClear) {
        AlertDialog(
            onDismissRequest = { askClear = false },
            containerColor = palette.sheet,
            titleContentColor = palette.ink,
            textContentColor = palette.inkSoft,
            shape = TingkeShapes.Card,
            title = { Text("清空全部记录？", style = TingkeType.Sub) },
            text = { Text("这会删掉 ${state.captures.size} 条记录，连同封面，无法恢复。", style = TingkeType.Body) },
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
private fun ThemeRow(id: TingkeThemeId, selected: Boolean, onClick: () -> Unit) {
    val palette = tingkePalette
    val target = com.tingke.demo.ui.theme.TingkePalettes.of(id)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 三色纸样：主色 / 辅色 / 强调，竖条并排（不是三张等宽卡片）
        Row(Modifier.width(46.dp).height(30.dp)) {
            Box(Modifier.weight(1f).height(30.dp).background(target.primary))
            Box(Modifier.weight(1f).height(30.dp).background(target.secondary))
            Box(Modifier.weight(1f).height(30.dp).background(target.accent))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(id.label, style = TingkeType.Title.copy(fontSize = 15.sp), color = palette.ink)
            Spacer(Modifier.height(2.dp))
            Text(
                id.hint,
                style = TingkeType.Body.copy(fontSize = 10.sp),
                color = palette.inkFaint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("在用", style = TingkeType.Meta.copy(fontSize = 9.sp), color = palette.inkSoft)
                Spacer(Modifier.height(2.dp))
                WobbleUnderline(
                    modifier = Modifier.width(22.dp).height(3.dp),
                    color = palette.accent.copy(alpha = 0.6f),
                    seed = 3L
                )
            }
        }
    }
}

@Composable
private fun SettingLine(
    label: String,
    value: String,
    action: String? = null,
    onAction: (() -> Unit)? = null
) {
    val palette = tingkePalette
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = TingkeType.Body.copy(fontSize = 12.sp), color = palette.inkSoft)
        Spacer(Modifier.weight(1f))
        if (action != null && onAction != null) {
            Box(
                Modifier
                    .border(0.5.dp, palette.edge, TingkeShapes.Button)
                    .clickable(onClick = onAction)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(action, style = TingkeType.Body.copy(fontSize = 11.sp), color = palette.ink)
            }
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = value,
            style = TingkeType.Meta.copy(fontSize = 11.sp),
            color = palette.inkFaint
        )
    }
}

@Composable
private fun VersionLine(version: String, onUnlock: () -> Unit) {
    val palette = tingkePalette
    var taps by remember { mutableIntStateOf(0) }
    var lastTapAt by remember { mutableStateOf(0L) }

    Text(
        text = "版本 $version",
        modifier = Modifier.pointerInput(Unit) {
            detectTapGestures {
                val now = System.currentTimeMillis()
                taps = if (now - lastTapAt < 1500L) taps + 1 else 1
                lastTapAt = now
                if (taps >= 7) {
                    taps = 0
                    onUnlock()
                }
            }
        }.padding(vertical = 6.dp),
        style = TingkeType.Meta.copy(fontSize = 10.sp),
        color = palette.inkFaint
    )
}

private fun openUrl(context: Context, url: String) {
    if (url.isBlank()) return
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.onFailure {
        Toast.makeText(context, "没有可用的浏览器", Toast.LENGTH_SHORT).show()
    }
}

private fun appVersion(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "—"
}.getOrDefault("—")

private fun openNotificationSettings(context: Context) {
    val ok = runCatching {
        context.startActivity(NotificationAccess.settingsIntent(context))
    }.isSuccess
    if (!ok) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

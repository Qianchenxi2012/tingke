package com.tingke.demo.ui.screen

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tingke.demo.media.NotificationAccess
import com.tingke.demo.media.TimeFmt
import com.tingke.demo.ui.CaptureViewModel
import com.tingke.demo.ui.UiState
import com.tingke.demo.ui.card.NoteStrip
import com.tingke.demo.ui.card.PolaroidCard
import com.tingke.demo.ui.card.PolaroidModel
import com.tingke.demo.ui.capture.PrintOverlay
import com.tingke.demo.ui.component.InkButton
import com.tingke.demo.ui.component.InkChip
import com.tingke.demo.ui.component.RuleField
import com.tingke.demo.ui.component.SectionLabel
import com.tingke.demo.ui.deco.CandyDots
import com.tingke.demo.ui.deco.Seal
import com.tingke.demo.ui.deco.Sparkle
import com.tingke.demo.ui.deco.Tilts
import com.tingke.demo.ui.theme.TingkeThemeId
import com.tingke.demo.ui.theme.TingkeType
import com.tingke.demo.ui.theme.tingkePalette

@Composable
fun CaptureScreen(
    state: UiState,
    vm: CaptureViewModel,
    scrollState: androidx.compose.foundation.ScrollState,
    modifier: Modifier = Modifier
) {
    val palette = tingkePalette
    val context = LocalContext.current
    val snapshot = state.current

    // 保存后播一次出片：白闪 → 吐纸 → 显影 → 抬起飞向手账
    var printing by remember { mutableStateOf(false) }
    LaunchedEffect(state.savedTick) {
        if (state.savedTick > 0) printing = true
    }

    Box(modifier.fillMaxSize().background(palette.paper)) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(20.dp))

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("听刻", style = TingkeType.Display, color = palette.ink)
                Spacer(Modifier.height(6.dp))
                SectionLabel("把这一秒留下来")
            }
            ThemeMark()
        }

        Spacer(Modifier.height(18.dp))

        if (!state.permissionGranted) {
            PermissionCard { openNotificationSettings(context) }
            Spacer(Modifier.height(14.dp))
        }

        // 焦点：当前播放的拍立得
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            PolaroidCard(
                model = snapshot?.let {
                    PolaroidModel(
                        title = it.title,
                        creator = it.creator,
                        platform = it.platform.label,
                        positionMs = it.positionMs,
                        durationMs = it.durationMs,
                        live = true,
                        cover = it.cover,
                        seedKey = it.packageName + it.title
                    )
                } ?: PolaroidModel(
                    title = "还没有在播放的内容",
                    creator = "打开网易云音乐或 B 站开始播放",
                    platform = null,
                    showInitial = false,
                    seedKey = "empty"
                ),
                width = state.devPreviewWidthDp.dp,
                tilt = if (snapshot == null) -1.8f else Tilts[1]
            )
        }

        Spacer(Modifier.height(14.dp))

        if (state.segment != null) {
            Text(
                text = "片段 " + TimeFmt.range(state.segment!!.first, state.segment!!.second),
                style = TingkeType.Meta,
                color = palette.inkFaint
            )
            Spacer(Modifier.height(10.dp))
        }

        if (state.sessions.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.sessions.forEach { session ->
                    com.tingke.demo.ui.component.InkChip(
                        text = session.platform.label,
                        selected = state.current?.packageName == session.packageName,
                        onClick = { vm.selectSession(session.packageName) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        SectionLabel("此刻的感受")
        Spacer(Modifier.height(10.dp))
        RuleField(
            value = state.note,
            onValueChange = vm::updateNote,
            placeholder = if (snapshot != null) "几个字就够，比如「这句副歌想哭」" else "先到别的 App 里播放一首歌",
            enabled = snapshot != null,
            seed = 11L
        )

        Spacer(Modifier.height(18.dp))

        // ---- 标签：最近用过的直接点，也能临时新建 ----
        SectionLabel("贴个标签")
        Spacer(Modifier.height(8.dp))

        if (state.recentTags.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.recentTags.take(10).forEach { tag ->
                    InkChip(
                        text = "#" + tag,
                        selected = tag in state.draftTags,
                        onClick = { vm.toggleTag(tag) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        Row(verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) {
                RuleField(
                    value = state.tagDraft,
                    onValueChange = vm::updateTagDraft,
                    placeholder = "新标签，最多 8 个字",
                    enabled = snapshot != null,
                    seed = 23L
                )
            }
            Spacer(Modifier.width(10.dp))
            InkButton(
                text = "加上",
                onClick = vm::addTagFromDraft,
                enabled = snapshot != null && state.tagDraft.isNotBlank(),
                filled = false
            )
        }

        if (state.draftTags.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.draftTags.forEach { tag ->
                    InkChip(text = "#" + tag + " ×", selected = true, onClick = { vm.toggleTag(tag) })
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            InkButton(
                text = if (state.segmentStartMs == null) "标记片段" else "重标起点",
                onClick = vm::markSegmentStart,
                enabled = snapshot != null,
                filled = false
            )
            Spacer(Modifier.weight(1f))
            InkButton(
                text = "记下来",
                onClick = vm::save,
                enabled = snapshot != null
            )
        }

        if (state.error != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "读不到播放信息，去设置看看通知使用权",
                style = TingkeType.Body.copy(fontSize = 11.sp),
                color = palette.inkFaint
            )
        }

        Spacer(Modifier.height(36.dp))
    }

        if (printing) {
            val latest = state.captures.firstOrNull()
            if (latest != null) {
                PrintOverlay(
                    visible = true,
                    model = PolaroidModel(
                        title = latest.title,
                        creator = latest.creator,
                        platform = latest.platformLabel,
                        positionMs = latest.positionMs,
                        durationMs = latest.durationMs,
                        cover = snapshot?.cover,
                        coverFile = latest.coverFile,
                        seedKey = latest.id
                    ),
                    width = state.devPreviewWidthDp.dp,
                    onFinished = { printing = false }
                )
            } else {
                printing = false
            }
        }
    }
}

/** 页头右侧的主题标记：三种主题各用一种装饰，密度控制为每屏 1 个。 */
@Composable
private fun ThemeMark() {
    val palette = tingkePalette
    when (palette.id) {
        TingkeThemeId.MACARON -> Sparkle(color = palette.accent, size = 16.dp)
        TingkeThemeId.FRESH -> CandyDots(color = palette.secondary)
        TingkeThemeId.GOUACHE -> Seal(text = "听刻", color = palette.seal, size = 34.dp)
    }
}

@Composable
private fun PermissionCard(onOpen: () -> Unit) {
    val palette = tingkePalette
    Column(
        Modifier
            .fillMaxWidth()
            .background(palette.sheet, com.tingke.demo.ui.theme.TingkeShapes.Card)
            .padding(16.dp)
    ) {
        Text("还差一步：允许读取播放信息", style = TingkeType.Title.copy(fontSize = 15.sp), color = palette.ink)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Android 不允许普通应用直接读别人的播放状态，需要你在系统设置里授予「通知使用权」。只用它读歌名、歌手、封面和进度，不读任何通知内容。",
            style = TingkeType.Body,
            color = palette.inkSoft
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.widthIn(max = 260.dp)) {
            InkButton(text = "去开启", onClick = onOpen)
        }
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

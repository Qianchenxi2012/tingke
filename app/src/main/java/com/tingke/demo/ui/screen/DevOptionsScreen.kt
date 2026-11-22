package com.tingke.demo.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tingke.demo.ui.CaptureViewModel
import com.tingke.demo.ui.UiState
import com.tingke.demo.ui.component.InkChip
import com.tingke.demo.ui.component.InkTextButton
import com.tingke.demo.ui.component.SectionLabel
import com.tingke.demo.ui.theme.TingkeType
import com.tingke.demo.ui.theme.tingkePalette

/**
 * 开发者选项：所有调试性质的东西都收在这里。
 * 正常界面不出现任何日志、包名、会话数之类的信息。
 */
@Composable
fun DevOptionsScreen(
    state: UiState,
    vm: CaptureViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = tingkePalette
    val scroll = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.paper)
            .systemBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        InkTextButton(text = "‹ 返回设置", onClick = onBack)
        Spacer(Modifier.height(12.dp))
        Text("开发者选项", style = TingkeType.Display, color = palette.ink)
        Spacer(Modifier.height(6.dp))
        SectionLabel("仅在连点版本号 7 次后出现")
        Spacer(Modifier.height(22.dp))

        SectionLabel("预览宽度")
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(280, 320, 380).forEach { width ->
                InkChip(
                    text = "${width}dp",
                    selected = state.devPreviewWidthDp == width,
                    onClick = { vm.setDevPreviewWidth(width) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "只影响记录页那张拍立得的宽度，用来回归窄容器布局。",
            style = TingkeType.Body.copy(fontSize = 11.sp),
            color = palette.inkFaint
        )

        Spacer(Modifier.height(26.dp))
        SectionLabel("读取状态")
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .border(0.5.dp, palette.edge)
                .padding(12.dp)
        ) {
            DebugLine("活跃会话", state.sessions.size.toString())
            DebugLine("读取状态", state.error ?: "正常")
            val snapshot = state.current
            if (snapshot == null) {
                DebugLine("当前会话", "无")
            } else {
                DebugLine("包名", snapshot.packageName)
                DebugLine("进度", "${snapshot.positionMs} / ${snapshot.durationMs}")
                snapshot.debugFields.forEach { (key, value) ->
                    DebugLine(key, value)
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        InkTextButton(text = "手动刷新一次", onClick = vm::refreshNow)

        Spacer(Modifier.height(22.dp))
        InkTextButton(text = "关闭开发者选项", onClick = vm::relockDeveloper)

        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun DebugLine(key: String, value: String) {
    val palette = tingkePalette
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            text = key,
            modifier = Modifier.height(14.dp),
            style = TingkeType.Meta.copy(fontSize = 9.sp),
            color = palette.inkFaint
        )
        Spacer(Modifier.padding(horizontal = 6.dp))
        Text(
            text = value,
            style = TingkeType.Meta.copy(fontSize = 9.sp),
            color = palette.inkSoft
        )
    }
}

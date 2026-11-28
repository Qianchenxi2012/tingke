package com.tingke.demo.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tingke.demo.ui.deco.WobbleUnderline
import com.tingke.demo.ui.screen.CaptureScreen
import com.tingke.demo.ui.screen.DevOptionsScreen
import com.tingke.demo.ui.screen.JournalScreen
import com.tingke.demo.ui.screen.PosterScreen
import com.tingke.demo.ui.screen.SettingsScreen
import com.tingke.demo.ui.theme.TingkeTheme
import com.tingke.demo.ui.theme.TingkeType
import com.tingke.demo.ui.theme.tingkePalette

private val TABS = listOf("记录", "手账", "海报", "设置")

/**
 * 根容器：主题解析 + 三页切换 + 底部导航。
 * 三页的滚动状态都提到了这里，切页不丢位置。
 */
@Composable
fun TingkeRoot() {
    val vm: CaptureViewModel = viewModel()
    val state by vm.state.collectAsState()
    val context = LocalContext.current

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showDev by rememberSaveable { mutableStateOf(false) }
    val captureScroll = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.onResumeCheck()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 保存后自动落到手账页：写下的那一刻就该看见它被贴上去
    LaunchedEffect(state.savedTick) {
        if (state.savedTick > 0) {
            // 等出片动画走完（白闪 → 吐纸 → 显影 → 抬起飞走）再切页
            kotlinx.coroutines.delay(1_320)
            showDev = false
            tab = 1
            Toast.makeText(context, "贴好了", Toast.LENGTH_SHORT).show()
        }
    }

    TingkeTheme(id = state.themeId) {
        val palette = tingkePalette
        SystemBarAppearance(darkIcons = true)

        Column(Modifier.fillMaxSize().background(palette.paper)) {
            Box(Modifier.weight(1f)) {
                val page = when {
                    tab == 0 -> 0
                    tab == 1 -> 1
                    tab == 2 -> 2
                    showDev -> 4
                    else -> 3
                }
                AnimatedContent(
                    targetState = page,
                    transitionSpec = {
                        val forward = targetState >= initialState
                        // 420ms：比 Material 默认慢一档，接近 iOS 转场的观感
                        val enter = slideInHorizontally(tween(420, easing = FastOutSlowInEasing)) { w ->
                            if (forward) w / 6 else -w / 6
                        } + fadeIn(tween(360, easing = FastOutSlowInEasing))
                        val exit = slideOutHorizontally(tween(420, easing = FastOutSlowInEasing)) { w ->
                            if (forward) -w / 8 else w / 8
                        } + fadeOut(tween(300, easing = FastOutSlowInEasing))
                        (enter togetherWith exit).using(SizeTransform(clip = false))
                    },
                    label = "page"
                ) { current ->
                    when (current) {
                        0 -> CaptureScreen(state = state, vm = vm, scrollState = captureScroll)
                        1 -> JournalScreen(state = state, vm = vm)
                        2 -> PosterScreen(captures = state.captures)
                        4 -> DevOptionsScreen(state = state, vm = vm, onBack = { showDev = false })
                        else -> SettingsScreen(state = state, vm = vm, onOpenDev = { showDev = true })
                    }
                }
            }
            PaperNavBar(selected = tab, onSelect = {
                tab = it
                showDev = false
            })
        }
    }
}

/** 底部导航：只有页码、汉字和一条手抖下划线，没有图标、没有涟漪、没有投影。 */
@Composable
private fun PaperNavBar(selected: Int, onSelect: (Int) -> Unit) {
    val palette = tingkePalette
    Column(Modifier.fillMaxWidth().background(palette.paper)) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(palette.rule))
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(58.dp)
        ) {
            TABS.forEachIndexed { index, label ->
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(index) },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "0${index + 1}",
                        style = TingkeType.Meta.copy(fontSize = 9.sp),
                        color = if (selected == index) palette.inkSoft else palette.inkFaint
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = label,
                        style = TingkeType.Body.copy(
                            fontSize = 12.sp,
                            letterSpacing = 1.sp
                        ),
                        color = if (selected == index) palette.ink else palette.inkFaint
                    )
                    Spacer(Modifier.height(4.dp))
                    if (selected == index) {
                        WobbleUnderline(
                            modifier = Modifier.width(26.dp).height(3.dp),
                            color = palette.accent.copy(alpha = 0.7f),
                            seed = index.toLong()
                        )
                    } else {
                        Spacer(Modifier.width(26.dp).height(3.dp))
                    }
                }
            }
        }
    }
}

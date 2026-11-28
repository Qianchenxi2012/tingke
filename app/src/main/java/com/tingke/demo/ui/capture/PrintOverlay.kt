package com.tingke.demo.ui.capture

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tingke.demo.ui.card.PolaroidCard
import com.tingke.demo.ui.card.PolaroidModel
import com.tingke.demo.ui.theme.TingkeShapes
import com.tingke.demo.ui.theme.tingkePalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 出片：先是一道白闪，然后相纸从上沿被"吐"出来（按高度裁切），
 * 停稳后影像慢慢显影（白幕退去），最后抬起、缩小，飞向手账。
 *
 * 三段分别用独立 Animatable，互不阻塞，节奏上留了 140ms 的停顿——
 * 显影没完就飞走会显得很赶。
 */
@Composable
fun PrintOverlay(
    visible: Boolean,
    model: PolaroidModel,
    width: Dp,
    onFinished: () -> Unit
) {
    if (!visible) return
    val palette = tingkePalette

    val reveal = remember { Animatable(0f) }
    val develop = remember { Animatable(0f) }
    val lift = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            flash.animateTo(1f, tween(80, easing = LinearEasing))
            flash.animateTo(0f, tween(280, easing = FastOutLinearInEasing))
        }
        // 吐纸与显影同时开始，显影略晚一点，视觉上像"纸先出来、影像再浮现"
        launch {
            delay(160)
            develop.animateTo(1f, tween(720, easing = LinearEasing))
        }
        reveal.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
        delay(120)
        lift.animateTo(1f, tween(540, easing = FastOutSlowInEasing))
        onFinished()
    }

    val cardHeight = width * 1.216f
    val travel = with(androidx.compose.ui.platform.LocalDensity.current) { 380.dp.toPx() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.34f * (1f - lift.value))),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .width(width)
                .graphicsLayer {
                    val scale = 1f - 0.52f * lift.value
                    scaleX = scale
                    scaleY = scale
                    translationY = -travel * lift.value
                    rotationZ = -7f * lift.value
                    alpha = 1f - lift.value * 0.9f
                }
        ) {
            // 裁切容器：高度随 reveal 增长，卡面从顶部逐渐露出来
            Box(
                Modifier
                    .width(width)
                    .height(cardHeight * reveal.value.coerceIn(0.02f, 1f))
                    .clipToBounds()
            ) {
                Box(Modifier.width(width)) {
                    PolaroidCard(
                        model = model,
                        width = width,
                        tilt = 0f,
                        showTape = false
                    )
                    // 显影：一层白幕盖在整张相纸上，逐渐退去
                    if (develop.value < 1f) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .background(Color.White.copy(alpha = 0.94f * (1f - develop.value)))
                        )
                    }
                }
            }

            // 出片口的暗边：只有还在吐纸时才画
            if (reveal.value < 1f) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .width(width)
                        .height(2.dp)
                        .background(palette.inkFaint.copy(alpha = 0.35f))
                )
            }
        }

        // 白闪
        if (flash.value > 0.01f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = flash.value * 0.55f))
            )
        }
    }
}

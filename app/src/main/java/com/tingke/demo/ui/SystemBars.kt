package com.tingke.demo.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * 声明当前页面的状态栏 / 导航栏图标该用什么颜色。
 *
 * 手账页永远是浅色纸，采集页跟随系统深浅色 —— 两页底色不同，
 * 而 enableEdgeToEdge() 只在启动时按系统模式定一次，
 * 所以切页时必须各自重新声明，否则会出现"深色图标压在深色背景上"看不见的情况。
 *
 * @param darkIcons true = 深色图标（用于浅色背景）
 */
@Composable
fun SystemBarAppearance(darkIcons: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = view.context.findActivity()?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = darkIcons
        controller.isAppearanceLightNavigationBars = darkIcons
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

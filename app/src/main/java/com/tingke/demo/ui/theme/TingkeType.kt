package com.tingke.demo.ui.theme

// 待替换点：FONT_SWAP
// 字体文件 res/font/tingke_serif_medium.ttf 由另一条工作流产出，当前可能尚不存在。
// 字体就绪后，仅需把下面 TitleFamily 一行替换为：
// val TitleFamily: FontFamily = FontFamily(Font(R.font.tingke_serif_medium, FontWeight.Medium))
// 并补上 import androidx.compose.ui.text.font.Font 与 com.tingke.demo.R。

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.tingke.demo.R

/**
 * 字号比例 1 : 0.72 : 0.6，基准 17sp（正文族 12sp / 10sp / 9sp 分别对应注释与元信息）。
 */
object TingkeType {

    /**
     * 标题族：霞鹜文楷子集（SIL OFL 1.1，见 assets/licenses/OFL-tingke-serif.txt）。
     * 只覆盖本项目 UI 文案用到的 307 个字形，约 106KB；用户内容（歌名/歌手/感受）仍走系统 Serif。
     */
    val TitleFamily: FontFamily = FontFamily(Font(R.font.tingke_serif_medium, FontWeight.Medium))

    /** 基准标题 17sp */
    val Title = TextStyle(
        fontFamily = TitleFamily,
        fontSize = 17.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.6.sp,
        fontWeight = FontWeight.Medium
    )

    /** 大标题 27sp */
    val Display = TextStyle(
        fontFamily = TitleFamily,
        fontSize = 27.sp,
        lineHeight = 34.sp,
        letterSpacing = 1.5.sp,
        fontWeight = FontWeight.Medium
    )

    /** 次级标题 19sp */
    val Sub = TextStyle(
        fontFamily = TitleFamily,
        fontSize = 19.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.8.sp
    )

    /** 正文 12sp */
    val Body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.3.sp
    )

    /** 元信息 10sp */
    val Meta = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )

    /** 极小字 9sp */
    val Micro = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 9.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.6.sp
    )

    /**
     * 标签字：来源标签、分区标题、按钮。比正文更粗、字距更大，
     * 与「楷体标题 / 宋体正文 / 等宽数字」形成第四种声音。
     */
    val Label = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 1.0.sp,
        fontWeight = FontWeight.Medium
    )

    val typography = Typography(
        displayLarge = Display,
        displayMedium = Display.copy(fontSize = 24.sp, lineHeight = 30.sp),
        displaySmall = Display.copy(fontSize = 22.sp, lineHeight = 28.sp),
        headlineLarge = Sub.copy(fontSize = 21.sp, lineHeight = 28.sp),
        headlineMedium = Sub.copy(fontSize = 20.sp, lineHeight = 27.sp),
        headlineSmall = Sub,
        titleLarge = Title,
        titleMedium = Title.copy(fontSize = 15.sp, lineHeight = 21.sp, letterSpacing = 0.5.sp),
        titleSmall = Title.copy(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.4.sp),
        bodyLarge = Body.copy(fontSize = 14.sp, lineHeight = 22.sp),
        bodyMedium = Body,
        bodySmall = Body.copy(fontSize = 11.sp, lineHeight = 17.sp),
        labelLarge = Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
        labelMedium = Meta,
        labelSmall = Micro
    )
}

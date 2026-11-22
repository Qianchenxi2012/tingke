package com.tingke.demo.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** 主题标识。key 用于持久化，label / hint 用于设置页展示。 */
enum class TingkeThemeId(val key: String, val label: String, val hint: String) {
    MACARON("macaron", "马卡龙", "奶油纸与樱花粉"),
    FRESH("fresh", "小清新", "青瓷绿与雾蓝"),
    GOUACHE("gouache", "水粉", "群青与赭石");

    companion object {
        fun of(key: String?): TingkeThemeId =
            entries.firstOrNull { it.key == key } ?: MACARON
    }
}

/**
 * 一套完整的纸质视觉令牌。
 * 字段顺序固定：tapes 恒为 4 个，顺序不可变。
 */
@Immutable
data class TingkePalette(
    val id: TingkeThemeId,
    val paper: Color,
    val sheet: Color,
    val sheetBack: Color,
    val edge: Color,
    val rule: Color,
    val ink: Color,
    val inkSoft: Color,
    val inkFaint: Color,
    val primary: Color,
    val secondary: Color,
    val accent: Color,
    val quaternary: Color,
    val seal: Color,
    /** 批改红笔：三个主题共用一个色，保证「红圈/箭头」始终是同一支笔 */
    val penRed: Color,
    val onPrimary: Color,
    val tapes: List<Color>
)

object TingkePalettes {

    val Macaron: TingkePalette = TingkePalette(
        id = TingkeThemeId.MACARON,
        paper = Color(0xFFFAF3E7),
        sheet = Color(0xFFFFFCF5),
        sheetBack = Color(0xFFEFE3CE),
        edge = Color(0xFFE8DCC6),
        rule = Color(0xFFDECFB4),
        ink = Color(0xFF3A3330),
        inkSoft = Color(0xFF6F655C),
        inkFaint = Color(0xFFA2958A),
        primary = Color(0xFFEFA9B4),
        secondary = Color(0xFFA8D8C8),
        accent = Color(0xFFE8B45C),
        quaternary = Color(0xFFA8D8C8),
        seal = Color(0xFFC4705F),
        penRed = Color(0xFFC0392B),
        onPrimary = Color(0xFF3A3330),
        tapes = listOf(
            Color(0xFFF3C9D0),
            Color(0xFFCDE6DA),
            Color(0xFFF0DDAE),
            Color(0xFFE6DBF0)
        )
    )

    val Fresh: TingkePalette = TingkePalette(
        id = TingkeThemeId.FRESH,
        paper = Color(0xFFF3F7F2),
        sheet = Color(0xFFFCFEFB),
        sheetBack = Color(0xFFE6EEE7),
        edge = Color(0xFFDCE7DE),
        rule = Color(0xFFCFDDD3),
        ink = Color(0xFF2C3A36),
        inkSoft = Color(0xFF5F726B),
        inkFaint = Color(0xFF92A29B),
        primary = Color(0xFF7FB8A4),
        secondary = Color(0xFFA9C6D6),
        accent = Color(0xFFE0C97F),
        quaternary = Color(0xFFA9C6D6),
        seal = Color(0xFF5F7F74),
        penRed = Color(0xFFC0392B),
        onPrimary = Color(0xFF2C3A36),
        tapes = listOf(
            Color(0xFFCFE3DC),
            Color(0xFFD3E1EA),
            Color(0xFFE8E4C6),
            Color(0xFFE3D8E8)
        )
    )

    val Gouache: TingkePalette = TingkePalette(
        id = TingkeThemeId.GOUACHE,
        paper = Color(0xFFF2EBDD),
        sheet = Color(0xFFFBF7EF),
        sheetBack = Color(0xFFE8DFCB),
        edge = Color(0xFFDED3BC),
        rule = Color(0xFFD2C6AC),
        ink = Color(0xFF2B2620),
        inkSoft = Color(0xFF6B6257),
        inkFaint = Color(0xFF9C9081),
        primary = Color(0xFF4A6FA5),
        secondary = Color(0xFFC08A5E),
        accent = Color(0xFFC4553F),
        quaternary = Color(0xFF7E9273),
        seal = Color(0xFFC4553F),
        penRed = Color(0xFFC0392B),
        onPrimary = Color(0xFFFBF7EF),
        tapes = listOf(
            Color(0xFFB9C7DE),
            Color(0xFFD8BC9E),
            Color(0xFFD9A79A),
            Color(0xFFBFCDB4)
        )
    )

    fun of(id: TingkeThemeId): TingkePalette = when (id) {
        TingkeThemeId.MACARON -> Macaron
        TingkeThemeId.FRESH -> Fresh
        TingkeThemeId.GOUACHE -> Gouache
    }
}

val LocalTingkePalette = staticCompositionLocalOf { TingkePalettes.Macaron }

val tingkePalette: TingkePalette
    @Composable
    @ReadOnlyComposable
    get() = LocalTingkePalette.current

/** 令牌 → Material3 配色。仅做透传，不在此引入额外色值。 */
fun TingkePalette.toColorScheme(): ColorScheme = lightColorScheme(
    background = paper,
    onBackground = ink,
    surface = sheet,
    onSurface = ink,
    surfaceVariant = sheetBack,
    onSurfaceVariant = inkSoft,
    outline = edge,
    outlineVariant = rule,
    primary = primary,
    onPrimary = onPrimary,
    secondary = secondary,
    onSecondary = ink,
    tertiary = accent,
    onTertiary = ink,
    error = seal,
    onError = sheet,
    scrim = ink
)

@Composable
fun TingkeTheme(id: TingkeThemeId, content: @Composable () -> Unit) {
    val palette = TingkePalettes.of(id)
    CompositionLocalProvider(LocalTingkePalette provides palette) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            shapes = TingkeShapes.shapes,
            typography = TingkeType.typography,
            content = content
        )
    }
}

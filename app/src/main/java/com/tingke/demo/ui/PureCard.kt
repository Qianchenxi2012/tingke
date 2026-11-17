package com.tingke.demo.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tingke.demo.media.PlayerSnapshot
import com.tingke.demo.media.TimeFmt

private data class CardPalette(
    val panel: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val track: Color,
    val placeholder: Color
)

private val DarkPalette = CardPalette(
    panel = Color(0xFF141416),
    border = Color(0x1FFFFFFF),
    textPrimary = Color(0xFFF2F2F4),
    textSecondary = Color(0xB3FFFFFF),
    textTertiary = Color(0x66FFFFFF),
    track = Color(0x1FFFFFFF),
    placeholder = Color(0xFF26262B)
)

private val LightPalette = CardPalette(
    panel = Color(0xFFFFFFFF),
    border = Color(0x14000000),
    textPrimary = Color(0xFF16161A),
    textSecondary = Color(0x99000000),
    textTertiary = Color(0x5C000000),
    track = Color(0x14000000),
    placeholder = Color(0xFFE8E8ED)
)

/**
 * 纯净播放卡。
 *
 * 刻意不画：状态栏、导航栏、播放器按钮组、任何平台 UI —— 所有像素都是自己画的，
 * 因此不存在「截图里有别人的东西」这个问题。
 *
 * 宽度自适应：260dp 左右的窄容器（华为侧边面板 / 服务卡片）会切到紧凑布局。
 */
@Composable
fun PureCard(
    snapshot: PlayerSnapshot?,
    note: String? = null,
    segment: Pair<Long, Long>? = null,
    dark: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = if (dark) DarkPalette else LightPalette
    val accent = remember(snapshot?.identity, dark) { accentFromCover(snapshot?.cover, dark) }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = palette.panel,
        border = BorderStroke(0.5.dp, palette.border)
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 300.dp
            val spacious = maxWidth >= 380.dp
            if (snapshot == null) {
                EmptyBody(palette = palette, compact = compact)
            } else {
                CardBody(
                    snapshot = snapshot,
                    note = note,
                    segment = segment,
                    palette = palette,
                    accent = accent,
                    compact = compact,
                    spacious = spacious
                )
            }
        }
    }
}

@Composable
private fun CardBody(
    snapshot: PlayerSnapshot,
    note: String?,
    segment: Pair<Long, Long>?,
    palette: CardPalette,
    accent: Color,
    compact: Boolean,
    spacious: Boolean
) {
    val coverSize: Dp = when {
        compact -> 44.dp
        spacious -> 68.dp
        else -> 56.dp
    }
    val pad: Dp = if (compact) 14.dp else 16.dp

    Column(Modifier.fillMaxWidth().padding(pad)) {

        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverArt(snapshot, coverSize, palette, accent)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = snapshot.title,
                    color = palette.textPrimary,
                    fontSize = if (spacious) 16.sp else 15.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = if (spacious) 21.sp else 20.sp,
                    maxLines = if (compact) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = snapshot.creator ?: "未知歌手 / UP主",
                        color = if (snapshot.creator == null) palette.textTertiary else palette.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!compact) {
                        Spacer(Modifier.width(6.dp))
                        PlatformBadge(snapshot, accent)
                    }
                }
            }
        }

        Spacer(Modifier.height(if (compact) 12.dp else 16.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = TimeFmt.clock(snapshot.positionMs),
                color = palette.textPrimary,
                fontSize = if (compact) 13.sp else 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (snapshot.hasDuration) "/ " + TimeFmt.clock(snapshot.durationMs) else "/ 时长未知",
                color = palette.textTertiary,
                fontSize = 12.sp
            )
            Spacer(Modifier.weight(1f))
            if (snapshot.trackTotal > 1 && snapshot.trackIndex > 0) {
                Text(
                    text = "P${snapshot.trackIndex}/${snapshot.trackTotal}",
                    color = palette.textTertiary,
                    fontSize = 11.sp
                )
            } else if (snapshot.isBuffering) {
                Text(text = "缓冲中", color = palette.textTertiary, fontSize = 11.sp)
            } else if (!snapshot.isPlaying) {
                Text(text = "已暂停", color = palette.textTertiary, fontSize = 11.sp)
            }
        }

        Spacer(Modifier.height(8.dp))

        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape)
                .background(palette.track)
        ) {
            if (snapshot.hasDuration) {
                if (snapshot.progress > 0.001f) {
                    Box(
                        Modifier
                            .fillMaxWidth(snapshot.progress)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(accent)
                    )
                }
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.30f))
                )
            }
        }

        if (!compact) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (snapshot.hasDuration) {
                    TimeFmt.spoken(snapshot.positionMs)
                } else {
                    "直播 / 时长未知，只记录时间点"
                },
                color = palette.textTertiary,
                fontSize = 11.sp
            )
        }

        if (segment != null) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accent.copy(alpha = 0.14f)
            ) {
                Text(
                    text = "片段 " + TimeFmt.range(segment.first, segment.second),
                    color = accent,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        if (!note.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .width(2.dp)
                        .height(15.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.75f))
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = note,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!compact) {
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = snapshot.platform.label,
                    color = palette.textTertiary,
                    fontSize = 10.sp,
                    letterSpacing = 0.4.sp
                )
                Text(
                    text = "听刻",
                    color = palette.textTertiary,
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp
                )
            }
        }
    }
}

@Composable
private fun PlatformBadge(snapshot: PlayerSnapshot, accent: Color) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = accent.copy(alpha = 0.14f)
    ) {
        Text(
            text = snapshot.platform.label,
            color = accent,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun CoverArt(
    snapshot: PlayerSnapshot,
    size: Dp,
    palette: CardPalette,
    accent: Color
) {
    val shape = RoundedCornerShape(if (size >= 60.dp) 14.dp else 10.dp)
    val bitmap = snapshot.cover
    val image = remember(bitmap) { bitmap?.asImageBitmap() }

    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(palette.placeholder),
        contentAlignment = Alignment.Center
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            // 没有封面时用主题色兜底，而不是一个空白灰块
            Box(Modifier.fillMaxSize().background(accent.copy(alpha = 0.26f)))
            Text(
                text = snapshot.title.take(1),
                color = accent,
                fontSize = (size.value / 2.4f).sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun EmptyBody(palette: CardPalette, compact: Boolean) {
    Column(Modifier.fillMaxWidth().padding(if (compact) 16.dp else 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(if (compact) 36.dp else 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.placeholder)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "还没有在播放的内容",
                    color = palette.textSecondary,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "打开网易云音乐或 B 站开始播放",
                    color = palette.textTertiary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 主题色

/**
 * 从封面里取一个可用作强调色的颜色。
 * 只取饱和度高、亮度够的像素做平均，避免整张图偏灰时得到一个脏色。
 */
private fun accentFromCover(bitmap: Bitmap?, dark: Boolean): Color {
    val fallback = if (dark) Color(0xFFEF9F27) else Color(0xFFB4690E)
    if (bitmap == null || bitmap.width < 4 || bitmap.height < 4) return fallback

    return runCatching {
        val sample = Bitmap.createScaledBitmap(bitmap, 24, 24, false)
        var red = 0L
        var green = 0L
        var blue = 0L
        var count = 0
        val hsv = FloatArray(3)
        for (y in 0 until sample.height) {
            for (x in 0 until sample.width) {
                val pixel = sample.getPixel(x, y)
                android.graphics.Color.colorToHSV(pixel, hsv)
                if (hsv[1] > 0.22f && hsv[2] > 0.18f) {
                    red += android.graphics.Color.red(pixel)
                    green += android.graphics.Color.green(pixel)
                    blue += android.graphics.Color.blue(pixel)
                    count++
                }
            }
        }
        if (count == 0) return@runCatching fallback

        val averaged = android.graphics.Color.rgb(
            (red / count).toInt(),
            (green / count).toInt(),
            (blue / count).toInt()
        )
        val out = FloatArray(3)
        android.graphics.Color.colorToHSV(averaged, out)
        out[1] = out[1].coerceAtLeast(0.45f)
        out[2] = if (dark) 0.92f else 0.62f
        Color(android.graphics.Color.HSVToColor(out))
    }.getOrDefault(fallback)
}

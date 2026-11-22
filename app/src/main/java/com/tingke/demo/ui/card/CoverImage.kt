package com.tingke.demo.ui.card

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.tingke.demo.data.CoverStore
import com.tingke.demo.ui.deco.splitMix
import com.tingke.demo.ui.theme.TingkeType
import com.tingke.demo.ui.theme.tingkePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.util.LruCache

/** 封面位图内存缓存：8MB，按 KB 计size。列表来回滚动时避免反复解码。 */
private object CoverCache {
    private val lru = object : LruCache<String, Bitmap>(8 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun get(name: String): Bitmap? = lru.get(name)
    fun put(name: String, bitmap: Bitmap) { lru.put(name, bitmap) }
    fun clear() { lru.evictAll() }
}

/** 清空内存里的封面缓存：删除全部记录后调用，避免已删文件仍显示。 */
fun clearCoverMemoryCache() = CoverCache.clear()

/** 按文件名异步读封面；命中缓存时同步返回，不会闪一下。 */
@Composable
fun rememberCoverBitmap(file: String?): Bitmap? {
    if (file.isNullOrBlank()) return null
    val context = LocalContext.current
    val cached = remember(file) { CoverCache.get(file) }
    var loaded by remember(file) { mutableStateOf<Bitmap?>(cached) }

    LaunchedEffect(file) {
        if (loaded != null) return@LaunchedEffect
        val bitmap = withContext(Dispatchers.IO) { CoverStore(context).load(file) }
        if (bitmap != null) {
            CoverCache.put(file, bitmap)
            loaded = bitmap
        }
    }
    return loaded
}

/**
 * 封面区：真实封面 > 实时内存位图 > 水彩兜底。
 * 兜底不是灰块 —— 三团半透明颜料 + 首字，避免"空状态像占位图"。
 */
@Composable
fun CoverImage(
    bitmap: Bitmap? = null,
    file: String? = null,
    title: String,
    seed: Long,
    showInitial: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = tingkePalette
    val fromDisk = rememberCoverBitmap(file)
    val resolved = bitmap ?: fromDisk
    val image = remember(resolved) { resolved?.asImageBitmap() }

    Box(modifier.background(palette.sheetBack), contentAlignment = Alignment.Center) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            WatercolorCover(title = title, seed = seed, showInitial = showInitial)
        }
    }
}

/** 水彩底：三团柔边晕染 + 首字。用径向渐变而不是硬边圆，避免叠成"靶心"。 */
@Composable
private fun WatercolorCover(title: String, seed: Long, showInitial: Boolean) {
    val palette = tingkePalette
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val base = size.minDimension
            // 圆心分散到三个角，彼此只轻微交叠，中心留白放字
            val blobs = listOf(
                Triple(palette.primary, 0.42f to 0.36f, 0.56f) to 0.58f,
                Triple(palette.secondary, 0.28f to 0.74f, 0.42f) to 0.50f,
                Triple(palette.accent, 0.84f to 0.80f, 0.26f) to 0.40f
            )
            blobs.forEachIndexed { index, (blob, alpha) ->
                val (color, pos, radiusRatio) = blob
                val jitterX = (splitMix(seed, index * 2) - 0.5f) * 0.10f
                val jitterY = (splitMix(seed, index * 2 + 1) - 0.5f) * 0.10f
                val center = Offset(
                    size.width * (pos.first + jitterX),
                    size.height * (pos.second + jitterY)
                )
                val radius = base * radiusRatio
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
            }
            // 几粒更深的颜料点，模拟水粉堆叠的颗粒
            repeat(7) { i ->
                val px = splitMix(seed xor 0x5bd1e995L, i) * size.width
                val py = splitMix(seed xor 0x1b873593L, i + 17) * size.height
                val r = base * (0.012f + splitMix(seed, i + 41) * 0.022f)
                val tone = when (i % 3) {
                    0 -> palette.primary
                    1 -> palette.secondary
                    else -> palette.accent
                }
                drawCircle(color = tone.copy(alpha = 0.16f), radius = r, center = Offset(px, py))
            }
        }
        if (showInitial) {
            Text(
                text = coverInitial(title),
                modifier = Modifier.align(Alignment.Center),
                style = TingkeType.Display.copy(
                    fontFamily = FontFamily.Serif,
                    fontSize = 34.sp
                ),
                color = palette.ink.copy(alpha = 0.50f)
            )
        }
    }
}

/** 取一个"能当封面色块"的字：跳过括号引号这类标点，优先第一个汉字 */
private fun coverInitial(title: String): String {
    val trimmed = title.trim()
    trimmed.firstOrNull { it in '\u4e00'..'\u9fff' }?.let { return it.toString() }
    trimmed.firstOrNull { !it.isWhitespace() && it !in "【】「」（）()[]<>《》\"'“”‘’·—…、，。：；！？" }
        ?.let { return it.toString() }
    return "·"
}

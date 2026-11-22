package com.tingke.demo.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tingke.demo.ui.theme.TingkeShapes
import com.tingke.demo.ui.theme.TingkeType
import com.tingke.demo.ui.theme.tingkePalette

/**
 * 来源标签（B站 / 网易云 / QQ音乐…）。
 * 从原来的 9sp 灰字升级成 12sp 的贴纸：有底色、有 1dp 描边、微旋转，
 * 在缩略图和远看时都能认出来源。
 */
@Composable
fun SourceBadge(
    text: String,
    modifier: Modifier = Modifier,
    tilt: Float = -1.2f
) {
    val palette = tingkePalette
    Box(
        modifier = modifier
            .graphicsLayer { rotationZ = tilt }
            .background(palette.primary.copy(alpha = 0.20f), TingkeShapes.Paper)
            .border(1.dp, palette.primary.copy(alpha = 0.55f), TingkeShapes.Paper)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = TingkeType.Label.copy(fontSize = 12.sp),
            color = palette.ink,
            maxLines = 1
        )
    }
}

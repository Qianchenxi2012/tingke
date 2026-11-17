package com.tingke.demo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tingke.demo.media.PlayerSnapshot
import com.tingke.demo.media.SourcePlatform

private fun sampleSnapshot(): PlayerSnapshot = PlayerSnapshot(
    packageName = "tv.danmaku.bili",
    platform = SourcePlatform.BILIBILI,
    title = "起风了（Cover 高橋優）",
    creator = "买辣椒也用券",
    album = null,
    durationMs = 325_000L,
    positionMs = 187_000L,
    isPlaying = true,
    isBuffering = false,
    trackIndex = 3,
    trackTotal = 12,
    cover = null,
    capturedAt = 0L
)

@Preview(name = "纯净卡 · 深色 320dp", widthDp = 320, showBackground = true)
@Composable
private fun PureCardDarkPreview() {
    Box(Modifier.background(Color(0xFF0B0B0D)).padding(16.dp)) {
        PureCard(snapshot = sampleSnapshot(), note = "这句副歌想哭", dark = true)
    }
}

@Preview(name = "纯净卡 · 浅色 320dp", widthDp = 320, showBackground = true)
@Composable
private fun PureCardLightPreview() {
    Box(Modifier.background(Color(0xFFF4F4F6)).padding(16.dp)) {
        PureCard(snapshot = sampleSnapshot(), note = "这句副歌想哭", dark = false)
    }
}

@Preview(name = "窄容器 280dp", widthDp = 280, showBackground = true)
@Composable
private fun PureCardCompactPreview() {
    Box(Modifier.background(Color(0xFF0B0B0D)).padding(12.dp)) {
        PureCard(
            snapshot = sampleSnapshot().copy(title = "【4K】这可能是今年最好听的现场"),
            note = "副歌一进来整个人麻了",
            dark = true
        )
    }
}

@Preview(name = "空状态", widthDp = 320, showBackground = true)
@Composable
private fun PureCardEmptyPreview() {
    Box(Modifier.background(Color(0xFF0B0B0D)).padding(16.dp)) {
        PureCard(snapshot = null, dark = true)
    }
}

@Preview(name = "无封面兜底", widthDp = 320, showBackground = true)
@Composable
private fun PureCardNoCoverPreview() {
    Box(Modifier.background(Color(0xFF0B0B0D)).padding(16.dp)) {
        PureCard(
            snapshot = sampleSnapshot().copy(cover = null, creator = null),
            dark = true
        )
    }
}

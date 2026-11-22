package com.tingke.demo.ui.card

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tingke.demo.media.TimeFmt
import com.tingke.demo.ui.component.SourceBadge
import com.tingke.demo.ui.deco.Tape
import com.tingke.demo.ui.deco.WobbleUnderline
import com.tingke.demo.ui.deco.seedOf
import com.tingke.demo.ui.deco.splitMix
import com.tingke.demo.ui.theme.PhotoShape
import com.tingke.demo.ui.theme.TingkeShapes
import com.tingke.demo.ui.theme.TingkeType
import com.tingke.demo.ui.theme.tingkePalette

/**
 * 拍立得卡片的数据视图。
 * 采集页与手账页共用一张卡，差别只在是否带实时进度、是否带编号。
 */
data class PolaroidModel(
    val title: String,
    val creator: String? = null,
    val platform: String? = null,
    val number: Int? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val live: Boolean = false,
    val cover: Bitmap? = null,
    val coverFile: String? = null,
    /** 空态卡不画封面的首字，避免一个巨大的孤立汉字 */
    val showInitial: Boolean = true,
    val seedKey: String = ""
)

/**
 * 真实拍立得几何：整卡 107×88，画面为正方形，下白边是上白边的 5.2 倍。
 * 所有尺寸按卡宽比例算，不写死 dp，换容器宽度不会变形。
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PolaroidCard(
    model: PolaroidModel,
    modifier: Modifier = Modifier,
    width: Dp? = null,
    tilt: Float = 0f,
    showTape: Boolean = true,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
) {
    val palette = tingkePalette
    val seed = seedOf(model.seedKey, model.title)

    BoxWithConstraints(modifier) {
        val cardWidth = width ?: maxWidth
        val side = cardWidth * 0.0511f
        val chin = cardWidth * 0.2670f
        val tapeWidth = cardWidth * (0.34f + splitMix(seed, 7) * 0.14f) // 34%–48%，不横贯整张卡

        Box(Modifier.width(cardWidth).graphicsLayer { rotationZ = tilt }) {

            // 垫在下面的一张纸：右下各错 4dp，露出实色暗边（不用第二个投影）
            Box(
                Modifier
                    .matchParentSize()
                    .offset(x = 4.dp, y = 4.dp)
                    .background(palette.sheetBack, TingkeShapes.Card)
            )

            Column(
                Modifier
                    .fillMaxWidth()
                    .shadow(2.dp, TingkeShapes.Card, clip = false)
                    .background(palette.sheet, TingkeShapes.Card)
                    .border(0.5.dp, palette.edge, TingkeShapes.Card)
                    .then(
                        if (onClick != null || onLongClick != null) {
                            Modifier.combinedClickable(
                                onClick = { onClick?.invoke() },
                                onLongClick = onLongClick
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
                Spacer(Modifier.height(side))

                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = side)
                        .aspectRatio(1f)
                        .clip(PhotoShape)
                ) {
                    CoverImage(
                        bitmap = model.cover,
                        file = model.coverFile,
                        title = model.title,
                        seed = seed,
                        showInitial = model.showInitial,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = chin)
                        .padding(start = side, end = side, top = 10.dp, bottom = 10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!model.platform.isNullOrBlank()) {
                            SourceBadge(text = model.platform)
                        } else {
                            Text(
                                text = "来源未知",
                                style = TingkeType.Label.copy(fontSize = 11.sp),
                                color = palette.inkFaint
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        if (model.number != null) {
                            Text(
                                text = "No." + model.number.toString().padStart(2, '0'),
                                style = TingkeType.Meta.copy(fontSize = 9.sp),
                                color = palette.inkFaint
                            )
                        }
                    }

                    Spacer(Modifier.height(7.dp))

                    Text(
                        text = model.title,
                        // 歌名是用户内容，字符不可枚举，统一走系统宋体，
                        // 避免"部分字是楷体、部分字回退成宋体"的混排
                        style = TingkeType.Title.copy(
                            fontFamily = FontFamily.Serif,
                            fontSize = 15.sp,
                            lineHeight = 21.sp
                        ),
                        color = palette.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(4.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = model.creator?.takeIf { it.isNotBlank() } ?: "未知歌手 / UP主",
                            style = TingkeType.Body.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
                            color = if (model.creator.isNullOrBlank()) palette.inkFaint else palette.inkSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (model.durationMs > 0L) {
                            Text(
                                text = "${TimeFmt.clock(model.positionMs)} / ${TimeFmt.clock(model.durationMs)}",
                                style = TingkeType.Meta.copy(fontSize = 9.sp),
                                color = palette.inkFaint
                            )
                        }
                    }

                    if (model.live) {
                        Spacer(Modifier.height(8.dp))
                        LiveRuler(positionMs = model.positionMs, durationMs = model.durationMs)
                    }
                }
            }

            if (showTape) {
                Tape(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = side * 0.9f, y = (-11).dp),
                    width = tapeWidth,
                    height = 16.dp,
                    color = palette.tapes[(seed.ushr(8).toInt() and 0x7fffffff) % 2],
                    label = null, // 平台名已由 chin 里的 SourceBadge 承担，胶带不再重复
                    labelColor = palette.ink,
                    tornOnRight = splitMix(seed, 3) > 0.5f
                )
            }
        }
    }
}

/** 手绘感进度线：细线 + 已播段 + 末端墨点。 */
@Composable
private fun LiveRuler(positionMs: Long, durationMs: Long) {
    val palette = tingkePalette
    val fraction = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else 0f

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(6.dp)
    ) {
        val y = size.height / 2f
        drawLine(
            color = palette.rule,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = 1f
        )
        if (fraction > 0.001f) {
            val end = size.width * fraction
            drawLine(palette.ink.copy(alpha = 0.7f), Offset(0f, y), Offset(end, y), 1.8f)
            drawCircle(palette.ink.copy(alpha = 0.8f), radius = 2.2.dp.toPx(), center = Offset(end, y))
        }
    }
}

/**
 * 感受纸条：从拍立得下沿溢出来的一小条纸，像随手撕下贴上去的。
 * 单独成件（而不是塞进 chin），这样拍立得的几何比例不被文字撑坏。
 */
@Composable
fun NoteStrip(
    note: String,
    modifier: Modifier = Modifier,
    tilt: Float = 0f,
    seedKey: String = ""
) {
    if (note.isBlank()) return
    val palette = tingkePalette
    val seed = seedOf(seedKey, note)

    Box(
        modifier
            .graphicsLayer { rotationZ = tilt }
            .shadow(1.5.dp, TingkeShapes.Paper, clip = false)
            .background(palette.sheet, TingkeShapes.Paper)
            .border(0.5.dp, palette.edge, TingkeShapes.Paper)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        // 贴住它的那一小条胶带，和卡片上的胶带同一套色
        Box(
            Modifier
                .align(Alignment.TopStart)
                .offset(x = 4.dp, y = (-6).dp)
                .width(30.dp)
                .height(9.dp)
                .graphicsLayer { rotationZ = -7f }
                .background(palette.tapes[1].copy(alpha = 0.78f), TingkeShapes.Paper)
        )
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .width(2.dp)
                .height(16.dp)
                .background(palette.accent.copy(alpha = 0.6f), TingkeShapes.Paper)
        )
        Text(
            text = note,
            modifier = Modifier.padding(start = 10.dp),
            style = TingkeType.Sub.copy(
                fontFamily = FontFamily.Serif,
                fontSize = 15.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.Normal
            ),
            color = palette.ink,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        WobbleUnderline(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp)
                .fillMaxWidth(0.62f)
                .height(3.dp),
            color = palette.accent.copy(alpha = 0.35f),
            seed = seed
        )
    }
}

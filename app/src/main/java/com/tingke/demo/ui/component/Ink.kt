package com.tingke.demo.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tingke.demo.ui.deco.WobbleUnderline
import com.tingke.demo.ui.theme.TingkeShapes
import com.tingke.demo.ui.theme.TingkeType
import com.tingke.demo.ui.theme.tingkePalette

/**
 * 自绘控件集。
 * 不用 Material3 的 Button/TextField —— 它们的默认 pill 形状与涟漪会把整个页面拉回"AI 默认感"。
 */

private fun Modifier.quietClick(enabled: Boolean, onClick: () -> Unit): Modifier =
    this.clickable(
        enabled = enabled,
        interactionSource = MutableInteractionSource(),
        indication = null,
        onClick = onClick
    )

@Composable
fun InkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = true
) {
    val palette = tingkePalette
    val bg = when {
        !enabled -> palette.sheetBack
        filled -> palette.primary
        else -> palette.sheet
    }
    val fg = when {
        !enabled -> palette.inkFaint
        filled -> palette.onPrimary
        else -> palette.ink
    }

    Box(
        modifier = modifier
            .background(bg, TingkeShapes.Button)
            .border(0.5.dp, if (filled && enabled) palette.primary else palette.edge, TingkeShapes.Button)
            .quietClick(enabled, onClick)
            .defaultMinSize(minHeight = 38.dp)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = TingkeType.Body.copy(fontSize = 13.sp, letterSpacing = 0.8.sp),
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
fun InkChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = tingkePalette
    Box(
        modifier = modifier
            .background(if (selected) palette.primary.copy(alpha = 0.28f) else palette.sheet, TingkeShapes.Button)
            .border(0.5.dp, if (selected) palette.primary else palette.edge, TingkeShapes.Button)
            .quietClick(true, onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = TingkeType.Body.copy(fontSize = 11.sp),
            color = if (selected) palette.ink else palette.inkSoft,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun InkTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val palette = tingkePalette
    Text(
        text = text,
        modifier = modifier
            .quietClick(enabled, onClick)
            .padding(vertical = 6.dp),
        style = TingkeType.Body.copy(fontSize = 12.sp),
        color = if (enabled) palette.inkSoft else palette.inkFaint,
        maxLines = 1
    )
}

/** 写在横线上的输入框：只有一条手抖下划线，没有圆角描边框。 */
@Composable
fun RuleField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    maxLines: Int = 3,
    seed: Long = 0L
) {
    val palette = tingkePalette
    val textStyle: TextStyle = TingkeType.Sub.copy(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        color = if (enabled) palette.ink else palette.inkFaint
    )

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        textStyle = textStyle,
        cursorBrush = SolidColor(palette.ink),
        maxLines = maxLines,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        decorationBox = { inner ->
            Column {
                Box(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = textStyle.copy(fontSize = 14.sp),
                            color = palette.inkFaint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    inner()
                }
                Spacer(Modifier.height(6.dp))
                WobbleUnderline(
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = palette.rule,
                    seed = seed
                )
            }
        }
    )
}

/** 标题旁的一条细线，替代 M3 的 Divider（后者颜色与纸色不搭）。 */
@Composable
fun RuleDivider(modifier: Modifier = Modifier) {
    val palette = tingkePalette
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(0.5.dp).background(palette.rule))
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    val palette = tingkePalette
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(14.dp).height(1.dp).background(palette.rule))
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = TingkeType.Body.copy(fontSize = 11.sp, letterSpacing = 1.sp),
            color = palette.inkFaint,
            maxLines = 1
        )
    }
}

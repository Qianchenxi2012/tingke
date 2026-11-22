package com.tingke.demo.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.tingke.demo.ui.component.InkButton
import com.tingke.demo.ui.component.RuleField
import com.tingke.demo.ui.theme.TingkeShapes
import com.tingke.demo.ui.theme.TingkeType
import com.tingke.demo.ui.theme.tingkePalette
import java.io.File

/** 把一张卡导出成 PNG，走系统分享面板。不涉及任何截屏权限。 */
fun shareCardImage(context: Context, bitmap: Bitmap, titleHint: String) {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val safe = titleHint.take(16).replace(Regex("[\\\\/:*?\"<>|\\s]"), "_").ifBlank { "tingke" }
    val file = File(dir, "$safe-${System.currentTimeMillis()}.png")
    runCatching {
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }.onFailure { return }

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, "分享这一页").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(chooser) }
}

/** 长按一张卡后弹出的纸面操作单。 */
@Composable
fun CaptureActionSheet(
    title: String,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = tingkePalette
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 300.dp)
                .background(palette.sheet, TingkeShapes.Card)
                .padding(18.dp)
        ) {
            Text(
                text = title,
                style = TingkeType.Title.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Serif),
                color = palette.ink,
                maxLines = 2
            )
            Spacer(Modifier.height(14.dp))

            ActionRow("改一改", palette.ink, onEdit)
            ActionRow("导出成图片", palette.ink, onShare)
            ActionRow("删掉这条", palette.seal, onDelete)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "算了",
                modifier = Modifier.clickable(onClick = onDismiss).padding(vertical = 8.dp),
                style = TingkeType.Body.copy(fontSize = 12.sp),
                color = palette.inkFaint
            )
        }
    }
}

@Composable
private fun ActionRow(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    val palette = tingkePalette
    Box(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp)
    ) {
        Row {
            Text(text, style = TingkeType.Label.copy(fontSize = 13.sp), color = color)
            Spacer(Modifier.weight(1f))
            Text("›", style = TingkeType.Body, color = palette.inkFaint)
        }
    }
}

/** 编辑单条：只改歌名与感受。 */
@Composable
fun CaptureEditDialog(
    initialTitle: String,
    initialNote: String,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = tingkePalette
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var note by remember(initialNote) { mutableStateOf(initialNote) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .widthIn(max = 340.dp)
                .background(palette.sheet, TingkeShapes.Card)
                .padding(18.dp)
        ) {
            Text("改一改", style = TingkeType.Sub, color = palette.ink)
            Spacer(Modifier.height(12.dp))
            Text("歌名", style = TingkeType.Label.copy(fontSize = 11.sp), color = palette.inkFaint)
            RuleField(
                value = title,
                onValueChange = { title = it },
                placeholder = "歌名 / 视频标题",
                maxLines = 2,
                seed = 21L
            )
            Spacer(Modifier.height(12.dp))
            Text("感受", style = TingkeType.Label.copy(fontSize = 11.sp), color = palette.inkFaint)
            RuleField(
                value = note,
                onValueChange = { note = it.take(60) },
                placeholder = "当时想到的几个字",
                maxLines = 3,
                seed = 22L
            )
            Spacer(Modifier.height(16.dp))
            Row {
                InkButton(text = "算了", onClick = onDismiss, filled = false)
                Spacer(Modifier.weight(1f))
                InkButton(text = "存下", onClick = { onSave(title, note) })
            }
        }
    }
}

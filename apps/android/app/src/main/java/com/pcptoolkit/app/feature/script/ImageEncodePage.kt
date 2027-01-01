/**
 * PCP ToolKit
 * Copyright (C) 2026 VacancyoTP
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without
 * even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along with this program. If
 * not, see <https://www.gnu.org/licenses/>.
 *
 * @file ImageEncodePage.kt
 * @brief 图像编码界面。
 *
 * 该代码文件实现单张图片的模板文本生成：导入图像、显示预览、输出只读文本以及复制和清空。
 */
package com.pcptoolkit.app.feature.script

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.pcptoolkit.app.t
import com.pcptoolkit.app.ui.PcpCopyIcon
import com.pcptoolkit.app.ui.PcpColors
import com.pcptoolkit.app.ui.PcpCrossIcon
import com.pcptoolkit.app.ui.PcpTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val ACCENT_COLOR = PcpColors.CORE_1

/** 图像块的固定高度，空状态与预览状态共用，图片在内部等比缩放。 */
private val FRAME_HEIGHT = 268.dp

/** 输出文本块的高度。 */
private val RESULT_HEIGHT = 148.dp

/** 与原生校验一致的编码像素上限。 */
private const val MAX_ENCODE_PIXELS = 16_777_216L
private const val MAX_ENCODE_DIMENSION = 8192

/**
 * @brief 显示图像编码页面。
 */
@Composable
internal fun ImageEncodePage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var chooserOpen by remember { mutableStateOf(false) }
    var referenceHeightInput by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var messageIsError by remember { mutableStateOf(false) }

    fun encode(target: Bitmap, color: Boolean) {
        if (busy) return
        busy = true
        message = ""
        messageIsError = false
        val manualHeight = referenceHeightInput.trim().toIntOrNull()?.takeIf { it > 0 }
        val reference = referenceHeight(manualHeight)
        scope.launch {
            try {
                val info = withContext(Dispatchers.Default) {
                    val width = target.width
                    val height = target.height
                    if (width <= 0 || height <= 0 ||
                        width > MAX_ENCODE_DIMENSION || height > MAX_ENCODE_DIMENSION
                    ) {
                        throw IllegalArgumentException("image size out of range")
                    }
                    val count = width.toLong() * height.toLong()
                    if (count <= 0L || count > MAX_ENCODE_PIXELS || count > Int.MAX_VALUE) {
                        throw IllegalArgumentException("image pixel count out of range")
                    }
                    val pixels = IntArray(count.toInt())
                    target.getPixels(pixels, 0, width, 0, 0, width, height)
                    ScriptVision.encodeTemplateInfo(pixels, width, height, color, reference)
                }
                if (info == null || info.size < 4 || info[0].isEmpty()) {
                    text = ""
                    messageIsError = true
                    message = t("encode.encode_failed")
                } else {
                    text = info[0]
                    val achieved = info[2] == "1"
                    val scoreText = info[1]
                    messageIsError = !achieved
                    message = if (achieved) {
                        t("encode.quality_ok", scoreText)
                    } else {
                        t("encode.quality_warning", scoreText)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                text = ""
                messageIsError = true
                message = t("encode.encode_failed") + ": " +
                    (error.message ?: error.javaClass.simpleName)
            } finally {
                busy = false
            }
        }
    }

    fun accept(uri: Uri) {
        if (busy) return
        busy = true
        message = ""
        messageIsError = false
        scope.launch {
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri).use { stream ->
                        stream?.let { BitmapFactory.decodeStream(it) }
                    }
                }
                if (bitmap == null) {
                    messageIsError = true
                    message = t("encode.import_failed")
                    return@launch
                }
                val count = bitmap.width.toLong() * bitmap.height.toLong()
                if (bitmap.width <= 0 || bitmap.height <= 0 ||
                    bitmap.width > MAX_ENCODE_DIMENSION || bitmap.height > MAX_ENCODE_DIMENSION ||
                    count <= 0L || count > MAX_ENCODE_PIXELS
                ) {
                    bitmap.recycle()
                    messageIsError = true
                    message = t("encode.import_failed")
                    return@launch
                }
                image = bitmap
                text = ""
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                messageIsError = true
                message = t("encode.import_failed") + ": " +
                    (error.message ?: error.javaClass.simpleName)
            } finally {
                busy = false
            }
        }
    }

    val pickFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(::accept) }
    val pickGallery = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(::accept) }

    Column(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        val current = image
        if (current == null) {
            ImportBlock(enabled = !busy, onClick = { chooserOpen = true })
        } else {
            PreviewBlock(
                bitmap = current,
                enabled = !busy,
                onClear = {
                    image = null
                    text = ""
                    message = ""
                }
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = t("encode.reference_height_label"),
                style = MaterialTheme.typography.bodyMedium
            )
            PcpTextField(
                value = referenceHeightInput,
                onValueChange = { value ->
                    referenceHeightInput = value.filter { it.isDigit() }.take(6)
                },
                modifier = Modifier.fillMaxWidth(),
                hint = t("encode.reference_height_hint"),
                enabled = !busy
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EncodeButton(
                label = t("encode.start_gray"),
                busy = busy,
                enabled = image != null && !busy,
                onClick = { image?.let { encode(it, false) } },
                modifier = Modifier.weight(1f)
            )
            EncodeButton(
                label = t("encode.start_color"),
                busy = busy,
                enabled = image != null && !busy,
                onClick = { image?.let { encode(it, true) } },
                modifier = Modifier.weight(1f)
            )
        }

        if (message.isNotEmpty()) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = if (messageIsError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
        }

        ResultBlock(
            text = text,
            onCopy = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                    as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText(t("encode.copy"), text))
            },
            onClear = { text = "" }
        )

        Spacer(Modifier.height(10.dp))
    }

    if (chooserOpen) {
        Dialog(onDismissRequest = { chooserOpen = false }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                shape = RoundedCornerShape(22.dp),
                color = PcpColors.PRIMARY_1,
                tonalElevation = 0.dp
            ) {
                Column {
                    Text(
                        text = t("encode.add_image"),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    HorizontalDivider()
                    TextButton(
                        onClick = {
                            chooserOpen = false
                            pickFile.launch(arrayOf("image/*"))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(0.dp)
                    ) {
                        Text(t("encode.from_files"))
                    }
                    TextButton(
                        onClick = {
                            chooserOpen = false
                            pickGallery.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(0.dp)
                    ) {
                        Text(t("encode.from_gallery"))
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { chooserOpen = false }) {
                            Text(t("common.cancel"), color = ACCENT_COLOR)
                        }
                    }
                }
            }
        }
    }
}

/**
 * @brief 显示编码按钮，忙碌时换成转圈。
 * @param label 按钮文本。
 * @param busy 是否正在编码。
 * @param enabled 是否可点。
 * @param onClick 点击回调。
 * @param modifier 布局修饰符。
 */
@Composable
private fun EncodeButton(
    label: String,
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(54.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = MaterialTheme.colorScheme.onPrimary
            )
        } else {
            Text(
                text = label,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/**
 * @brief 显示未导入图像时的占位块。
 * @param enabled 按钮是否可点。
 * @param onClick 添加图像回调。
 */
@Composable
private fun ImportBlock(enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .height(FRAME_HEIGHT)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clip(shape)
            .padding(horizontal = 18.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(ACCENT_COLOR.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Text(text = "+", color = ACCENT_COLOR, fontSize = 25.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = t("encode.import_image"),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold
        )
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.padding(top = 14.dp),
            shape = RoundedCornerShape(13.dp)
        ) {
            Text(t("encode.add_image"))
        }
    }
}

/**
 * @brief 显示固定尺寸的预览块和底部清空按钮。
 * @param bitmap 预览图。
 * @param enabled 清空按钮是否可点。
 * @param onClear 清空回调。
 */
@Composable
private fun PreviewBlock(bitmap: Bitmap, enabled: Boolean, onClear: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(FRAME_HEIGHT),
        color = MaterialTheme.colorScheme.surface,
        shape = shape,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onClear,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(t("encode.clear"))
            }
        }
    }
}

/**
 * @brief 显示只读的输出文本框与右侧的复制、清空按钮。
 * @param text 输出文本。
 * @param onCopy 复制回调。
 * @param onClear 清空回调。
 */
@Composable
private fun ResultBlock(text: String, onCopy: () -> Unit, onClear: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            Modifier
                .weight(1f)
                .height(RESULT_HEIGHT)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline,
                    RoundedCornerShape(14.dp)
                )
                .clip(RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = text,
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            IconButton(
                onClick = onCopy,
                enabled = text.isNotEmpty(),
                modifier = Modifier.semantics {
                    contentDescription = t("encode.copy")
                }
            ) {
                PcpCopyIcon(
                    color = if (text.isEmpty()) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }
            IconButton(
                onClick = onClear,
                enabled = text.isNotEmpty(),
                modifier = Modifier.semantics {
                    contentDescription = t("encode.clear")
                }
            ) {
                PcpCrossIcon(
                    color = if (text.isEmpty()) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }
    }
}

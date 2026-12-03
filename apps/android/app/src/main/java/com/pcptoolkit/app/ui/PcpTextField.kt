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
 * @file PcpTextField.kt
 * @brief 输入框。
 *
 * 用原生 EditText 承载输入：单行横向滚动、拖光标到边缘时自动跟随、选择手柄、输入法联动都由
 * 系统负责，Compose 只负责画外壳，所以外观仍与其他界面一致。
 */
package com.pcptoolkit.app.ui

import android.content.Context
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * @brief 显示输入框。
 * @param value 当前文本。
 * @param onValueChange 文本变化回调。
 * @param modifier 布局修饰符。
 * @param hint 空文本时显示的提示。
 * @param singleLine 是否单行。
 * @param enabled 是否可用。
 * @param underline 是否只画一条下划线（否则画圆角矩形描边）。
 * @param autoFocus 是否在出现时自动获取焦点。
 * @param readOnly 是否只读（不弹输入法、不显示光标）。
 * @param height 描边样式的高度。
 * @param textStyle 文本样式。
 */
@Composable
fun PcpTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    underline: Boolean = false,
    autoFocus: Boolean = false,
    readOnly: Boolean = false,
    height: Dp = 56.dp,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val hintColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val cursorColor = MaterialTheme.colorScheme.primary.toArgb()
    val textSizeSp = textStyle.fontSize.value
    val horizontalPadding = with(density) { 16.dp.roundToPx() }
    val changed = rememberUpdatedState(onValueChange)
    var focused by remember { mutableStateOf(false) }

    // 所有外观属性都在创建时设好，避免首帧用默认值排版造成光标错位。
    val editText = remember(underline, hint, singleLine, textColor, hintColor, cursorColor, textSizeSp) {
        EditText(context).apply {
            setSingleLine(singleLine)
            maxLines = if (singleLine) 1 else Int.MAX_VALUE
            setHorizontallyScrolling(singleLine)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            background = null
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = false
            setTextColor(textColor)
            this.hint = hint
            setHintTextColor(hintColor)
            textSize = textSizeSp
            val padding = if (underline) 0 else horizontalPadding
            setPadding(padding, 0, padding, 0)
            runCatching { textCursorDrawable?.setTint(cursorColor) }
        }
    }

    LaunchedEffect(editText, enabled, readOnly) {
        editText.isEnabled = enabled
        editText.showSoftInputOnFocus = !readOnly
        editText.isCursorVisible = !readOnly
    }

    // 用 SideEffect 同步外部文本：每帧只做一次字符串比较，不额外起协程。
    SideEffect {
        if (editText.text.toString() != value) {
            editText.setText(value)
            editText.setSelection(editText.text.length)
        }
    }

    LaunchedEffect(editText, autoFocus) {
        if (!autoFocus || readOnly) return@LaunchedEffect
        editText.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(editText, InputMethodManager.SHOW_IMPLICIT)
    }

    DisposableEffect(editText) {
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(editable: Editable?) {
                val text = editable?.toString().orEmpty()
                // 输入溢出时把光标滚进可视区，交给原生的 bringPointIntoView。
                runCatching { editText.bringPointIntoView(editText.selectionEnd) }
                changed.value.invoke(text)
            }
        }
        editText.addTextChangedListener(watcher)
        editText.setOnFocusChangeListener { _, hasFocus -> focused = hasFocus }
        onDispose {
            editText.removeTextChangedListener(watcher)
            editText.setOnFocusChangeListener(null)
        }
    }

    if (!underline) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline,
                    RoundedCornerShape(14.dp)
                )
                .clip(RoundedCornerShape(14.dp))
        ) {
            FieldView(editText, Modifier.fillMaxWidth().height(height))
        }

    } else {
        Column(modifier.fillMaxWidth()) {
            FieldView(editText, Modifier.fillMaxWidth().height(28.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (focused) 2.dp else 1.dp)
                    .background(
                        if (focused) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
                    )
            )
        }
    }
}

/**
 * @brief 把原生输入控件放进 Compose 布局。
 * @param editText 输入控件。
 * @param modifier 布局修饰符。
 */
@Composable
private fun FieldView(editText: EditText, modifier: Modifier) {
    AndroidView(
        factory = { editText },
        modifier = modifier
    )
}

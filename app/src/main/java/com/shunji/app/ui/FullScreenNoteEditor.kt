package com.shunji.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.shunji.app.R
import kotlinx.coroutines.delay

/** 长文本输入页：与速记页共享同一份文本状态，关闭后仍会回到草稿流程。 */
@Composable
fun FullScreenNoteEditor(
    text: String,
    category: String?,
    onTextChange: (String) -> Unit,
    onClose: () -> Unit,
    onSave: () -> Unit,
) {
    val palette = LocalShunji.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val latestText by rememberUpdatedState(text)

    LaunchedEffect(Unit) {
        delay(180)
        runCatching { focusRequester.requestFocus() }
        keyboard?.show()
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.paper)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(start = 6.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopIconButton(R.drawable.ic_back, "返回速记", onClose)
                Spacer(Modifier.width(8.dp))
                Text(
                    "全屏输入",
                    color = palette.ink,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                )
                if (category != null) {
                    Spacer(Modifier.width(8.dp))
                    CategoryChip(category = category, small = true)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "${latestText.length} 字",
                    color = palette.inkSoft,
                    fontSize = 12.5.sp,
                )
                Spacer(Modifier.width(6.dp))
                TextButton(onClick = onSave) {
                    Text("记下", color = palette.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
                shape = RoundedCornerShape(26.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.line.copy(alpha = 0.68f)),
                shadowElevation = 2.dp,
            ) {
                BasicTextField(
                    value = text,
                    onValueChange = onTextChange,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 22.dp, vertical = 20.dp)
                        .focusRequester(focusRequester),
                    textStyle = TextStyle(
                        color = palette.ink,
                        fontFamily = WenKaiFontFamily,
                        fontSize = 20.sp,
                        lineHeight = 34.sp,
                    ),
                    cursorBrush = SolidColor(palette.accent),
                    maxLines = Int.MAX_VALUE,
                    decorationBox = { inner ->
                        Box {
                            if (text.isEmpty()) {
                                Text(
                                    "想到什么，先写下来…",
                                    color = palette.inkSoft.copy(alpha = 0.65f),
                                    fontFamily = WenKaiFontFamily,
                                    fontSize = 20.sp,
                                )
                            }
                            inner()
                        }
                    },
                )
            }
        }
    }
}

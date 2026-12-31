package com.shunji.app.ui

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.shunji.app.noteStore
import com.shunji.app.service.FloatingService

class OverlayNoteActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        setContent {
            val store = noteStore
            val settings by store.prefs.state.collectAsState()
            ShunjiTheme(settings.theme, settings.fontScale) {
                ShunjiSystemBars(dark = true)
                val palette = LocalShunji.current
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    ComposeColor(0x66241B16),
                                    ComposeColor(0xB3241B16),
                                    ComposeColor(0xD9241B16),
                                )
                            )
                        ),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxHeight(0.965f)
                            .fillMaxWidth()
                            .widthIn(max = 620.dp)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
                        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
                        color = palette.paper,
                        border = BorderStroke(1.dp, palette.surface.copy(alpha = 0.52f)),
                        shadowElevation = 26.dp,
                    ) {
                        androidx.compose.foundation.layout.Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp, bottom = 2.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .widthIn(min = 42.dp)
                                        .background(
                                            palette.inkSoft.copy(alpha = 0.28f),
                                            RoundedCornerShape(50),
                                        )
                                        .padding(top = 2.dp, bottom = 2.dp),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                            ) {
                                NoteApp(
                                    store = store,
                                    overlay = true,
                                    share = null,
                                    onShareConsumed = {},
                                    onClose = { finish() },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        FloatingService.onPageVisible(true)
    }

    override fun onStop() {
        super.onStop()
        FloatingService.onPageVisible(false)
    }

    override fun onDestroy() {
        FloatingService.onPageVisible(false)
        super.onDestroy()
    }
}

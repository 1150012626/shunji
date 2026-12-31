package com.shunji.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.shunji.app.data.NoteRepository
import com.shunji.app.ui.HomeScreen
import com.shunji.app.ui.SettingsScreen
import com.shunji.app.ui.theme.ShunjiTheme
import com.shunji.app.util.AppPrefs
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val pendingSharedText = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        captureShareIntent(intent)

        setContent {
            val prefs = remember { getSharedPreferences(AppPrefs.NAME, MODE_PRIVATE) }
            var themeMode by remember {
                mutableStateOf(prefs.getString(AppPrefs.KEY_THEME_MODE, AppPrefs.THEME_SYSTEM) ?: AppPrefs.THEME_SYSTEM)
            }
            val darkTheme = AppPrefs.isDark(applicationContext, themeMode)
            val sharedText by pendingSharedText.collectAsState()
            val view = LocalView.current
            SideEffect {
                val window = (view.context as? Activity)?.window ?: return@SideEffect
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }

            ShunjiTheme(darkTheme = darkTheme) {
                val repository = remember { NoteRepository.get(applicationContext) }
                var showSettings by rememberSaveable { mutableStateOf(false) }

                BackHandler(enabled = showSettings) { showSettings = false }

                if (showSettings) {
                    SettingsScreen(
                        repository = repository,
                        themeMode = themeMode,
                        onThemeModeChange = { mode ->
                            themeMode = mode
                            prefs.edit().putString(AppPrefs.KEY_THEME_MODE, mode).apply()
                        },
                        onBack = { showSettings = false }
                    )
                } else {
                    HomeScreen(
                        repository = repository,
                        sharedText = sharedText,
                        onSharedTextConsumed = { pendingSharedText.value = null },
                        onOpenSettings = { showSettings = true }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureShareIntent(intent)
    }

    private fun captureShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        if (intent.type?.startsWith("text/") != true) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        if (!text.isNullOrBlank()) pendingSharedText.value = text
    }
}

package com.shunji.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.shunji.app.noteStore
import com.shunji.app.service.FloatingService
import kotlinx.coroutines.flow.MutableStateFlow

data class SharePayload(
    val text: String,
    val imageUris: List<Uri>,
    val source: String?,
    val token: Long,
)

class MainActivity : ComponentActivity() {

    private val shareEvents = MutableStateFlow<SharePayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (savedInstanceState == null) handleShareIntent(intent)

        setContent {
            val store = noteStore
            val settings by store.prefs.state.collectAsState()
            ShunjiTheme(settings.theme, settings.fontScale) {
                ShunjiSystemBars(LocalShunji.current.dark)
                val context = LocalContext.current
                var onboarded by rememberSaveable { mutableStateOf(store.prefs.current.onboarded) }
                val share by shareEvents.collectAsState()
                val notificationLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { }

                if (!onboarded && share == null) {
                    OnboardingScreen(
                        onFinish = {
                            store.prefs.setOnboarded(true)
                            onboarded = true
                            FloatingService.sync(context)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.POST_NOTIFICATIONS
                                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onOpenOverlaySettings = { FloatingService.openOverlaySettings(context) },
                    )
                } else {
                    NoteApp(
                        store = store,
                        overlay = false,
                        share = share,
                        onShareConsumed = { shareEvents.value = null },
                        onClose = { finish() },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        FloatingService.setAppVisible(true)
    }

    override fun onResume() {
        super.onResume()
        noteStore.refresh()
        FloatingService.sync(this)
    }

    override fun onStop() {
        super.onStop()
        FloatingService.setAppVisible(false)
    }

    override fun onDestroy() {
        FloatingService.setAppVisible(false)
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        intent ?: return
        val text = when (intent.action) {
            Intent.ACTION_SEND -> intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
            Intent.ACTION_PROCESS_TEXT ->
                intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
            else -> ""
        }
        if (text.isBlank() && intent.action != Intent.ACTION_SEND &&
            intent.action != Intent.ACTION_SEND_MULTIPLE
        ) return

        val images = ArrayList<Uri>()
        @Suppress("DEPRECATION")
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (uri != null) images.add(uri)
            }

            Intent.ACTION_SEND_MULTIPLE -> {
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let { images.addAll(it) }
            }
        }
        if (images.isEmpty()) {
            val clip = intent.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i).uri?.let { images.add(it) }
                }
            }
        }
        if (text.isBlank() && images.isEmpty()) return

        val source = resolveSource(intent)
        shareEvents.value = SharePayload(
            text = text,
            imageUris = images,
            source = source,
            token = System.nanoTime(),
        )
    }

    private fun resolveSource(intent: Intent): String {
        val raw = try {
            referrer?.host
        } catch (t: Throwable) {
            null
        } ?: intent.getStringExtra(Intent.EXTRA_REFERRER_NAME)
        val pkg = raw
            ?.substringAfter("android-app://", raw)
            ?.substringAfter("package:", raw)
            ?.substringBefore("/")
            ?.takeIf { it.isNotBlank() }
        if (pkg.isNullOrBlank()) {
            return if (intent.action == Intent.ACTION_PROCESS_TEXT) "系统选词" else "分享"
        }
        return try {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (t: Throwable) {
            "分享"
        }
    }
}

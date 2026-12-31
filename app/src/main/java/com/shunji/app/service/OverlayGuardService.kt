package com.shunji.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.shunji.app.R
import com.shunji.app.data.Prefs

/**
 * 可选的“掉线自动恢复”守护。
 *
 * 部分 vivo / OriginOS 系统会直接把
 * Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES 里的瞬记条目删除，导致无障碍
 * 开关在系统设置里自己弹回关闭、过一会儿又被系统重新绑定。单靠
 * AccessibilityService 自己无法恢复，因为这个回调发生时服务已经被系统解绑。
 *
 * 只有三个条件同时满足时本服务才会运行：
 *  1. 应用内“常驻悬浮球”已开启；
 *  2. 用户在设置中明确开启“掉线自动恢复”；
 *  3. 用户通过 ADB / Shizuku 授予了 WRITE_SECURE_SETTINGS（普通安装不会获得）。
 *
 * 服务使用与 FloatingService 相同的不可见前台通道保活，只监听并补回瞬记自己的
 * 无障碍条目，不修改其它应用的条目。关闭应用内“掉线自动恢复”或悬浮球后，
 * 守护会立即停止，不会与用户主动停用无障碍相抗衡。
 */
class OverlayGuardService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: Prefs
    private var observer: ContentObserver? = null
    private var stopping = false

    private val reconcileRunnable = Runnable { reconcile() }

    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            reconcile()
            if (!stopping) handler.postDelayed(this, HEARTBEAT_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        ensureNotificationChannel()
        promoteToForeground()

        val uri = Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        val callback = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, changedUri: Uri?) {
                // 系统有时会连续写几次，去掉抖动；500ms 内只检查一次。
                handler.removeCallbacks(reconcileRunnable)
                handler.postDelayed(reconcileRunnable, THROTTLE_MS)
            }
        }
        observer = callback
        try {
            contentResolver.registerContentObserver(uri, false, callback)
        } catch (e: Throwable) {
            Log.w(TAG, "无法监听无障碍设置变化，将仅依赖周期检查", e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!canGuard()) {
            stopSelfSafely()
            return START_NOT_STICKY
        }
        // 系统以 START_STICKY 重启服务时也需要重新声明前台资格。
        promoteToForeground()
        reconcile()
        handler.removeCallbacks(heartbeatRunnable)
        handler.postDelayed(heartbeatRunnable, HEARTBEAT_MS)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopping = true
        handler.removeCallbacksAndMessages(null)
        observer?.let {
            try {
                contentResolver.unregisterContentObserver(it)
            } catch (_: Throwable) {
            }
        }
        observer = null
        if (::prefs.isInitialized) prefs.close()
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }

    private fun canGuard(): Boolean {
        val settings = prefs.current
        return settings.ballEnabled && settings.guardEnabled && canWriteSecureSettings(this)
    }

    private fun reconcile() {
        if (stopping) return
        if (!canGuard()) {
            stopSelfSafely()
            return
        }
        val expected = ComponentName(this, FloatingService::class.java)
        val raw = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        val present = raw.split(':').any { entry ->
            entry.isNotBlank() && ComponentName.unflattenFromString(entry.trim()) == expected
        }
        if (present) return

        // 只追加瞬记自己的 ComponentName，保留系统及其它无障碍服务。
        val flattened = expected.flattenToString()
        val updated = if (raw.isBlank()) flattened else raw.trimEnd(':') + ":" + flattened
        try {
            val wrote = Settings.Secure.putString(
                contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                updated
            )
            if (wrote) {
                Settings.Secure.putInt(
                    contentResolver,
                    Settings.Secure.ACCESSIBILITY_ENABLED,
                    1
                )
                Log.i(TAG, "检测到无障碍开关被系统清空，已补回瞬记条目")
            } else {
                Log.w(TAG, "补回无障碍开关失败：系统拒绝写入")
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "补回无障碍开关失败：缺少 WRITE_SECURE_SETTINGS 授权", e)
            stopSelfSafely()
        } catch (e: Throwable) {
            Log.w(TAG, "补回无障碍开关失败", e)
        }
    }

    private fun stopSelfSafely() {
        if (stopping) return
        stopping = true
        handler.removeCallbacksAndMessages(null)
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                FOREGROUND_CHANNEL_ID,
                "悬浮窗后台守护",
                NotificationManager.IMPORTANCE_NONE
            ).apply {
                description = "无障碍掉线守护通道（不显示在通知栏）"
                setShowBadge(false)
                enableVibration(false)
                enableLights(false)
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            }
        )
    }

    private fun promoteToForeground() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                if (manager.getNotificationChannel(FOREGROUND_CHANNEL_ID) == null) return
            }
            val notification = Notification.Builder(this, FOREGROUND_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_empty)
                .setContentTitle("瞬记悬浮守护")
                .setContentText("监测无障碍开关状态")
                .setOngoing(true)
                .setShowWhen(false)
                .setLocalOnly(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_SECRET)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    FOREGROUND_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(FOREGROUND_NOTIFICATION_ID, notification)
            }
        } catch (e: Throwable) {
            Log.w(TAG, "守护服务前台化失败", e)
        }
    }

    companion object {
        private const val TAG = "ShunjiOverlayGuard"
        private const val FOREGROUND_CHANNEL_ID = "floating_accessibility_runtime_v1"
        private const val FOREGROUND_NOTIFICATION_ID = 1003
        private const val THROTTLE_MS = 500L
        private const val HEARTBEAT_MS = 15_000L

        fun canWriteSecureSettings(context: Context): Boolean =
            context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
                PackageManager.PERMISSION_GRANTED

        /**
         * 根据应用设置与系统授权状态启动或停止守护。通常由设置页、MainActivity
         * 与 FloatingService 调用；未授权或开关关闭时保证守护不运行。
         */
        fun sync(context: Context) {
            val app = context.applicationContext
            val probe = Prefs(app)
            val settings = probe.current
            probe.close()
            val shouldRun = settings.ballEnabled && settings.guardEnabled &&
                canWriteSecureSettings(app)
            val intent = Intent(app, OverlayGuardService::class.java)
            if (shouldRun) {
                try {
                    ContextCompat.startForegroundService(app, intent)
                } catch (e: Throwable) {
                    Log.w(TAG, "启动守护服务失败", e)
                }
            } else {
                try {
                    app.stopService(intent)
                } catch (_: Throwable) {
                }
            }
        }
    }
}

package com.shunji.app

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.shunji.app.data.NoteStore

class ShunjiApp : Application() {
    lateinit var store: NoteStore
        private set

    override fun onCreate() {
        super.onCreate()
        clearLegacyFloatingNotification()
        store = NoteStore(this)
    }

    /**
     * 1.4.3 及更早版本用前台服务显示悬浮球。升级后进程会重启，
     * 这里再取消旧通知并删除旧频道，避免厂商系统保留历史常驻条目。
     */
    private fun clearLegacyFloatingNotification() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.cancel(LEGACY_NOTIFICATION_ID)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        manager.deleteNotificationChannel(LEGACY_HIDDEN_CHANNEL_ID)
    }

    private companion object {
        const val LEGACY_NOTIFICATION_ID = 1001
        const val LEGACY_CHANNEL_ID = "floating_entry"
        const val LEGACY_HIDDEN_CHANNEL_ID = "floating_entry_silent_v2"
    }
}

val Context.noteStore: NoteStore
    get() = (applicationContext as ShunjiApp).store

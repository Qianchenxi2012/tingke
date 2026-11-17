package com.tingke.demo.media

import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * 「通知使用权」的状态读写。
 * 这是 MediaSessionManager.getActiveSessions() 的前置条件 —— 系统不允许普通 App 直接窥探别人的播放状态。
 */
object NotificationAccess {

    fun isGranted(context: Context): Boolean {
        val flat = runCatching {
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        }.getOrNull()
        if (flat.isNullOrBlank()) return false
        val self = context.packageName
        return flat.split(':').any { entry ->
            val cn = android.content.ComponentName.unflattenFromString(entry)
            cn != null && cn.packageName == self
        }
    }

    fun settingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(":settings:fragment_args_key", context.packageName)
}

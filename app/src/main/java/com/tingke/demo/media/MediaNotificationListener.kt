package com.tingke.demo.media

import android.service.notification.NotificationListenerService
import android.util.Log

/**
 * 空实现。
 *
 * 它存在的唯一目的：获得「通知使用权」这一授权项，
 * 而 MediaSessionManager.getActiveSessions() 要求调用方必须是已授权的 NotificationListenerService。
 *
 * 本类不覆写 onNotificationPosted / onNotificationRemoved，
 * 因此不会读取、不会缓存、不会上传任何通知内容。
 * 仅覆写连接状态回调，用于联调时确认「授权是否真的生效、服务是否被系统杀掉」。
 */
class MediaNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.i(NowPlayingReader.TAG, "NotificationListener 已连接：授权生效，可以读到媒体会话")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.w(NowPlayingReader.TAG, "NotificationListener 已断开：系统可能回收了授权，需要回设置重新打开")
    }
}

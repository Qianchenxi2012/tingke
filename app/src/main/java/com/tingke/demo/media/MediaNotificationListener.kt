package com.tingke.demo.media

import android.service.notification.NotificationListenerService

/**
 * 空实现。
 *
 * 它存在的唯一目的：获得「通知使用权」这一授权项，
 * 而 MediaSessionManager.getActiveSessions() 要求调用方必须是已授权的 NotificationListenerService。
 *
 * 本类不覆写 onNotificationPosted / onNotificationRemoved，
 * 因此不会读取、不会缓存、不会上传任何通知内容。
 */
class MediaNotificationListener : NotificationListenerService()

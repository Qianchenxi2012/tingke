package com.tingke.demo.ui.theme

import android.content.Context

/**
 * 轻量偏好存储。所有键值均做类型收敛，取值永不抛异常。
 * 仅在需要 Context 的一侧使用，不向 Compose 层泄漏 Android 类型。
 */
class TingkePrefs(context: Context) {

    private val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** 主题，未知或缺失的 key 一律回落马卡龙。 */
    var themeId: TingkeThemeId
        get() = TingkeThemeId.of(sp.getString(KEY_THEME_ID, null))
        set(value) {
            sp.edit().putString(KEY_THEME_ID, value.key).apply()
        }

    /** 开发者选项是否解锁。 */
    var devUnlocked: Boolean
        get() = sp.getBoolean(KEY_DEV_UNLOCKED, false)
        set(value) {
            sp.edit().putBoolean(KEY_DEV_UNLOCKED, value).apply()
        }

    /** 是否检查更新。 */
    var updateCheckEnabled: Boolean
        get() = sp.getBoolean(KEY_UPDATE_CHECK, true)
        set(value) {
            sp.edit().putBoolean(KEY_UPDATE_CHECK, value).apply()
        }

    /** 上次自动检查更新的时间戳，用于"一天最多一次" */
    var lastUpdateCheckAt: Long
        get() = sp.getLong(KEY_LAST_UPDATE_CHECK, 0L)
        set(value) {
            sp.edit().putLong(KEY_LAST_UPDATE_CHECK, value).apply()
        }

    /** 开发者预览宽度（dp）。 */
    var devPreviewWidthDp: Int
        get() = sp.getInt(KEY_DEV_PREVIEW_W, DEFAULT_PREVIEW_W)
        set(value) {
            sp.edit().putInt(KEY_DEV_PREVIEW_W, value).apply()
        }

    private companion object {
        const val FILE = "tingke.prefs"
        const val KEY_THEME_ID = "theme_id"
        const val KEY_DEV_UNLOCKED = "dev_unlocked"
        const val KEY_UPDATE_CHECK = "update_check"
        const val KEY_LAST_UPDATE_CHECK = "last_update_check"
        const val KEY_DEV_PREVIEW_W = "dev_preview_w"
        const val DEFAULT_PREVIEW_W = 320
    }
}

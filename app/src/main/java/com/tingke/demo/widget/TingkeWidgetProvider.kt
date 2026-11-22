package com.tingke.demo.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.tingke.demo.MainActivity
import com.tingke.demo.R

/**
 * 桌面小组件：显示最近写下的一条，点一下回到应用继续记。
 * 用 RemoteViews 而不是 Glance，避免为了一个 2x2 卡片引入整套 Compose 渲染依赖。
 */
class TingkeWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { update(context, appWidgetManager, it) }
    }

    companion object {
        private const val PREFS = "tingke.widget"
        private const val KEY_LAST = "last"

        /** 记录保存/删除后由 ViewModel 调用 */
        fun remember(context: Context, title: String, note: String) {
            val text = buildString {
                if (title.isNotBlank()) append(title)
                if (note.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append(note)
                }
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST, text)
                .apply()
            refresh(context)
        }

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, TingkeWidgetProvider::class.java))
            ids.forEach { update(context, manager, it) }
        }

        private fun update(context: Context, manager: AppWidgetManager, id: Int) {
            val last = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_LAST, null)

            val views = RemoteViews(context.packageName, R.layout.widget_tingke)
            views.setTextViewText(
                R.id.widget_last,
                last?.takeIf { it.isNotBlank() } ?: "还没有记录"
            )

            val intent = Intent(context, MainActivity::class.java)
            val pending = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            manager.updateAppWidget(id, views)
        }
    }
}

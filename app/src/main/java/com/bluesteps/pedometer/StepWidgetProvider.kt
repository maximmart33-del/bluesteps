package com.bluesteps.pedometer

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class StepWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, widgetId)
        }
    }

    companion object {
        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, StepWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = PrefsManager(context)
            val db = StepDatabaseHelper(context)
            val today = StepUtils.todayKey()
            val record = db.getRecord(today, prefs.dailyGoal)
            val stats = db.getAllTimeStats(prefs.dailyGoal)

            val steps = record.steps
            val goal = prefs.dailyGoal
            val progress = ((steps.toFloat() / goal.toFloat()) * 100f).toInt().coerceIn(0, 100)
            val kcal = StepUtils.calcKcal(steps, prefs.weightKg)
            val dist = StepUtils.formatDistance(steps, prefs.stepLengthCm)
            val mins = StepUtils.calcMinutes(steps)

            val views = RemoteViews(context.packageName, R.layout.widget_steps)
            views.setTextViewText(R.id.widget_steps, StepUtils.formatNumber(steps))
            views.setTextViewText(R.id.widget_goal, "/ ${StepUtils.formatNumber(goal)} шагов")
            views.setTextViewText(R.id.widget_streak, "🔥 ${stats.currentStreak}")
            views.setTextViewText(R.id.widget_details, "$kcal ккал · $dist · $mins мин")
            views.setProgressBar(R.id.widget_progress, 100, progress, false)

            val intent = Intent(context, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}

package io.github.davshn.anduril

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

// Anduril in black and white on the home screen: a tap on her opens the app, a tap on the microphone opens it straight
// into a voice message to Nod. A widget only hears taps, as the launcher keeps the long press to move it.
class VoiceWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val open = Intent(context, MainActivity::class.java).addFlags(FLAGS)
        val voice = Intent().setComponent(ComponentName(context.packageName, Voice.ENTRY)).addFlags(FLAGS)
        val views = RemoteViews(context.packageName, R.layout.widget_voice).apply {
            setOnClickPendingIntent(R.id.widget_open, PendingIntent.getActivity(context, OPEN, open, PENDING))
            setOnClickPendingIntent(R.id.widget_voice, PendingIntent.getActivity(context, VOICE, voice, PENDING))
        }
        manager.updateAppWidget(ids, views)
    }

    private companion object {
        const val OPEN = 0
        const val VOICE = 1
        const val FLAGS = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        const val PENDING = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    }
}

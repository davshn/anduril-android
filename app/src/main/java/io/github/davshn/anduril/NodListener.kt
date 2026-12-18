package io.github.davshn.anduril

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat

// The foreground service that keeps the app on the network and on Nod's event stream; see Listening. When Android
// stops the app, it is not started again: the sign-in it listens with lives in the app.
class NodListener : Service() {
    private var stream: NodStream? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(Listening.CHANNEL, getString(R.string.notifications_listening), NotificationManager.IMPORTANCE_MIN),
        )
        val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val notification = NotificationCompat.Builder(this, Listening.CHANNEL)
            .setSmallIcon(R.drawable.anduril_idle_frame_01)
            .setColor(Color.parseColor(Forest.LEAF))
            .setContentTitle(getString(R.string.listening_title))
            .setContentText(getString(R.string.listening_text))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, Listening.NOTIFICATION, notification, type)
        if (stream == null) stream = NodStream(applicationContext, ::show).also(NodStream::start)
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopSelf()
    }

    override fun onDestroy() {
        stream?.stop()
        stream = null
        super.onDestroy()
    }

    // A reply, as Nod's own notification tells it: one for each conversation, the newer taking the older's place.
    private fun show(reply: Reply) {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(Alerts.CHANNEL, getString(R.string.notifications_replies), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = Intent().setComponent(ComponentName(packageName, Alerts.ENTRY))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        reply.bot?.let { open.putExtra(Alerts.EXTRA_BOT, it) }
        reply.message?.let { open.putExtra(Alerts.EXTRA_MESSAGE, it) }
        val notification = NotificationCompat.Builder(this, Alerts.CHANNEL)
            .setSmallIcon(R.drawable.anduril_idle_frame_01)
            .setColor(Color.parseColor(Forest.LEAF))
            .setContentTitle(getString(R.string.reply_title))
            .setContentText(getString(R.string.reply_text))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(this, reply.tag.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .build()
        try {
            NotificationManagerCompat.from(this).notify(reply.tag, Alerts.NOTIFICATION, notification)
        } catch (error: SecurityException) {
            Log.w(TAG, "Notification refused", error)
        }
    }

    private companion object {
        const val TAG = "Anduril"
    }
}

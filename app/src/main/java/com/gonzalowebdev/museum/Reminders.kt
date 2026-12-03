package com.gonzalowebdev.museum

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.Calendar
import java.util.concurrent.TimeUnit

object Reminders {
    const val CHANNEL = "recordatorios"
    private const val WORK = "museum_reminder"

    /** days = 0 apaga los avisos; si no, un aviso cada N días a las 20:00 */
    fun apply(ctx: Context, days: Int) {
        val wm = WorkManager.getInstance(ctx)
        if (days <= 0) {
            wm.cancelUniqueWork(WORK)
            return
        }
        val now = Calendar.getInstance()
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 20); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            if (before(now)) add(Calendar.DAY_OF_YEAR, 1)
        }
        val req = PeriodicWorkRequestBuilder<ReminderWorker>(days.toLong(), TimeUnit.DAYS)
            .setInitialDelay(next.timeInMillis - now.timeInMillis, TimeUnit.MILLISECONDS)
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
    }
}

class ReminderWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    @SuppressLint("MissingPermission")
    override suspend fun doWork(): Result {
        val c = applicationContext
        val nm = NotificationManagerCompat.from(c)
        if (!nm.areNotificationsEnabled()) return Result.success()
        val list = AppDb.get(c).dao().list()
        if (list.isEmpty()) return Result.success()
        val unseen = list.filter { !it.seen }
        val pick = if (unseen.isNotEmpty()) unseen.random() else list.random()
        val title = if (unseen.isNotEmpty()) "Tus recuerdos te esperan" else "Un recuerdo guardado"
        val text = if (unseen.isNotEmpty()) "Tienes ${unseen.size} guardados sin ver"
        else pick.title.ifBlank { "Algo que guardaste" }

        nm.createNotificationChannel(
            NotificationChannelCompat.Builder(Reminders.CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName("Recordatorios").build()
        )
        val intent = Intent(c, MainActivity::class.java)
            .putExtra("item_id", pick.id)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(
            c, pick.id.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        nm.notify(
            1001,
            NotificationCompat.Builder(c, Reminders.CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
        )
        return Result.success()
    }
}

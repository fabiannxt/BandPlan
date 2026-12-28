package io.github.fabiannxt.bandplan.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import io.github.fabiannxt.bandplan.BandPlanApp
import io.github.fabiannxt.bandplan.MainActivity
import io.github.fabiannxt.bandplan.R
import java.util.concurrent.TimeUnit

/**
 * Benachrichtigungen auf Android (abgesprochen 17.12.2026): WorkManager weckt die App im
 * eingestellten Abstand (Standard 30 Minuten; Android bestimmt den genauen Zeitpunkt, nur mit
 * Internet). Sind Benachrichtigungen aus, wird gar nicht im Hintergrund nachgeschaut.
 * Kein Vordergrunddienst, keine Google-Dienste.
 */
object AndroidNotify {
    private const val WORK = "neues-in-der-band"
    private const val WORK_PAIRS = "paar-playlists"
    private const val CHANNEL = "neues"
    /** Was eine angetippte Benachrichtigung öffnen soll (siehe MainActivity). */
    const val EXTRA_OPEN = "bandplan.open"

    /** Ein = etwa alle [minutes] Minuten (mindestens 15, so will es Android), aus = gar nicht. */
    fun schedule(context: Context, on: Boolean, minutes: Int) = plan<NewsWorker>(context, WORK, on, minutes)

    /** Playlists von Paaren abgleichen (abgesprochen 28.12.2026) – nur, wenn es ein Paar gibt. */
    fun schedulePairs(context: Context, on: Boolean, minutes: Int) = plan<PairWorker>(context, WORK_PAIRS, on, minutes)

    private inline fun <reified W : Worker> plan(context: Context, name: String, on: Boolean, minutes: Int) {
        val wm = WorkManager.getInstance(context)
        if (!on) {
            wm.cancelUniqueWork(name)
            return
        }
        val request = PeriodicWorkRequestBuilder<W>(minutes.coerceAtLeast(15).toLong(), TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        // UPDATE: geänderter Abstand gilt sofort, ohne den Ablauf neu zu beginnen
        wm.enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun show(
        context: Context, key: String, title: String, text: String, target: String,
        hideOnLock: Boolean, lockText: String, accent: Int,
    ) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Neues in der Band", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_OPEN, target)
        val pending = PendingIntent.getActivity(
            context, key.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // Im Design der App: „BP“-Punkte als Symbol, Signalfarbe (Einstellungen → Design)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setColor(accent)
            .setSubText("BandPlan")
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
        if (hideOnLock) {
            n.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            n.setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_launcher_monochrome)
                    .setColor(accent)
                    .setContentTitle("BandPlan")
                    .setContentText(lockText)
                    .build(),
            )
        }
        // Eine Benachrichtigung je Band: neue ersetzt die alte
        manager.notify(key.hashCode(), n.build())
    }
}

/** Läuft im Hintergrund: abgleichen und Neues melden. */
class NewsWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        (applicationContext as BandPlanApp).core.backgroundCheck()
        return Result.success()
    }
}

/** Läuft im Hintergrund: gemeinsame Playlists von Paaren abgleichen. */
class PairWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        (applicationContext as BandPlanApp).core.backgroundPairs()
        return Result.success()
    }
}

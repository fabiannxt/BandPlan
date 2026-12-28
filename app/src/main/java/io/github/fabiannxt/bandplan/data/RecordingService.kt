package io.github.fabiannxt.bandplan.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import io.github.fabiannxt.bandplan.BandPlanApp
import io.github.fabiannxt.bandplan.MainActivity
import io.github.fabiannxt.bandplan.R

/**
 * „Zusammen aufnehmen“ (abgesprochen 28.12.2026): Solange man in einer Sitzung ist, hält dieser Dienst Mikrofon und
 * WLAN-Verbindung auch bei gesperrtem Bildschirm am Laufen – immer mit sichtbarer Benachrichtigung. Er startet nur
 * durch Tippen auf „Sitzung starten“ oder „Beitreten“ und endet mit der Sitzung. Er nimmt nichts selbst auf.
 */
class RecordingService : Service() {
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val text = intent?.getStringExtra(TEXT)
        if (text == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val ok = runCatching {
            ServiceCompat.startForeground(
                this, ID, build(text),
                if (android.os.Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0,
            )
        }.isSuccess
        if (!ok) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (wake == null) runCatching {
            // Höchstens 6 Stunden, falls die App das Beenden verpasst
            wake = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "bandplan:aufnahme")
                ?.apply { setReferenceCounted(false); acquire(6 * 60 * 60 * 1000L) }
            // Sonst schläft das WLAN bei gesperrtem Bildschirm ein und die Handys verlieren sich
            @Suppress("DEPRECATION")
            wifi = (applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)
                ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "bandplan:aufnahme")
                ?.apply { setReferenceCounted(false); acquire() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { wake?.release() }
        runCatching { wifi?.release() }
        super.onDestroy()
    }

    /** App aus „Zuletzt verwendet“ gewischt: laufende Aufnahme weiterlaufen lassen, sonst Sitzung verlassen */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val together = (application as BandPlanApp).core.together
        if (together.ui.value.session?.recording.isNullOrEmpty()) together.leave()
    }

    private fun build(text: String): Notification {
        val core = (application as BandPlanApp).core
        val manager = getSystemService(NotificationManager::class.java)
        if (manager?.getNotificationChannel(CHANNEL) == null) manager?.createNotificationChannel(
            NotificationChannel(CHANNEL, "Zusammen aufnehmen", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
        val open = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(AndroidNotify.EXTRA_OPEN, "zusammen:${core.together.ui.value.session?.bandId.orEmpty()}")
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Zusammen aufnehmen")
            .setContentText(text)
            .setContentIntent(PendingIntent.getActivity(this, 8, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val ID = 43
        private const val CHANNEL = "aufnahme"
        private const val TEXT = "text"

        /** Beim Start ist die App immer sichtbar (man tippt gerade); danach ändert ein Aufruf nur den Text. */
        fun update(context: Context, on: Boolean, text: String) {
            val intent = Intent(context, RecordingService::class.java)
            runCatching { if (on) context.startService(intent.putExtra(TEXT, text)) else context.stopService(intent) }
        }
    }
}

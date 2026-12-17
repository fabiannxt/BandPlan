package io.github.fabiannxt.bandplan.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle
import io.github.fabiannxt.bandplan.BandPlanApp
import io.github.fabiannxt.bandplan.MainActivity
import io.github.fabiannxt.bandplan.R
import io.github.fabiannxt.bandplan.ui.AudioHub
import io.github.fabiannxt.bandplan.ui.NowPlaying

/**
 * Wiedergabe bei geschlossener App (abgesprochen 17.12.2026), wie bei Spotify: Solange eine
 * eigene Aufnahme läuft oder pausiert ist, zeigt Android eine Abspiel-Benachrichtigung mit
 * ⏪ 10 s · ⏯ · 10 s ⏩ · ✕ (auch auf dem Sperrbildschirm, mit Kopfhörer-/Bluetooth-Tasten).
 * App aus „Zuletzt verwendet“ wegwischen = Stopp. Keine Google-Dienste, kein Internet.
 */
class PlaybackService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var session: MediaSessionCompat
    private var audio: AudioManager? = null
    private var focus: AudioFocusRequest? = null
    private var foreground = false
    private var shown: Triple<NowPlaying?, Boolean, Long>? = null
    private var lastPosUpdate = 0L

    /** Kopfhörer abgezogen → pausieren (wie jede Musik-App) */
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (AudioHub.isPlaying) AudioHub.toggle()
        }
    }

    /** Anruf oder andere App spielt Ton → pausieren */
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            if (AudioHub.isPlaying) AudioHub.toggle()
        }
    }

    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(AudioManager::class.java)
        session = MediaSessionCompat(this, "BandPlan").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() { if (!AudioHub.isPlaying) AudioHub.toggle() }
                override fun onPause() { if (AudioHub.isPlaying) AudioHub.toggle() }
                override fun onRewind() = AudioHub.skip(-SKIP)
                override fun onFastForward() = AudioHub.skip(SKIP)
                override fun onSkipToPrevious() = AudioHub.skip(-SKIP)
                override fun onSkipToNext() = AudioHub.skip(SKIP)
                override fun onSeekTo(pos: Long) = AudioHub.seekTo(pos)
                override fun onStop() = stopAll()
                // Eigene Knöpfe (Android 13+ zeigt nur diese neben ⏯): −10 s, +10 s, Beenden
                override fun onCustomAction(action: String?, extras: android.os.Bundle?) {
                    when (action) {
                        ACTION_BACK -> AudioHub.skip(-SKIP)
                        ACTION_FORWARD -> AudioHub.skip(SKIP)
                        ACTION_STOP -> stopAll()
                    }
                }
            })
            isActive = true
        }
        ContextCompat.registerReceiver(
            this, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        handler.post(loop)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> AudioHub.toggle()
            ACTION_BACK -> AudioHub.skip(-SKIP)
            ACTION_FORWARD -> AudioHub.skip(SKIP)
            ACTION_STOP -> {
                stopAll()
                return START_NOT_STICKY
            }
        }
        // Sofort als Vordergrund melden (Android verlangt das nach dem Start)
        update(force = true)
        return START_NOT_STICKY
    }

    /** App aus „Zuletzt verwendet“ weggewischt → Wiedergabe beenden (abgesprochen) */
    override fun onTaskRemoved(rootIntent: Intent?) {
        stopAll()
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(loop)
        runCatching { unregisterReceiver(noisy) }
        abandonFocus()
        session.release()
        super.onDestroy()
    }

    private fun stopAll() {
        AudioHub.stop()
        abandonFocus()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        foreground = false
        stopSelf()
    }

    /** Zweimal pro Sekunde: Zustand der App in Benachrichtigung und Sitzung spiegeln */
    private val loop = object : Runnable {
        override fun run() {
            AudioHub.tick()
            update(force = false)
            handler.postDelayed(this, 500)
        }
    }

    private fun update(force: Boolean) {
        val now = AudioHub.now
        if (now == null) {
            // Nichts mehr da (z. B. ✕ in der App) → Dienst beenden. Gerade erst gestartet:
            // Android verlangt trotzdem einmal startForeground, sonst stürzt die App ab.
            if (force && !foreground) {
                runCatching { startAsForeground(placeholder()) }
            }
            if (foreground || force) {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                foreground = false
            }
            abandonFocus()
            stopSelf()
            return
        }
        val playing = AudioHub.isPlaying
        val length = AudioHub.length()
        val key = Triple(now, playing, length)
        val t = System.currentTimeMillis()
        if (!force && key == shown && t - lastPosUpdate < 5_000) return
        shown = key
        lastPosUpdate = t
        if (playing) requestFocus()

        val band = (application as BandPlanApp).core.store.data.value.bands.firstOrNull { it.id == now.bandId }
        session.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, now.song)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, now.track)
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, band?.title ?: "BandPlan")
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, length)
                .putBitmap(MediaMetadataCompat.METADATA_KEY_ART, art(now))
                .build(),
        )
        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or PlaybackStateCompat.ACTION_SEEK_TO or
                        PlaybackStateCompat.ACTION_REWIND or PlaybackStateCompat.ACTION_FAST_FORWARD or
                        PlaybackStateCompat.ACTION_STOP,
                )
                .addCustomAction(PlaybackStateCompat.CustomAction.Builder(ACTION_BACK, "10 s zurück", R.drawable.ic_bp_back10).build())
                .addCustomAction(PlaybackStateCompat.CustomAction.Builder(ACTION_FORWARD, "10 s vor", R.drawable.ic_bp_forward10).build())
                .addCustomAction(PlaybackStateCompat.CustomAction.Builder(ACTION_STOP, "Beenden", R.drawable.ic_bp_close).build())
                .setState(
                    if (playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                    AudioHub.position(),
                    if (playing) 1f else 0f,
                )
                .build(),
        )

        val notification = build(now, band?.title, playing, band?.photo)
        // Läuft: fest in der Leiste (Vordergrund). Pausiert: bleibt sichtbar, lässt sich wegwischen.
        if ((playing || force) && !foreground) runCatching { startAsForeground(notification) }
        if (!playing && foreground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
            foreground = false
        }
        getSystemService(NotificationManager::class.java)?.notify(ID, notification)
    }

    private fun startAsForeground(n: Notification) {
        ServiceCompat.startForeground(
            this, ID, n,
            if (android.os.Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
        )
        foreground = true
    }

    private fun placeholder(): Notification {
        build(NowPlaying("", "", "BandPlan", ""), null, false, null) // legt den Kanal an
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("BandPlan")
            .setSilent(true)
            .build()
    }

    private fun build(now: NowPlaying, bandTitle: String?, playing: Boolean, photo: String?): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager?.getNotificationChannel(CHANNEL) == null) {
            manager?.createNotificationChannel(
                NotificationChannel(CHANNEL, "Wiedergabe", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                },
            )
        }
        val open = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(AndroidNotify.EXTRA_OPEN, "demo:${now.bandId}/${now.demoId}")
        val content = PendingIntent.getActivity(this, 7, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setColor(accent())
            .setContentTitle(now.song)
            .setContentText(now.track)
            .setSubText(bandTitle ?: "BandPlan")
            .setLargeIcon(art(now))
            .setContentIntent(content)
            .setDeleteIntent(action(ACTION_STOP, 4))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(playing)
            .addAction(R.drawable.ic_bp_back10, "10 s zurück", action(ACTION_BACK, 1))
            .addAction(
                if (playing) R.drawable.ic_bp_pause else R.drawable.ic_bp_play,
                if (playing) "Pause" else "Abspielen",
                action(ACTION_TOGGLE, 2),
            )
            .addAction(R.drawable.ic_bp_forward10, "10 s vor", action(ACTION_FORWARD, 3))
            .addAction(R.drawable.ic_bp_close, "Beenden", action(ACTION_STOP, 4))
            .setStyle(
                MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2),
            )
            .build()
    }

    private fun action(name: String, code: Int): PendingIntent = PendingIntent.getService(
        this, code, Intent(this, PlaybackService::class.java).setAction(name),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * Bild für die Wiedergabe-Anzeige (Android legt es als Hintergrund hinter die Steuerung):
     * im Stil der App – Graphit, Punktraster, Wellenform in der Signalfarbe, „BP“-Punkte.
     * Je Song eine eigene, gleichbleibende Wellenform. Kein Bandfoto (gewünscht 17.12.2026).
     */
    private var artCache: Pair<String, Bitmap>? = null
    private fun art(now: NowPlaying): Bitmap {
        val key = "${now.demoId}|${now.track}|${accent()}"
        artCache?.let { if (it.first == key) return it.second }
        val size = 512
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val accent = accent()
        // Graphit mit leichtem Schimmer der Signalfarbe oben rechts
        c.drawColor(0xFF161616.toInt())
        p.shader = android.graphics.RadialGradient(
            size * 0.8f, size * 0.1f, size * 0.9f,
            (accent and 0x00FFFFFF) or 0x55000000, 0x00000000, android.graphics.Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), p)
        p.shader = null
        // Punktraster wie im App-Hintergrund
        p.color = 0x22FFFFFF
        var y = 16f
        while (y < size) {
            var x = 16f
            while (x < size) { c.drawCircle(x, y, 2f, p); x += 32f }
            y += 32f
        }
        // Wellenform in der Signalfarbe (aus dem Songnamen abgeleitet, immer gleich)
        val rnd = java.util.Random(now.demoId.hashCode().toLong() * 31 + now.track.hashCode())
        val bars = 40
        val w = size / bars.toFloat()
        val mid = size * 0.62f
        for (i in 0 until bars) {
            val env = kotlin.math.sin(Math.PI * (i + 0.5) / bars).toFloat()
            val h = (0.15f + 0.85f * rnd.nextFloat()) * env * size * 0.28f + 6f
            p.color = accent
            p.alpha = 150 + rnd.nextInt(105)
            c.drawRoundRect(i * w + w * 0.2f, mid - h, i * w + w * 0.8f, mid + h * 0.6f, w * 0.3f, w * 0.3f, p)
        }
        // „BP“-Punkte klein unten links
        runCatching { BitmapFactory.decodeResource(resources, R.drawable.cover_bandplan) }.getOrNull()?.let { logo ->
            val r = android.graphics.RectF(28f, size - 124f, 124f, size - 28f)
            p.alpha = 255
            c.drawBitmap(logo, null, r, p)
        }
        artCache = key to bmp
        return bmp
    }

    private fun accent(): Int {
        val id = (application as BandPlanApp).core.store.data.value.teSignal
        return when (id) {
            "rot" -> 0xFFD71921.toInt()
            "gelb" -> 0xFFF2B200.toInt()
            "blau" -> 0xFF1463FF.toInt()
            "gruen" -> 0xFF00A36C.toInt()
            "mono" -> 0xFF1A1A1A.toInt()
            else -> 0xFFFF5F00.toInt()
        }
    }

    private fun requestFocus() {
        val a = audio ?: return
        if (focus != null) return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setOnAudioFocusChangeListener(focusListener)
            .build()
        if (a.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) focus = req
    }

    private fun abandonFocus() {
        focus?.let { audio?.abandonAudioFocusRequest(it) }
        focus = null
    }

    companion object {
        private const val ID = 4711
        private const val CHANNEL = "wiedergabe"
        private const val SKIP = 10_000L
        private const val ACTION_TOGGLE = "bandplan.toggle"
        private const val ACTION_BACK = "bandplan.back"
        private const val ACTION_FORWARD = "bandplan.forward"
        private const val ACTION_STOP = "bandplan.stop"

        /** Von der App aus starten, sobald etwas abgespielt wird (App ist dabei sichtbar). */
        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, PlaybackService::class.java)) }
        }
    }
}

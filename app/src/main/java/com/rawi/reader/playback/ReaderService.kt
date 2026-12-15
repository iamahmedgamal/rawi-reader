package com.rawi.reader.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.media.session.MediaButtonReceiver
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import com.rawi.reader.MainActivity
import com.rawi.reader.RawiApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground service: keeps reading with the screen locked and exposes
 * lock-screen + Bluetooth controls via MediaSession.
 *
 * Audio focus: pause on permanent loss, resume on gain if we were playing.
 * The service never uploads anything and never plays ads — it only drives
 * the on-device TTS engines.
 */
class ReaderService : LifecycleService() {

    companion object {
        const val CHANNEL_ID = "rawi_playback"
        const val NOTIFICATION_ID = 1001
        const val ACTION_PLAY = "com.rawi.reader.PLAY"
        /** Start foreground only; the UI calls controller.play() itself
         *  (ACTION_PLAY would double-start the current sentence). */
        const val ACTION_ENSURE_FOREGROUND = "com.rawi.reader.ENSURE_FOREGROUND"
        const val ACTION_PAUSE = "com.rawi.reader.PAUSE"
        const val ACTION_NEXT = "com.rawi.reader.NEXT"
        const val ACTION_PREV = "com.rawi.reader.PREV"
        const val ACTION_STOP = "com.rawi.reader.STOP"
        const val EXTRA_BOOK_ID = "book_id"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var audioManager: AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var wasPlayingBeforeFocusLoss = false

    private val controller get() = (application as RawiApplication).container.playbackController

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                wasPlayingBeforeFocusLoss = controller.state.value.isPlaying
                if (wasPlayingBeforeFocusLoss) controller.pause()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (wasPlayingBeforeFocusLoss) {
                    wasPlayingBeforeFocusLoss = false
                    controller.play()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        createChannel()
        mediaSession = MediaSessionCompat(this, "RawiSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() { this@ReaderService.controller.play() }
                override fun onPause() { this@ReaderService.controller.pause() }
                override fun onStop() {
                    this@ReaderService.controller.stop()
                    stopSelf()
                }

                override fun onSkipToNext() { this@ReaderService.controller.skipSentence(1) }
                override fun onSkipToPrevious() { this@ReaderService.controller.skipSentence(-1) }
            })
            isActive = true
        }
        scope.launch {
            controller.state.collectLatest { state ->
                updateMediaSession(state)
                updateNotification(state)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_PLAY -> {
                requestFocus()
                controller.play()
            }
            ACTION_ENSURE_FOREGROUND -> requestFocus()
            ACTION_PAUSE -> controller.pause()
            ACTION_NEXT -> controller.skipSentence(1)
            ACTION_PREV -> controller.skipSentence(-1)
            ACTION_STOP -> {
                controller.stop()
                abandonFocus()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        val state = controller.state.value
        startForeground(NOTIFICATION_ID, buildNotification(state))
        MediaButtonReceiver.handleIntent(mediaSession, intent)
        return START_STICKY
    }

    private fun requestFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
            audioFocusRequest = request
            audioManager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                audioFocusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN
            )
        }
    }

    private fun abandonFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(audioFocusListener)
        }
    }

    private fun updateMediaSession(state: PlaybackState) {
        val playbackState = if (state.isPlaying) PlaybackStateCompat.STATE_PLAYING
        else PlaybackStateCompat.STATE_PAUSED
        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_STOP or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                        PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
                )
                .setState(playbackState, state.currentSentence.toLong(), state.rate)
                .build()
        )
        mediaSession.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, state.bookTitle)
                .putString(
                    MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE,
                    "جملة ${state.currentSentence + 1} من ${state.totalSentences} — ${state.engineLabel}"
                )
                .putLong(MediaMetadataCompat.METADATA_KEY_NUM_TRACKS, state.totalSentences.toLong())
                .putLong(MediaMetadataCompat.METADATA_KEY_TRACK_NUMBER, state.currentSentence.toLong())
                .build()
        )
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "تشغيل راوي", NotificationManager.IMPORTANCE_LOW
            ).apply { description = "التحكم في قراءة الكتاب الحالي" }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun pendingIntent(action: String): PendingIntent {
        val intent = Intent(this, ReaderService::class.java).setAction(action)
        return PendingIntent.getService(
            this, action.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildNotification(state: PlaybackState): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(state.bookTitle.ifEmpty { "راوي" })
            .setContentText(
                if (state.totalSentences > 0) {
                    "جملة ${state.currentSentence + 1} من ${state.totalSentences} — ${state.engineLabel}"
                } else {
                    "جاهز للقراءة"
                }
            )
            .setContentIntent(openApp)
            .setOngoing(state.isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_previous, "السابقة", pendingIntent(ACTION_PREV))
            .addAction(
                if (state.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (state.isPlaying) "إيقاف" else "تشغيل",
                pendingIntent(if (state.isPlaying) ACTION_PAUSE else ACTION_PLAY)
            )
            .addAction(android.R.drawable.ic_media_next, "التالية", pendingIntent(ACTION_NEXT))
            .setStyle(
                androidx.media.app.NotificationCompat.MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        return builder.build()
    }

    private fun updateNotification(state: PlaybackState) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(state))
    }

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }

    override fun onDestroy() {
        mediaSession.release()
        abandonFocus()
        scope.cancel()
        super.onDestroy()
    }
}

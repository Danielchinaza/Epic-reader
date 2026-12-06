package com.example.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import androidx.media.session.MediaButtonReceiver
import com.example.EpicReaderApp
import com.example.MainActivity
import com.example.R

class NarrationPlaybackService : Service() {

    companion object {
        const val CHANNEL_ID = "epic_reader_playback"
        const val NOTIFICATION_ID = 4041
        const val ACTION_PLAY_OR_UPDATE = "com.example.action.PLAY_OR_UPDATE"
        const val ACTION_UPDATE_STATE = "com.example.action.UPDATE_STATE"
        const val ACTION_PLAY_PAUSE = "com.example.action.PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.action.NEXT"
        const val ACTION_PREV = "com.example.action.PREV"
        const val ACTION_STOP = "com.example.action.STOP"
    }

    private lateinit var mediaSession: MediaSessionCompat
    private lateinit var playbackController: PlaybackController
    private var wakeLock: PowerManager.WakeLock? = null
    private var isForegroundActive = false

    override fun onCreate() {
        super.onCreate()
        playbackController = (application as EpicReaderApp).playbackController
        createNotificationChannel()

        mediaSession = MediaSessionCompat(this, "EpicReaderSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    playbackController.play()
                }

                override fun onPause() {
                    playbackController.pause()
                }

                override fun onSkipToNext() {
                    playbackController.nextSentence()
                }

                override fun onSkipToPrevious() {
                    playbackController.previousSentence()
                }

                override fun onStop() {
                    stopPlaybackService()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        MediaButtonReceiver.handleIntent(mediaSession, intent)

        when (intent?.action) {
            ACTION_PLAY_PAUSE -> playbackController.togglePlayPause()
            ACTION_NEXT -> playbackController.nextSentence()
            ACTION_PREV -> playbackController.previousSentence()
            ACTION_STOP -> {
                playbackController.pause()
                stopPlaybackService()
                return START_NOT_STICKY
            }
        }

        updateSessionAndNotification()
        return START_STICKY
    }

    private fun updateSessionAndNotification() {
        val state = playbackController.state.value
        val book = state.activeBook
        if (book == null) {
            stopPlaybackService()
            return
        }

        val playbackStateCode = if (state.isPlaying) {
            PlaybackStateCompat.STATE_PLAYING
        } else {
            PlaybackStateCompat.STATE_PAUSED
        }

        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
            PlaybackStateCompat.ACTION_STOP

        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(playbackStateCode, state.activeSentenceIndex.toLong(), 1.0f)
                .build()
        )

        val coverBitmap = loadCoverBitmap(book.coverPath)
        val metadataBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, book.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, book.author)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, state.currentChapterTitle.ifBlank { "Chapter ${state.currentChapterIndex + 1}" })
        if (coverBitmap != null) {
            metadataBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, coverBitmap)
            metadataBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, coverBitmap)
        }
        mediaSession.setMetadata(metadataBuilder.build())

        val notification = buildNotification(
            title = book.title,
            subtitle = state.currentChapterTitle.ifBlank { "Chapter ${state.currentChapterIndex + 1}" },
            isPlaying = state.isPlaying,
            coverBitmap = coverBitmap
        )

        if (state.isPlaying) {
            acquireWakeLock()
            startForeground(NOTIFICATION_ID, notification)
            isForegroundActive = true
        } else {
            releaseWakeLock()
            if (isForegroundActive) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_DETACH)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(false)
                }
                isForegroundActive = false
            }
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        coverBitmap: Bitmap?
    ): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevPending = servicePendingIntent(ACTION_PREV, 1)
        val playPausePending = servicePendingIntent(ACTION_PLAY_PAUSE, 2)
        val nextPending = servicePendingIntent(ACTION_NEXT, 3)
        val stopPending = servicePendingIntent(ACTION_STOP, 4)

        val playPauseIcon = if (isPlaying) R.drawable.ic_notif_pause else R.drawable.ic_notif_play
        val playPauseLabel = if (isPlaying) "Pause" else "Play"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_book)
            .setLargeIcon(coverBitmap)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(contentPendingIntent)
            .setDeleteIntent(stopPending)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(isPlaying)
            .setSilent(true)
            .addAction(R.drawable.ic_notif_prev, "Previous", prevPending)
            .addAction(playPauseIcon, playPauseLabel, playPausePending)
            .addAction(R.drawable.ic_notif_next, "Next", nextPending)
            .setStyle(
                MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()
    }

    private fun servicePendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, NarrationPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun loadCoverBitmap(coverPath: String?): Bitmap? {
        if (!coverPath.isNullOrBlank()) {
            runCatching { BitmapFactory.decodeFile(coverPath) }.getOrNull()?.let { return it }
        }
        return runCatching {
            BitmapFactory.decodeResource(resources, R.drawable.img_cover_default_1796550314228)
        }.getOrNull()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Audiobook Narration",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Lock-screen and background controls for EpicReader narration"
                setShowBadge(false)
            }
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "EpicReader::NarrationWakeLock")
            .apply { acquire(4 * 60 * 60 * 1000L) }
    }

    private fun releaseWakeLock() {
        if (wakeLock?.isHeld == true) {
            runCatching { wakeLock?.release() }
        }
    }

    private fun stopPlaybackService() {
        releaseWakeLock()
        isForegroundActive = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        releaseWakeLock()
        mediaSession.isActive = false
        mediaSession.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

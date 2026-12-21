package elliptic.android

import android.app.*
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import elliptic.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest

class PlaybackService : Service() {
    private val scope = CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private lateinit var session: MediaSession
    private lateinit var audio: AudioManager
    private var focus: AudioFocusRequest? = null
    private val listener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) Tunes.controller.pause()
    }
    private val noisy = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) { Tunes.controller.pause() }
    }
    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(AudioManager::class.java)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("music", "Music playback", NotificationManager.IMPORTANCE_LOW))
        session = MediaSession(this, "EllipticTunes").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { requestFocus(); Tunes.controller.play() }
                override fun onPause() { Tunes.controller.pause() }
                override fun onStop() { Tunes.controller.stop() }
            })
            isActive = true
            setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Elliptic Tunes").build())
        }
        registerReceiver(noisy, android.content.IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        requestFocus()
        startForeground(1, notification(PlayStatus.Loading))
        scope.launch {
            Tunes.controller.state.collectLatest { state ->
                session.setPlaybackState(PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_STOP)
                    .setState(if (state.status == PlayStatus.Playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                        PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build())
                getSystemService(NotificationManager::class.java).notify(1, notification(state.status))
            }
        }
    }
    private fun requestFocus() {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setOnAudioFocusChangeListener(listener).build()
        focus = request
        if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            scope.launch { delay(100); Tunes.controller.pause() }
        }
    }
    private fun action(name: String, code: Int) = PendingIntent.getService(this, code,
        Intent(this, PlaybackService::class.java).setAction(name), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun notification(status: PlayStatus): Notification {
        val playing = status == PlayStatus.Playing || status == PlayStatus.Loading
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "music").setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Elliptic Tunes").setContentText(if (playing) "Playing generative music" else "Paused")
            .setContentIntent(open).setOngoing(playing)
            .addAction(Notification.Action.Builder(if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (playing) "Pause" else "Play", action(if (playing) "pause" else "play", 1)).build())
            .addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Stop", action("stop", 2)).build())
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0)).build()
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when(intent?.action) {
            "pause" -> Tunes.controller.pause()
            "play" -> { requestFocus(); Tunes.controller.play() }
            "stop" -> Tunes.controller.stop()
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        unregisterReceiver(noisy)
        focus?.let { audio.abandonAudioFocusRequest(it) }
        session.release(); scope.cancel(); stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}

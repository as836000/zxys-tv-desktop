package com.zxys.tvdesktop

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.SurfaceHolder
import android.view.SurfaceView

/**
 * v0.1.9 seamless loop player. The old VideoView + isLooping flashed black
 * at every loop point on the YunOS 6.1 box: the decoder rewound and the
 * SurfaceView showed black until the first frame of the next round.
 *
 * Fix: two MediaPlayers in relay. While the current one plays, the next is
 * prepared with the same source and handed over with setNextMediaPlayer, so
 * the framework switches at the exact end with no surface reset. Only one
 * decoder actually runs at a time; the next is merely prepared.
 *
 * Fallback for firmware that rejects setNextMediaPlayer: plain isLooping,
 * but [onBeforeLoop] fires shortly before the end so the caller can fade
 * the poster back in over the rewind, and [onFirstFrame] fires when frames
 * render again so the poster fades out. Black never shows either way.
 */
class LoopVideoView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {

    var onFirstFrame: (() -> Unit)? = null
    var onBeforeLoop: (() -> Unit)? = null
    var onError: (() -> Unit)? = null

    private var sourceUri: Uri? = null
    private var current: MediaPlayer? = null
    private var next: MediaPlayer? = null
    private var surfaceReady = false
    private var wantPlaying = false
    private var relayOk = true
    private var retriedPlain = false
    private var released = false
    private val handler = Handler(Looper.getMainLooper())
    private var loopWatch: Runnable? = null

    init {
        holder.addCallback(this)
    }

    fun setSource(uri: Uri) {
        sourceUri = uri
        if (surfaceReady) restartPlayers()
    }

    fun startPlayback() {
        wantPlaying = true
        val mp = current
        if (mp != null) {
            runCatching { if (!mp.isPlaying) mp.start() }
        } else if (surfaceReady) {
            restartPlayers()
        }
    }

    fun pausePlayback() {
        wantPlaying = false
        runCatching { current?.pause() }
    }

    fun releasePlayers() {
        released = true
        stopLoopWatch()
        releasePlayer(current); current = null
        releasePlayer(next); next = null
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        released = false
        if (sourceUri != null && current == null) restartPlayers()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        stopLoopWatch()
        releasePlayer(current); current = null
        releasePlayer(next); next = null
    }

    private fun restartPlayers() {
        stopLoopWatch()
        releasePlayer(current); current = null
        releasePlayer(next); next = null
        relayOk = true
        retriedPlain = false
        val uri = sourceUri ?: return
        val mp = newPlayer(uri, isNext = false) ?: run { onError?.invoke(); return }
        current = mp
        mp.setOnPreparedListener { prepared ->
            if (released || prepared !== current) return@setOnPreparedListener
            if (wantPlaying) runCatching { prepared.start() }
            prepareNext()
            startLoopWatch()
        }
        runCatching { mp.prepareAsync() }.onFailure { onCurrentError() }
    }

    private fun newPlayer(uri: Uri, isNext: Boolean): MediaPlayer? = runCatching {
        MediaPlayer().apply {
            // android.resource raw files: open by fd with offset/length,
            // the Uri route fails on some firmware/emulators.
            val resId = if (uri.scheme == "android.resource") {
                uri.lastPathSegment?.toIntOrNull()
            } else null
            if (resId != null) {
                context.resources.openRawResourceFd(resId).use { afd ->
                    setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
            } else {
                setDataSource(context, uri)
            }
            setSurface(holder.surface)
            setVolume(0f, 0f)
            runCatching {
                setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
            }
            setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    onFirstFrame?.invoke()
                }
                false
            }
            setOnErrorListener { _, _, _ ->
                if (!released) {
                    // The relay (next) player failing must never kill the
                    // wallpaper: drop the relay, loop plainly instead.
                    if (isNext) onNextError() else onCurrentError()
                }
                true
            }
            setOnCompletionListener { done -> onPlayerCompleted(done) }
        }
    }.getOrNull()

    /** Prepares the relay player and hands it to the current one. */
    private fun prepareNext() {
        val uri = sourceUri ?: return
        val cur = current ?: return
        if (!relayOk || next != null) return
        val nxt = newPlayer(uri, isNext = true) ?: run { relayOk = false; return }
        next = nxt
        nxt.setOnPreparedListener { prepared ->
            if (released || prepared !== next) return@setOnPreparedListener
            val c = current
            if (c == null) {
                relayOk = false
                return@setOnPreparedListener
            }
            val handed = runCatching { c.setNextMediaPlayer(prepared) }.isSuccess
            if (!handed) {
                relayOk = false
                runCatching { c.isLooping = true }
                releasePlayer(next); next = null
            }
        }
        runCatching { nxt.prepareAsync() }.onFailure {
            relayOk = false
            runCatching { current?.isLooping = true }
            releasePlayer(next); next = null
        }
    }

    private fun onNextError() {
        relayOk = false
        releasePlayer(next); next = null
        runCatching { current?.isLooping = true }
        startLoopWatch()
    }

    private fun onCurrentError() {
        if (released) return
        if (!retriedPlain) {
            // One plain single-player retry (no relay) before giving up.
            retriedPlain = true
            relayOk = false
            stopLoopWatch()
            releasePlayer(current); current = null
            releasePlayer(next); next = null
            val uri = sourceUri ?: run { onError?.invoke(); return }
            val mp = newPlayer(uri, isNext = false) ?: run { onError?.invoke(); return }
            current = mp
            mp.isLooping = true
            mp.setOnPreparedListener { prepared ->
                if (released || prepared !== current) return@setOnPreparedListener
                if (wantPlaying) runCatching { prepared.start() }
                startLoopWatch()
            }
            runCatching { mp.prepareAsync() }.onFailure { onError?.invoke() }
        } else {
            onError?.invoke()
        }
    }

    private fun onPlayerCompleted(done: MediaPlayer) {
        if (released) return
        val nxt = next
        if (relayOk && nxt != null && done === current) {
            // The framework already started the next player seamlessly.
            releasePlayer(done)
            current = nxt
            next = null
            if (!wantPlaying) runCatching { nxt.pause() }
            onFirstFrame?.invoke()
            prepareNext()
            startLoopWatch()
        } else if (!relayOk) {
            // isLooping fallback: frames are rendering again after rewind.
            onFirstFrame?.invoke()
            startLoopWatch()
        }
    }

    /**
     * Fallback only: when the relay is unavailable, warn shortly before the
     * loop point so the poster can cover the rewind.
     */
    private fun startLoopWatch() {
        stopLoopWatch()
        if (relayOk) return
        val r = object : Runnable {
            override fun run() {
                val mp = current ?: return
                if (!wantPlaying || released) return
                val dur = runCatching { mp.duration }.getOrDefault(0)
                val pos = runCatching { mp.currentPosition }.getOrDefault(0)
                if (dur > 0 && pos > 0 && dur - pos <= 350) {
                    onBeforeLoop?.invoke()
                    return
                }
                handler.postDelayed(this, 120)
            }
        }
        loopWatch = r
        handler.postDelayed(r, 120)
    }

    private fun stopLoopWatch() {
        loopWatch?.let { handler.removeCallbacks(it) }
        loopWatch = null
    }

    private fun releasePlayer(mp: MediaPlayer?) {
        if (mp == null) return
        runCatching { mp.setOnCompletionListener(null) }
        runCatching { mp.setOnErrorListener(null) }
        runCatching { mp.setOnInfoListener(null) }
        runCatching { mp.stop() }
        runCatching { mp.release() }
    }
}

package com.zxys.tvdesktop

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import android.widget.FrameLayout
import android.widget.ImageView

/**
 * v0.1.13 loop player: no visible flash at the loop point, even on the
 * YunOS 6.1 box whose decoder rewinds slowly and whose firmware may not
 * honour setNextMediaPlayer.
 *
 * The videos themselves are already baked seamless (tail cross-fades into
 * the first frame), so the flash Lin saw was never a content seam: it was
 * the video surface going black for a beat at the loop point, or the
 * static poster fading back in over the rewind (which itself reads as a
 * flash). Fix, in order:
 *
 * 1. TextureView instead of SurfaceView, so the current frame can be
 *    captured with getBitmap() on API 21 (PixelCopy needs API 24).
 * 2. Shortly before the loop point the live frame is frozen into an
 *    ImageView laid exactly over the video, shown instantly with no fade.
 *    Whatever the decoder/surface does during the rewind or relay switch
 *    happens underneath that frozen frame.
 * 3. The cover is removed once the new round is rendering (rendering-start
 *    info, position wrap, or a short safety delay), again with no fade:
 *    frozen last frame and seamless first frame look the same, so the
 *    swap is invisible.
 * 4. The relay player is kept, but its failure no longer brings the
 *    static poster back: plain isLooping under the frozen frame is
 *    already seamless.
 */
class LoopVideoView(context: Context) : FrameLayout(context), TextureView.SurfaceTextureListener {

    var onFirstFrame: (() -> Unit)? = null
    var onError: (() -> Unit)? = null

    private val textureView = TextureView(context)
    private val cover = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        visibility = GONE
    }

    private var sourceUri: Uri? = null
    private var current: MediaPlayer? = null
    private var next: MediaPlayer? = null
    private var surface: Surface? = null
    private var wantPlaying = false
    private var relayOk = true
    private var retriedPlain = false
    private var released = false
    private var coverShown = false
    private var lastPos = 0
    private val handler = Handler(Looper.getMainLooper())
    private var loopWatch: Runnable? = null
    private var hideCover: Runnable? = null

    init {
        addView(textureView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(cover, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        textureView.surfaceTextureListener = this
    }

    fun setSource(uri: Uri) {
        sourceUri = uri
        if (surface != null) restartPlayers()
    }

    fun startPlayback() {
        wantPlaying = true
        val mp = current
        if (mp != null) {
            runCatching { if (!mp.isPlaying) mp.start() }
        } else if (surface != null) {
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

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
        surface = Surface(st)
        released = false
        if (sourceUri != null && current == null) restartPlayers()
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        stopLoopWatch()
        releasePlayer(current); current = null
        releasePlayer(next); next = null
        surface?.release()
        surface = null
        return true
    }

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit

    private fun restartPlayers() {
        stopLoopWatch()
        hideCoverNow()
        releasePlayer(current); current = null
        releasePlayer(next); next = null
        relayOk = true
        retriedPlain = false
        lastPos = 0
        val uri = sourceUri ?: return
        val mp = newPlayer(uri, isNext = false) ?: run { onError?.invoke(); return }
        current = mp
        mp.setOnPreparedListener { prepared ->
            if (released || prepared !== current) return@setOnPreparedListener
            applyCropTransform(prepared)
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
            setSurface(surface)
            setVolume(0f, 0f)
            setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                    onFirstFrame?.invoke()
                    scheduleHideCover(120)
                }
                false
            }
            setOnErrorListener { _, _, _ ->
                if (!released) {
                    if (isNext) onNextError() else onCurrentError()
                }
                true
            }
            setOnCompletionListener { done -> onPlayerCompleted(done) }
        }
    }.getOrNull()

    /** Centre-crop the video to the view, like the old scaling mode did. */
    private fun applyCropTransform(mp: MediaPlayer) {
        val vw = runCatching { mp.videoWidth }.getOrDefault(0)
        val vh = runCatching { mp.videoHeight }.getOrDefault(0)
        val w = textureView.width
        val h = textureView.height
        if (vw <= 0 || vh <= 0 || w <= 0 || h <= 0) return
        val scale = maxOf(w.toFloat() / vw, h.toFloat() / vh)
        val dx = (w - vw * scale) / 2f
        val dy = (h - vh * scale) / 2f
        val matrix = Matrix()
        // TextureView stretches the buffer to the view; undo that, then crop.
        matrix.setScale(vw * scale / w, vh * scale / h)
        matrix.postTranslate(dx, dy)
        textureView.setTransform(matrix)
    }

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
    }

    private fun onCurrentError() {
        if (released) return
        if (!retriedPlain) {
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
                applyCropTransform(prepared)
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
        // Whatever happens next happens under the frozen frame.
        showCover()
        val nxt = next
        if (relayOk && nxt != null && done === current) {
            releasePlayer(done)
            current = nxt
            next = null
            lastPos = 0
            if (!wantPlaying) runCatching { nxt.pause() }
            onFirstFrame?.invoke()
            scheduleHideCover(300)
            prepareNext()
        } else {
            // Plain looping (or relay rejected by firmware): the decoder
            // rewinds under the cover; hide it once frames move again.
            scheduleHideCover(700)
        }
        startLoopWatch()
    }

    /**
     * Watches the position: freezes the live frame just before the loop
     * point, and notices the position wrapping to the new round.
     */
    private fun startLoopWatch() {
        stopLoopWatch()
        val r = object : Runnable {
            override fun run() {
                if (released) return
                val mp = current
                if (mp != null && wantPlaying) {
                    val dur = runCatching { mp.duration }.getOrDefault(0)
                    val pos = runCatching { mp.currentPosition }.getOrDefault(0)
                    if (dur > 0 && pos > 0) {
                        if (pos < lastPos - 1000) {
                            // Wrapped into the new round.
                            scheduleHideCover(200)
                        } else if (dur - pos <= 450 && !coverShown) {
                            showCover()
                        }
                        lastPos = pos
                    }
                }
                handler.postDelayed(this, 100)
            }
        }
        loopWatch = r
        handler.postDelayed(r, 100)
    }

    private fun stopLoopWatch() {
        loopWatch?.let { handler.removeCallbacks(it) }
        loopWatch = null
    }

    /** Freezes the frame on screen right now over the video. No fade. */
    private fun showCover() {
        if (coverShown) return
        val bmp: Bitmap? = runCatching {
            val w = textureView.width / 2
            val h = textureView.height / 2
            if (w > 0 && h > 0) textureView.getBitmap(w, h) else textureView.bitmap
        }.getOrNull()
        if (bmp != null) {
            cover.setImageBitmap(bmp)
            cover.visibility = VISIBLE
            coverShown = true
        }
    }

    private fun scheduleHideCover(delayMs: Long) {
        hideCover?.let { handler.removeCallbacks(it) }
        val r = Runnable { hideCoverNow() }
        hideCover = r
        handler.postDelayed(r, delayMs)
    }

    private fun hideCoverNow() {
        hideCover?.let { handler.removeCallbacks(it) }
        hideCover = null
        if (coverShown) {
            cover.visibility = GONE
            cover.setImageDrawable(null)
            coverShown = false
        }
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

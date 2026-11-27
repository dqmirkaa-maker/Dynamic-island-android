package com.example.dynamicisland

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.transition.TransitionManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

class IslandOverlayService : AccessibilityService() {

    private lateinit var windowManager: WindowManager
    private lateinit var islandBox: LinearLayout
    private lateinit var compactRow: LinearLayout
    private lateinit var expandedBox: LinearLayout

    private lateinit var miniArt: ImageView
    private lateinit var miniTitle: TextView
    private lateinit var fullTitle: TextView
    private lateinit var fullArtist: TextView
    private lateinit var lyricsView: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var btnPlayPause: TextView

    private var isExpanded = false
    private var isUserSeeking = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private val progressUpdater = object : Runnable {
        override fun run() {
            if (isExpanded && !isUserSeeking) {
                val track = MediaStateHolder.currentTrack
                if (track.durationMs > 0) {
                    seekBar.max = track.durationMs.toInt()
                    seekBar.progress = MediaStateHolder.getLivePositionMs().toInt()
                }
            }
            mainHandler.postDelayed(this, 500)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        buildIslandUi()

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(10)
        }

        windowManager.addView(islandBox, params)

        MediaStateHolder.onUpdate = { track ->
            mainHandler.post { updateUi(track) }
        }
        updateUi(MediaStateHolder.currentTrack)
        mainHandler.post(progressUpdater)
    }

    private fun buildIslandUi() {
        val bg = GradientDrawable().apply {
            setColor(Color.BLACK)
            cornerRadius = dp(28).toFloat()
        }

        islandBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener { toggleExpand(!isExpanded) }
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_OUTSIDE && isExpanded) {
                    toggleExpand(false)
                }
                false
            }
        }

        compactRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        miniArt = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                marginEnd = dp(8)
            }
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        miniTitle = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = dp(150)
        }
        compactRow.addView(miniArt)
        compactRow.addView(miniTitle)

        expandedBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(dp(300), LinearLayout.LayoutParams.WRAP_CONTENT)
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }

        fullTitle = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 16f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        fullArtist = TextView(this).apply {
            setTextColor(Color.LTGRAY)
            textSize = 13f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        lyricsView = TextView(this).apply {
            setTextColor(Color.parseColor("#A5B4FC"))
            textSize = 13f
            text = "♪ Текст песни подключим следующим шагом"
            setPadding(0, dp(8), 0, dp(8))
        }

        seekBar = SeekBar(this).apply {
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {}
                override fun onStartTrackingTouch(sb: SeekBar?) { isUserSeeking = true }
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    isUserSeeking = false
                    sb?.progress?.let { MediaStateHolder.seekTo(it.toLong()) }
                }
            })
        }

        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, 0)
        }

        val btnPrev = makeControlButton("⏮") { MediaStateHolder.previous() }
        btnPlayPause = makeControlButton("⏯") { MediaStateHolder.togglePlayPause() }
        val btnNext = makeControlButton("⏭") { MediaStateHolder.next() }

        controlsRow.addView(btnPrev)
        controlsRow.addView(btnPlayPause)
        controlsRow.addView(btnNext)

        expandedBox.addView(fullTitle)
        expandedBox.addView(fullArtist)
        expandedBox.addView(lyricsView)
        expandedBox.addView(seekBar)
        expandedBox.addView(controlsRow)

        islandBox.addView(compactRow)
        islandBox.addView(expandedBox)
    }

    private fun makeControlButton(symbol: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = symbol
            textSize = 24f
            setTextColor(Color.WHITE)
            setPadding(dp(20), dp(4), dp(20), dp(4))
            setOnClickListener { onClick() }
        }
    }

    private fun toggleExpand(expand: Boolean) {
        isExpanded = expand
        TransitionManager.beginDelayedTransition(islandBox)
        compactRow.visibility = if (expand) View.GONE else View.VISIBLE
        expandedBox.visibility = if (expand) View.VISIBLE else View.GONE
    }

    private fun updateUi(track: TrackInfo) {
        miniTitle.text = track.title
        fullTitle.text = track.title
        fullArtist.text = track.artist.ifEmpty { "Неизвестный исполнитель" }
        btnPlayPause.text = if (track.isPlaying) "⏸" else "▶"

        if (track.albumArt != null) {
            miniArt.setImageBitmap(track.albumArt)
            miniArt.visibility = View.VISIBLE
        } else {
            miniArt.visibility = View.GONE
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        mainHandler.removeCallbacks(progressUpdater)
        MediaStateHolder.onUpdate = null
        windowManager.removeView(islandBox)
        super.onDestroy()
    }
}

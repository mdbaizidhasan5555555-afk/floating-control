package com.baizid.floatingcontrol

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.Toast
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class OverlayService : Service() {
    private lateinit var wm: WindowManager
    private var iconView: IconView? = null
    private var panelView: LinearLayout? = null
    private var drawView: DrawView? = null
    private var penOn = false
    private var expanded = false
    private lateinit var iconParams: WindowManager.LayoutParams
    private lateinit var panelParams: WindowManager.LayoutParams
    private val repeatHandler = Handler(Looper.getMainLooper())

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun overlayParams(w: Int, h: Int) = WindowManager.LayoutParams(
        w, h,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = Gravity.TOP or Gravity.START }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        iconParams = overlayParams(dp(42), dp(42)).apply { x = 0; y = dp(220) }
        panelParams = overlayParams(dp(46), WindowManager.LayoutParams.WRAP_CONTENT)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(1, buildNotification())
            }
            showIcon()
            running = true
            Toast.makeText(this, "Floating icon started", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            running = false
            Toast.makeText(this, "Start failed: " + e.message, Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        // Refresh pen settings if changed in the app while running.
        drawView?.let {
            it.strokeWidthPx = Prefs.strokeWidth(this)
            it.penColor = Prefs.penColor(this)
        }
        return START_STICKY
    }

    private fun buildNotification(): Notification {
        val channelId = "floating_control"
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(channelId, "Floating Control", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Floating Control")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    private fun showIcon() {
        if (iconView != null) return
        val icon = IconView(this)
        iconView = icon
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        icon.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    startX = iconParams.x; startY = iconParams.y; moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - downX).toInt(); val dy = (e.rawY - downY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    if (moved) {
                        val sw = resources.displayMetrics.widthPixels
                        val sh = resources.displayMetrics.heightPixels
                        iconParams.x = (startX + dx).coerceIn(0, sw - dp(42))
                        iconParams.y = (startY + dy).coerceIn(0, sh - dp(42))
                        wm.updateViewLayout(icon, iconParams)
                        if (expanded) positionPanel()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel()
                    true
                }
                else -> false
            }
        }
        wm.addView(icon, iconParams)
    }

    private fun panelButton(kind: PanelButtonView.Kind, sizeDp: Int = 34, action: () -> Unit): PanelButtonView {
        return PanelButtonView(this, kind).apply {
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply {
                topMargin = dp(3); bottomMargin = dp(3)
                gravity = Gravity.CENTER_HORIZONTAL
            }
            setOnClickListener { action() }
        }
    }

    private fun volumeButton(kind: PanelButtonView.Kind, direction: Int): PanelButtonView {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        fun step() = audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI
        )
        return PanelButtonView(this, kind).apply {
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                topMargin = dp(3); bottomMargin = dp(3)
                gravity = Gravity.CENTER_HORIZONTAL
            }
            var repeater: Runnable? = null
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.alpha = 0.75f; v.scaleX = 0.94f; v.scaleY = 0.94f
                        step() // single click = one step
                        val r = object : Runnable {
                            override fun run() {
                                step() // hold = keeps stepping
                                repeatHandler.postDelayed(this, 120)
                            }
                        }
                        repeater = r
                        repeatHandler.postDelayed(r, 420)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.alpha = 1f; v.scaleX = 1f; v.scaleY = 1f
                        repeater?.let { repeatHandler.removeCallbacks(it) }
                        repeater = null
                        true
                    }
                    else -> false
                }
            }
        }
    }

    private fun togglePanel() {
        if (expanded) hidePanel() else showPanel()
    }

    private fun showPanel() {
        if (panelView != null) { expanded = true; positionPanel(); return }
        // Small vertical white pill like Boss's screenshot, icon-only round
        // buttons (no text, no plus, no close): volume up/down arcs, Pen (red), erase.
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(23).toFloat()
                colors = intArrayOf(Color.WHITE, 0xFFF1F4F6.toInt())
                orientation = GradientDrawable.Orientation.TOP_BOTTOM
                setStroke(dp(1), 0x1F063B2A)
            }
            elevation = dp(8).toFloat()
        }
        panel.addView(volumeButton(PanelButtonView.Kind.VOL_UP, AudioManager.ADJUST_RAISE))
        panel.addView(volumeButton(PanelButtonView.Kind.VOL_DOWN, AudioManager.ADJUST_LOWER))
        panel.addView(panelButton(PanelButtonView.Kind.PEN) { togglePen() })
        panel.addView(panelButton(PanelButtonView.Kind.ERASE, sizeDp = 28) { drawView?.clearAll() })
        panelView = panel
        expanded = true
        positionPanel()
        wm.addView(panel, panelParams)
    }

    private fun positionPanel() {
        val panel = panelView ?: return
        val sw = resources.displayMetrics.widthPixels
        val sh = resources.displayMetrics.heightPixels
        // Panel sits beside the icon; flips side near the right edge, clamps at top.
        panelParams.x = if (iconParams.x > sw / 2) iconParams.x - dp(48) else iconParams.x + dp(44)
        panelParams.x = panelParams.x.coerceIn(0, sw - dp(46))
        panelParams.y = iconParams.y.coerceIn(0, sh - dp(190))
        if (panel.parent != null) wm.updateViewLayout(panel, panelParams)
    }

    private fun hidePanel() {
        repeatHandler.removeCallbacksAndMessages(null)
        panelView?.let { if (it.parent != null) wm.removeView(it) }
        panelView = null
        expanded = false
    }

    private fun togglePen() {
        penOn = !penOn
        if (penOn) {
            val dv = DrawView(this)
            drawView = dv
            val p = overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            )
            wm.addView(dv, p)
            // Keep icon and panel above the drawing layer.
            iconView?.let { wm.removeView(it); wm.addView(it, iconParams) }
            panelView?.let { wm.removeView(it); wm.addView(it, panelParams) }
        } else {
            drawView?.let { if (it.parent != null) wm.removeView(it) }
            drawView = null
        }
    }

    override fun onDestroy() {
        repeatHandler.removeCallbacksAndMessages(null)
        running = false
        hidePanel()
        drawView?.let { if (it.parent != null) wm.removeView(it) }
        iconView?.let { if (it.parent != null) wm.removeView(it) }
        drawView = null; iconView = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.baizid.floatingcontrol.STOP"
        @Volatile var running = false
    }
}

/** Speaker + pen floating icon, no background: just the symbol, transparent around it. */
class IconView(context: Context) : View(context) {
    // Dark symbol like Boss's screenshot; thin white edge only so it stays
    // visible on dark screens - no circle/background behind it.
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1A1A1A.toInt() }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1A1A1A.toInt(); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }

    private val ringMain = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND
    }
    private val ringEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF063B2A.toInt(); style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        // Wavy flower-like (scalloped) ring around the icon; transparent inside.
        val cx = w / 2f; val cy = h / 2f
        val baseR = w * 0.40f; val wave = w * 0.045f
        val ring = Path()
        for (i in 0..144) {
            val a = i / 144.0 * 2.0 * Math.PI
            val r = baseR + wave * sin(a * 12.0).toFloat()
            val x = cx + r * cos(a).toFloat(); val y = cy + r * sin(a).toFloat()
            if (i == 0) ring.moveTo(x, y) else ring.lineTo(x, y)
        }
        ring.close()
        ringEdge.strokeWidth = w * 0.085f
        canvas.drawPath(ring, ringEdge)
        ringMain.strokeWidth = w * 0.055f
        canvas.drawPath(ring, ringMain)
        // Speaker + pen symbol, centred inside the ring.
        canvas.save()
        canvas.translate(w * 0.20f, h * 0.20f)
        canvas.scale(0.60f, 0.60f)
        edge.strokeWidth = w * 0.045f
        // Speaker
        val speaker = Path().apply {
            moveTo(w * 0.10f, h * 0.40f)
            lineTo(w * 0.26f, h * 0.40f)
            lineTo(w * 0.48f, h * 0.20f)
            lineTo(w * 0.48f, h * 0.80f)
            lineTo(w * 0.26f, h * 0.60f)
            lineTo(w * 0.10f, h * 0.60f)
            close()
        }
        canvas.drawPath(speaker, edge)
        canvas.drawPath(speaker, fill)
        arc.strokeWidth = w * 0.09f
        canvas.drawArc(w * 0.42f, h * 0.28f, w * 0.78f, h * 0.72f, -55f, 110f, false, arc)
        // Pen, bottom-right
        val pen = Path().apply {
            moveTo(w * 0.60f, h * 0.82f)
            lineTo(w * 0.84f, h * 0.58f)
            lineTo(w * 0.94f, h * 0.68f)
            lineTo(w * 0.70f, h * 0.92f)
            lineTo(w * 0.54f, h * 0.96f)
            close()
        }
        canvas.drawPath(pen, edge)
        canvas.drawPath(pen, fill)
        canvas.restore()
    }
}

/** Small round icon-only panel button, drawn like Boss's screenshot. */
class PanelButtonView(context: Context, private val kind: Kind) : View(context) {
    enum class Kind { VOL_UP, VOL_DOWN, PEN, ERASE }

    private val circle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (kind == Kind.PEN) 0xFFE8112D.toInt() else Color.WHITE
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFD8DDE3.toInt(); style = Paint.Style.STROKE
    }
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (kind == Kind.PEN) Color.WHITE else 0xFF333A42.toInt()
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val glyphFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (kind == Kind.PEN) Color.WHITE else 0xFF333A42.toInt()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        val r = minOf(w, h) / 2f - 1f
        canvas.drawCircle(w / 2f, h / 2f, r, circle)
        if (kind != Kind.PEN) {
            ring.strokeWidth = w * 0.03f
            canvas.drawCircle(w / 2f, h / 2f, r, ring)
        }
        glyph.strokeWidth = w * 0.07f
        when (kind) {
            Kind.VOL_UP, Kind.VOL_DOWN -> {
                val speaker = Path().apply {
                    moveTo(w * 0.24f, h * 0.42f)
                    lineTo(w * 0.38f, h * 0.42f)
                    lineTo(w * 0.56f, h * 0.26f)
                    lineTo(w * 0.56f, h * 0.74f)
                    lineTo(w * 0.38f, h * 0.58f)
                    lineTo(w * 0.24f, h * 0.58f)
                    close()
                }
                canvas.drawPath(speaker, glyphFill)
                // No plus sign: up = two sound arcs, down = one small arc.
                canvas.drawArc(w * 0.50f, h * 0.38f, w * 0.72f, h * 0.62f, -55f, 110f, false, glyph)
                if (kind == Kind.VOL_UP) {
                    canvas.drawArc(w * 0.46f, h * 0.26f, w * 0.90f, h * 0.74f, -55f, 110f, false, glyph)
                }
            }
            Kind.PEN -> {
                val pen = Path().apply {
                    moveTo(w * 0.34f, h * 0.66f)
                    lineTo(w * 0.62f, h * 0.28f)
                    lineTo(w * 0.72f, h * 0.38f)
                    lineTo(w * 0.44f, h * 0.76f)
                    lineTo(w * 0.28f, h * 0.80f)
                    close()
                }
                canvas.drawPath(pen, glyphFill)
            }
            Kind.ERASE -> {
                val box = Path().apply {
                    moveTo(w * 0.22f, h * 0.50f)
                    lineTo(w * 0.42f, h * 0.32f)
                    lineTo(w * 0.80f, h * 0.32f)
                    lineTo(w * 0.80f, h * 0.68f)
                    lineTo(w * 0.42f, h * 0.68f)
                    close()
                }
                canvas.drawPath(box, glyph)
                canvas.drawLine(w * 0.52f, h * 0.50f, w * 0.70f, h * 0.50f, glyph)
            }
        }
    }
}

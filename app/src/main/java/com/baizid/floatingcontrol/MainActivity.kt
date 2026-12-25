package com.baizid.floatingcontrol

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var startBtn: Button
    private lateinit var statusText: TextView
    private lateinit var preview: PreviewView
    private var running = false

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(36), dp(24), dp(24))
            setBackgroundColor(Color.WHITE)
        }

        val icon = IconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(84), dp(84)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }
        root.addView(icon)

        root.addView(TextView(this).apply {
            text = "Floating Control"
            textSize = 24f
            setTextColor(0xFF063B2A.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(4))
        })
        root.addView(TextView(this).apply {
            text = "Volume + Pen"
            textSize = 14f
            setTextColor(0xFF666666.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(24))
        })

        startBtn = Button(this).apply {
            textSize = 17f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = dp(28).toFloat()
                setColor(0xFF063B2A.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56)
            )
            setOnClickListener { onStartStop() }
        }
        root.addView(startBtn)
        statusText = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFF666666.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }
        root.addView(statusText)

        root.addView(TextView(this).apply {
            text = "Pen size"
            textSize = 16f
            setTextColor(0xFF063B2A.toInt())
            setPadding(0, dp(32), 0, dp(6))
        })

        preview = PreviewView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(72)
            )
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(0xFFF2F5F3.toInt())
            }
            strokeWidthPx = Prefs.strokeWidth(this@MainActivity)
            penColor = Prefs.penColor(this@MainActivity)
        }
        root.addView(preview)

        val seek = SeekBar(this).apply {
            max = 38
            progress = (Prefs.strokeWidth(this@MainActivity) - 2f).toInt().coerceIn(0, 38)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
            ).apply { topMargin = dp(8) }
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val w = (p + 2).toFloat()
                    preview.strokeWidthPx = w
                    preview.invalidate()
                    Prefs.setStrokeWidth(this@MainActivity, w)
                    refreshService()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        root.addView(seek)

        // Pen colours
        val colors = listOf(
            0xFFFF2D40.toInt(), 0xFF063B2A.toInt(), 0xFF1565C0.toInt(),
            0xFFFFC928.toInt(), 0xFF000000.toInt()
        )
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, 0)
        }
        for (c in colors) {
            row.addView(View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(c)
                    setStroke(dp(2), 0xFFDDDDDD.toInt())
                }
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                    leftMargin = dp(8); rightMargin = dp(8)
                }
                setOnClickListener {
                    preview.penColor = c
                    preview.invalidate()
                    Prefs.setPenColor(this@MainActivity, c)
                    refreshService()
                }
            })
        }
        root.addView(row)

        setContentView(root)
        updateButton()
    }

    override fun onResume() {
        super.onResume()
        updateButton()
    }

    private fun updateButton() {
        running = OverlayService.running
        startBtn.text = when {
            !Settings.canDrawOverlays(this) -> "Allow floating icon"
            running -> "Stop"
            else -> "Start"
        }
        if (::statusText.isInitialized) {
            statusText.text = when {
                !Settings.canDrawOverlays(this) -> "Tap the button and allow display over other apps"
                running -> "Floating icon is on"
                else -> "Tap Start to show the floating icon"
            }
        }
    }

    private fun onStartStop() {
        try {
            if (!Settings.canDrawOverlays(this)) {
                statusText.text = "Allow display over other apps, then come back"
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                } catch (e: Exception) {
                    try {
                        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                    } catch (e2: Exception) {
                        Toast.makeText(this, "Settings open failed: " + e2.message, Toast.LENGTH_LONG).show()
                    }
                }
                return
            }
            if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            }
            if (OverlayService.running) {
                stopService(Intent(this, OverlayService::class.java))
                Toast.makeText(this, "Floating icon stopped", Toast.LENGTH_SHORT).show()
            } else {
                val i = Intent(this, OverlayService::class.java)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
                statusText.text = "Starting..."
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Start failed: " + e.message, Toast.LENGTH_LONG).show()
            statusText.text = "Start failed: " + e.message
        }
        startBtn.postDelayed({ updateButton() }, 600)
    }

    private fun refreshService() {
        if (running) {
            val i = Intent(this, OverlayService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        }
    }
}

/** Live preview of the pen stroke size and colour. */
class PreviewView(context: android.content.Context) : View(context) {
    var strokeWidthPx: Float = 10f
    var penColor: Int = 0xFFFF2D40.toInt()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        paint.color = penColor
        paint.strokeWidth = strokeWidthPx
        val y = height / 2f
        canvas.drawLine(width * 0.12f, y, width * 0.88f, y, paint)
    }
}

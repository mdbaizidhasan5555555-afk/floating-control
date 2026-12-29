package com.baizid.floatingcontrol

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var startBtn: Button
    private lateinit var statusText: TextView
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
            setPadding(dp(20), dp(32), dp(20), dp(24))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFFF7FAF8.toInt(), 0xFFEAF1EE.toInt())
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(24), dp(20), dp(20))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat(); setColor(Color.WHITE)
                setStroke(dp(1), 0x14063B2A)
            }
            elevation = dp(3).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(16) }
        }
        root.addView(header)
        val icon = IconView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(88), dp(88)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }
        header.addView(icon)

        header.addView(TextView(this).apply {
            text = "Floating Control"
            textSize = 26f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = 0.01f
            setTextColor(0xFF063B2A.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(4))
        })
        header.addView(TextView(this).apply {
            text = "Volume + Pen"
            textSize = 14f
            setTextColor(0xFF666666.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 0)
        })

        startBtn = Button(this).apply {
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            letterSpacing = 0.08f
            setTextColor(Color.WHITE)
            elevation = dp(4).toFloat()
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF0A5C40.toInt(), 0xFF063B2A.toInt())
            ).apply { cornerRadius = dp(28).toFloat() }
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

}


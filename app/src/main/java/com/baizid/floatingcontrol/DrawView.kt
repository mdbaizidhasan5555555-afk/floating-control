package com.baizid.floatingcontrol

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View

class DrawView(context: Context) : View(context) {
    private data class Stroke(val path: Path, val paint: Paint)
    private val strokes = mutableListOf<Stroke>()
    private var current: Stroke? = null
    var strokeWidthPx: Float = Prefs.strokeWidth(context)
    var penColor: Int = Prefs.penColor(context)

    init { setBackgroundColor(0x00000000) }

    fun clearAll() { strokes.clear(); current = null; invalidate() }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = penColor
                    style = Paint.Style.STROKE
                    strokeWidth = strokeWidthPx
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                val path = Path().apply { moveTo(event.x, event.y); lineTo(event.x + 0.1f, event.y + 0.1f) }
                current = Stroke(path, p).also { strokes.add(it) }
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                current?.path?.lineTo(event.x, event.y)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> current = null
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (s in strokes) canvas.drawPath(s.path, s.paint)
    }
}

package com.baizid.floatingcontrol

import android.content.Context

object Prefs {
    private const val NAME = "floating_control"
    fun strokeWidth(c: Context): Float =
        c.getSharedPreferences(NAME, Context.MODE_PRIVATE).getFloat("stroke", 10f)
    fun setStrokeWidth(c: Context, v: Float) {
        c.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putFloat("stroke", v).apply()
    }
    fun penColor(c: Context): Int =
        c.getSharedPreferences(NAME, Context.MODE_PRIVATE).getInt("color", 0xFFFF2D40.toInt())
    fun setPenColor(c: Context, v: Int) {
        c.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit().putInt("color", v).apply()
    }
}

package com.mrgamer.app

import android.content.Context
import android.content.SharedPreferences

/**
 * Device-level clock offset.
 * Both devices must display the exact same elapsed/remaining time for every session.
 */
object ClockSync {
    private const val STORAGE_KEY = "cyber_clock_offset"

    var offsetMs: Long = 0L
        private set

    fun load(context: Context) {
        val prefs = context.getSharedPreferences("clock_prefs", Context.MODE_PRIVATE)
        offsetMs = prefs.getLong(STORAGE_KEY, 0L)
    }

    fun setOffset(context: Context, offset: Long) {
        offsetMs = offset
        val prefs = context.getSharedPreferences("clock_prefs", Context.MODE_PRIVATE)
        prefs.edit().putLong(STORAGE_KEY, offset).apply()
    }
}

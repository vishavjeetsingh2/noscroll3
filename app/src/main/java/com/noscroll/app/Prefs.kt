package com.noscroll.app

import android.content.Context

object Prefs {
    private const val FILE = "noscroll_prefs"

    const val ENABLED = "enabled"
    const val BLOCK_FEED_REELS = "block_feed_reels"
    const val ONE_REEL_ONLY = "one_reel_only"
    const val BLOCK_EXPLORE = "block_explore"

    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun get(c: Context, key: String): Boolean = sp(c).getBoolean(key, true)
    fun set(c: Context, key: String, value: Boolean) = sp(c).edit().putBoolean(key, value).apply()
}

object Prefs {
    private const val FILE = "noscroll_prefs"

    const val ENABLED = "enabled"
    const val BLOCK_FEED_REELS = "block_feed_reels"
    const val ONE_REEL_ONLY = "one_reel_only"
    const val BLOCK_EXPLORE = "block_explore"

    private fun sp(c: android.content.Context) =
        c.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE)

    fun get(c: android.content.Context, key: String): Boolean = sp(c).getBoolean(key, true)
    fun set(c: android.content.Context, key: String, value: Boolean) =
        sp(c).edit().putBoolean(key, value).apply()
}

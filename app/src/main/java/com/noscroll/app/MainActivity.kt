package com.noscroll.app

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var setupButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = (20 * resources.displayMetrics.density).toInt()
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }

        col.addView(TextView(this).apply {
            text = "NoScroll"
            textSize = 32f
            setTypeface(null, Typeface.BOLD)
        })
        col.addView(TextView(this).apply {
            text = "Instagram without the doomscroll.\n\n" +
                "Still works: DMs, chats, replies, stories, and reels friends send you.\n" +
                "Blocked: the Reels tab, endless swiping, and the Explore feed."
            textSize = 15f
            setPadding(0, pad / 2, 0, pad)
        })

        status = TextView(this).apply {
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, pad / 2)
        }
        col.addView(status)

        setupButton = Button(this).apply {
            text = "Turn on in Accessibility settings"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        col.addView(setupButton)

        col.addView(TextView(this).apply {
            text = "Settings"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, pad, 0, pad / 2)
        })

        addSwitch(col, Prefs.ENABLED, "Blocking on", "Master switch")
        addSwitch(col, Prefs.BLOCK_FEED_REELS, "Block reels outside DMs",
            "Reels tapped from the home feed or profiles get closed too")
        addSwitch(col, Prefs.ONE_REEL_ONLY, "DM reels: no swiping",
            "Watch the reel you were sent; swiping to the next one sends you back to the chat")
        addSwitch(col, Prefs.BLOCK_EXPLORE, "Block Explore feed",
            "You can still search for people, but you can't scroll the Explore grid")

        setContentView(ScrollView(this).apply { addView(col) })
    }

    override fun onResume() {
        super.onResume()
        val on = isServiceEnabled()
        status.text = if (on) "Active: reels are blocked" else "Not active yet"
        status.setTextColor(if (on) Color.parseColor("#1B873F") else Color.parseColor("#C62828"))
        setupButton.text = if (on) "Accessibility settings" else "Turn on in Accessibility settings"
    }

    private fun addSwitch(parent: LinearLayout, key: String, title: String, sub: String) {
        parent.addView(Switch(this).apply {
            text = title
            textSize = 16f
            isChecked = Prefs.get(this@MainActivity, key)
            setOnCheckedChangeListener { _, checked -> Prefs.set(this@MainActivity, key, checked) }
        })
        parent.addView(TextView(this).apply {
            text = sub
            textSize = 13f
            setTextColor(Color.GRAY)
            setPadding(0, 0, 0, (14 * resources.displayMetrics.density).toInt())
        })
    }

    private fun isServiceEnabled(): Boolean {
        val me = ComponentName(this, ReelBlockerService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { it.equals(me, ignoreCase = true) }
    }
}

package com.noscroll.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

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

class ReelBlockerService : AccessibilityService() {

    private enum class Screen { REELS_TAB, REEL_VIEWER, DM, EXPLORE, HOME_OR_PROFILE, OTHER }

    private companion object {
        const val IG = "com.instagram.android"
        const val P = "$IG:id/"

        val REELS_TAB_IDS = listOf("${P}clips_tab")
        val FEED_TAB_IDS = listOf("${P}feed_tab")
        val PROFILE_TAB_IDS = listOf("${P}profile_tab")
        val SEARCH_TAB_IDS = listOf("${P}search_tab")
        val DIRECT_TAB_IDS = listOf("${P}direct_tab")

        val REEL_VIEWER_IDS = listOf(
            "${P}clips_viewer_view_pager",
            "${P}clips_viewer_container",
            "${P}clips_video_container",
            "${P}clips_item_overlay_component",
        )

        val DM_IDS = listOf(
            "${P}row_thread_composer_edittext",
            "${P}thread_title",
            "${P}inbox_refreshable_thread_list_recyclerview",
            "${P}direct_inbox_container",
        )

        val SEARCH_BOX_IDS = listOf("${P}action_bar_search_edit_text")

        const val CONTENT_SCAN_THROTTLE_MS = 250L
        const val VIEWER_GRACE_MS = 1500L
        const val KICK_COOLDOWN_MS = 1000L
    }

    private var cameFromDm = false
    private var inViewer = false
    private var viewerEnteredAt = 0L
    private var lastKickAt = 0L
    private var lastScanAt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        if (event.packageName?.toString() != IG) return
        if (!Prefs.get(this, Prefs.ENABLED)) return

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED && isReelsTabClick(event)) {
            cameFromDm = false
        }

        val now = SystemClock.uptimeMillis()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            now - lastScanAt < CONTENT_SCAN_THROTTLE_MS
        ) return
        lastScanAt = now

        val root = rootInActiveWindow ?: return
        val isScroll = event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED

        when (detectScreen(root)) {
            Screen.REELS_TAB -> {
                inViewer = false
                kick(root, goHome = true, msg = "Reels feed blocked. Go do something better!")
            }
            Screen.REEL_VIEWER -> {
                if (!inViewer) {
                    inViewer = true
                    viewerEnteredAt = now
                }
                if (!cameFromDm) {
                    if (Prefs.get(this, Prefs.BLOCK_FEED_REELS)) {
                        kick(root, goHome = false, msg = "Only reels sent in DMs are allowed")
                    }
                } else if (isScroll &&
                    Prefs.get(this, Prefs.ONE_REEL_ONLY) &&
                    now - viewerEnteredAt > VIEWER_GRACE_MS &&
                    isPagerScroll(event)
                ) {
                    kick(root, goHome = false, msg = "That's the reel you were sent. Back to chat!")
                }
            }
            Screen.DM -> {
                cameFromDm = true
                inViewer = false
            }
            Screen.EXPLORE -> {
                cameFromDm = false
                inViewer = false
                if (isScroll && Prefs.get(this, Prefs.BLOCK_EXPLORE) && searchBoxEmpty(root)) {
                    kick(root, goHome = true, msg = "Explore blocked. Search for people instead.")
                }
            }
            Screen.HOME_OR_PROFILE -> {
                cameFromDm = false
                inViewer = false
            }
            Screen.OTHER -> Unit
        }
    }

    override fun onInterrupt() = Unit

    private fun detectScreen(root: AccessibilityNodeInfo): Screen {
        val reelsSelected = isTabSelected(root, REELS_TAB_IDS, "Reels")
        val viewerShowing = hasAny(root, REEL_VIEWER_IDS)

        if (reelsSelected && !cameFromDm) return Screen.REELS_TAB
        if (viewerShowing || reelsSelected) return Screen.REEL_VIEWER
        if (hasAny(root, DM_IDS) || isTabSelected(root, DIRECT_TAB_IDS, null)) return Screen.DM
        if (isTabSelected(root, SEARCH_TAB_IDS, null)) return Screen.EXPLORE
        if (isTabSelected(root, FEED_TAB_IDS, null) || isTabSelected(root, PROFILE_TAB_IDS, null)) {
            return Screen.HOME_OR_PROFILE
        }
        return Screen.OTHER
    }

    private fun hasAny(root: AccessibilityNodeInfo, ids: List<String>): Boolean =
        ids.any { id -> root.findAccessibilityNodeInfosByViewId(id).any { it.isVisibleToUser } }

    private fun isTabSelected(root: AccessibilityNodeInfo, ids: List<String>, label: String?): Boolean {
        for (id in ids) {
            for (node in root.findAccessibilityNodeInfosByViewId(id)) {
                if (node.isSelected || node.parent?.isSelected == true) return true
            }
        }
        if (label != null) {
            for (node in root.findAccessibilityNodeInfosByText(label)) {
                val desc = node.contentDescription?.toString() ?: continue
                if (desc.equals(label, ignoreCase = true) && node.isSelected) return true
            }
        }
        return false
    }

    private fun isReelsTabClick(event: AccessibilityEvent): Boolean {
        val id = event.source?.viewIdResourceName
        if (id != null && id in REELS_TAB_IDS) return true
        return event.contentDescription?.toString().equals("Reels", ignoreCase = true)
    }

    private fun isPagerScroll(event: AccessibilityEvent): Boolean {
        val cls = event.className?.toString() ?: ""
        val id = event.source?.viewIdResourceName
        return cls.contains("ViewPager") || (id != null && id in REEL_VIEWER_IDS)
    }

    private fun searchBoxEmpty(root: AccessibilityNodeInfo): Boolean {
        for (id in SEARCH_BOX_IDS) {
            for (node in root.findAccessibilityNodeInfosByViewId(id)) {
                val text = node.text?.toString().orEmpty()
                val hint = node.hintText?.toString().orEmpty()
                if (text.isNotBlank() && text != hint) return false
            }
        }
        return true
    }

    private fun kick(root: AccessibilityNodeInfo, goHome: Boolean, msg: String) {
        val now = SystemClock.uptimeMillis()
        if (now - lastKickAt < KICK_COOLDOWN_MS) return
        lastKickAt = now

        var done = false
        if (goHome) {
            for (id in FEED_TAB_IDS) {
                val tab = root.findAccessibilityNodeInfosByViewId(id).firstOrNull() ?: continue
                done = clickNodeOrParent(tab)
                if (done) break
            }
        }
        if (!done) performGlobalAction(GLOBAL_ACTION_BACK)

        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        repeat(3) {
            val cur = n ?: return false
            if (cur.isClickable) return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            n = cur.parent
        }
        return false
    }
}

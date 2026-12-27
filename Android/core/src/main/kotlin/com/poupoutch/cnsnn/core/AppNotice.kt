package com.poupoutch.cnsnn.core

import kotlinx.serialization.Serializable

/**
 * 1.7.2 (Yasin 20-21 Dec 2026): what CNSNN says to the player at launch, written by Yasin from the Firebase console
 * in one document, `meta/app`, read at most every 6 hours. Same as iOS's Core/AppNotice.swift (see there for the
 * document's fields). A soft update is offered once per new version; a message once per id; a forced update stays.
 */
@Serializable
data class AppConfig(val latest: String? = null, val minimum: String? = null, val message: AppMessage? = null)

@Serializable
data class AppMessage(
    val id: String,
    val title: String,
    val text: String,
    val signature: String? = null,
    val button: String? = null,
    val platform: String? = null,
    val below: String? = null,
    val uids: List<String>? = null,
    val until: String? = null,
)

sealed interface AppNotice {
    /** The installed version is below `minimum`: a full screen, no way around it. */
    data object Forced : AppNotice
    /** A newer version is in the store, not offered yet on this phone. */
    data class Update(val latest: String) : AppNotice
    /** Yasin's message, not shown yet on this phone. */
    data class Message(val message: AppMessage) : AppNotice
    /** 1.7.2 (Yasin 25 Dec 2026, variant B of notes/nouveautes-maj): once, to a player who played before this
     *  version, what is new further down the home page and already open for them. */
    data class WhatsNew(val duel: Boolean, val grids: Boolean) : AppNotice

    companion object {
        /** The news to show to a player who played before 1.7.2: only what is open for them, nothing if neither is. */
        fun news(duelOpen: Boolean, gridsOpen: Boolean): AppNotice? = if (duelOpen || gridsOpen) WhatsNew(duelOpen, gridsOpen) else null

        /** -1, 0 or 1: "1.7.10" is after "1.7.9"; missing parts count as 0 ("1.8" == "1.8.0"). */
        fun compare(a: String, b: String): Int {
            val x = a.split('.').map { it.trim().toIntOrNull() ?: 0 }
            val y = b.split('.').map { it.trim().toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(x.size, y.size)) {
                val l = x.getOrElse(i) { 0 }; val r = y.getOrElse(i) { 0 }
                if (l != r) return if (l < r) -1 else 1
            }
            return 0
        }

        /** What to show now, if anything. `platform` is "ios" or "android"; `today` is yyyy-MM-dd; `whatsNew` the news
         *  still to show on this phone (needs no `meta/app`), after a message, before an update. */
        fun next(config: AppConfig?, version: String, platform: String, uid: String?, today: String,
                 updateSeen: String?, messagesSeen: Set<String>, whatsNew: AppNotice? = null): AppNotice? {
            if (config == null || version.isEmpty()) return whatsNew
            val minimum = config.minimum?.trim().orEmpty()
            if (minimum.isNotEmpty() && compare(version, minimum) < 0) return Forced
            val message = config.message
            if (message != null && shows(message, version, platform, uid, today) && message.id !in messagesSeen) return Message(message)
            if (whatsNew != null) return whatsNew
            val latest = config.latest?.trim().orEmpty()
            if (latest.isNotEmpty() && compare(version, latest) < 0 && updateSeen != latest) return Update(latest)
            return null
        }

        fun shows(m: AppMessage, version: String, platform: String, uid: String?, today: String): Boolean {
            if (m.id.isBlank() || (m.title.isBlank() && m.text.isBlank())) return false
            val p = m.platform?.trim()?.lowercase().orEmpty()
            if (p.isNotEmpty() && p != platform) return false
            val below = m.below?.trim().orEmpty()
            if (below.isNotEmpty() && compare(version, below) >= 0) return false
            if (!m.uids.isNullOrEmpty() && (uid == null || uid !in m.uids)) return false
            val until = m.until?.trim().orEmpty()
            if (until.isNotEmpty() && today > until) return false
            return true
        }
    }
}

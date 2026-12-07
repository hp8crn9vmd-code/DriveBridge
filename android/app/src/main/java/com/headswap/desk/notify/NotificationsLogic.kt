// Adapted from YegorkaPomidorka/headswap, revision 8ab72c8, GPL-3.0.
package com.headswap.desk.notify

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Phone notification for the head unit screen, without Android types or images (avatars and icons are held by [NotifItem]).
 * Logs contain only package and count: text and senders are private user data.
 */
data class NotifEntry(
    val key: String,
    val pkg: String,
    /** Who: sender, chat name or title. */
    val who: String,
    val text: String,
    val postTime: Long,
    /** Channel importance (NotificationManager.IMPORTANCE_*). */
    val importance: Int,
)

/** Fields needed by the filter from StatusBarNotification; platform fields and flags are parsed in the listener. */
data class NotifRaw(
    val pkg: String,
    val flags: Int,
    val clearable: Boolean,
    /** Notification.EXTRA_TEMPLATE. */
    val template: String?,
    val category: String?,
    val title: String,
    val text: String,
)

object NotificationsLogic {
    // Notification.FLAG_*
    const val FLAG_ONGOING = 0x2
    const val FLAG_NO_CLEAR = 0x20
    const val FLAG_GROUP_SUMMARY = 0x200
    /** NotificationManager.IMPORTANCE_DEFAULT: notifications become audible at this level, so a preview tab is useful. */
    const val IMPORTANCE_DEFAULT = 3
    const val CATEGORY_CALL = "call"
    private val MEDIA_TEMPLATES = setOf(
        "android.app.Notification\$MediaStyle",
        "android.app.Notification\$DecoratedMediaCustomViewStyle",
    )

    /** List is bounded: each entry has its own images. */
    const val MAX_ITEMS = 50
    private const val BASE_MS = 4000L
    private const val PER_CHUNK_MS = 1000L
    private const val CHUNK = 40
    private const val MAX_MS = 10_000L

    /** Whether to list a notification: skip ongoing, non-dismissible, group summaries, media players, calls, own and empty notifications. */
    fun accept(n: NotifRaw, ownPackage: String): Boolean {
        if (n.pkg == ownPackage) return false
        if (n.flags and (FLAG_ONGOING or FLAG_NO_CLEAR or FLAG_GROUP_SUMMARY) != 0) return false
        if (!n.clearable) return false
        if (n.template in MEDIA_TEMPLATES) return false
        if (n.category == CATEGORY_CALL) return false
        return n.title.isNotBlank() || n.text.isNotBlank()
    }

    /**
     * Row contents: [who] is the sender, [text] is the subject. MessagingStyle: direct chat uses sender and message,
     * group chat uses chat name and sender: message. Regular notifications use title and text (if text is missing, use
     * title as text and application name as sender).
     */
    fun compose(
        appLabel: String, title: String, text: String,
        messagingText: String?, messagingSender: String?, conversationTitle: String?,
    ): Pair<String, String> {
        if (!messagingText.isNullOrBlank()) {
            val sender = messagingSender?.trim().orEmpty()
            val chat = conversationTitle?.trim().orEmpty()
            return if (chat.isNotEmpty()) {
                chat to (if (sender.isNotEmpty()) "$sender: $messagingText" else messagingText)
            } else {
                (sender.ifEmpty { title.trim().ifEmpty { appLabel } }) to messagingText
            }
        }
        val t = title.trim()
        val body = text.trim()
        if (body.isEmpty()) return appLabel to t
        return t.ifEmpty { appLabel } to body
    }

    /**
     * Whether the preview tab appears. [initial] means initial population (listener connection or reconnection): old
     * notifications do not trigger it. No tab while the shade is open or the launcher is absent from the head unit ([onScreen]):
     * the tab timer lives in the overlay, preventing a morning notification from appearing on an evening connection. A new key
     * or changed text triggers it.
     */
    fun shouldHeadsUp(prev: NotifEntry?, next: NotifEntry, initial: Boolean, shadeOpen: Boolean, onScreen: Boolean = true): Boolean {
        if (initial || shadeOpen || !onScreen) return false
        if (next.importance < IMPORTANCE_DEFAULT) return false
        return prev == null || prev.text != next.text
    }

    /** Preview tab duration: 4 seconds plus one second per 40 characters, capped at 10 seconds. */
    fun showMs(text: String): Long = min(MAX_MS, BASE_MS + PER_CHUNK_MS * (text.length / CHUNK))

    /** Newest first; break equal-time ties by key for stable ordering. */
    fun sorted(items: List<NotifEntry>): List<NotifEntry> =
        items.sortedWith(compareByDescending<NotifEntry> { it.postTime }.thenBy { it.key })

    /** List after [item] arrives: replace the same key, preserve time ordering and [MAX_ITEMS] limit. */
    fun upsert(list: List<NotifEntry>, item: NotifEntry): List<NotifEntry> =
        sorted(list.filter { it.key != item.key } + item).take(MAX_ITEMS)

    fun time(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).format(Instant.ofEpochMilli(ms).atZone(zone))
}


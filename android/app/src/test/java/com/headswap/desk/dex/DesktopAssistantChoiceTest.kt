package com.headswap.desk.dex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopAssistantChoiceTest {
    private val voice = "android.intent.action.VOICE_COMMAND"
    private val assist = "android.intent.action.ASSIST"
    private val own = "com.headswap.desk"

    private fun c(action: String, pkg: String, cls: String = "$pkg.Entry", usable: Boolean = true) =
        DesktopAssistantChoice.Candidate(action, pkg, cls, usable)

    @Test fun keepsTheUsersDefaultsInActionOrder() {
        val out = DesktopAssistantChoice.select(listOf(c(voice, "com.example.voice"), c(assist, "com.example.assist")), own)
        assertEquals(listOf("com.example.voice", "com.example.assist"), out.map { it.packageName })
    }

    @Test fun sameActivityForBothActionsIsTriedOnce() {
        val out = DesktopAssistantChoice.select(listOf(c(voice, "com.example.a"), c(assist, "com.example.a")), own)
        assertEquals(1, out.size)
        assertEquals(voice, out.single().action)
    }

    @Test fun platformChooserOwnAppAndUnusableEntriesAreNeverStarted() {
        val out = DesktopAssistantChoice.select(listOf(
            c(voice, "android", "com.android.internal.app.ResolverActivity"),
            c(assist, own),
            c(voice, "com.example.disabled", usable = false),
            c(assist, "", ""),
        ), own)
        assertTrue(out.isEmpty())
    }
}

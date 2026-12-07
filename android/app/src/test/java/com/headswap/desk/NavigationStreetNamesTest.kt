package com.headswap.desk

import com.headswap.desk.aa.NaviField6
import com.headswap.desk.aa.NaviTurnInfo
import org.junit.Assert.*
import org.junit.Test

class NavigationStreetNamesTest {
    private fun turn(road: String = "TEST HUD 123", action: Int = 1) = NaviTurnInfo(action, 7, road, 500, 180, 12)

    @Test fun offHasRequiredEmptyRoadWithoutChangingArrowOrDistances() {
        val original = turn()
        val sent = NavigationStreetNames.format(original, false, true)
        assertEquals("", sent.roadName)
        assertEquals(original.action, sent.action)
        assertEquals(original.nextTurn, sent.nextTurn)
        assertEquals(original.totalDistance, sent.totalDistance)
        assertEquals(original.remainDistance, sent.remainDistance)
        assertEquals(original.timeSeconds, sent.timeSeconds)
        val wire = PbReader.parse(Msgs.naviNextTurn(sent, NaviField6.ICON, ByteArray(0)))!!
        assertEquals("", PbReader.str(wire, 3))
        assertEquals(2, PbReader.all(wire, 6).single().wire)
    }

    @Test fun hondaFitsTheClusterRendererNotOnlyTheLargerNativeBuffer() {
        assertEquals("TEST HUD 123", NavigationStreetNames.road("TEST HUD 123", true, true))
        assertEquals("\u0443\u043b. \u041b\u0435\u043d\u0438\u043d\u0430", NavigationStreetNames.road("\u0443\u043b. \u041b\u0435\u043d\u0438\u043d\u0430", true, true))
        assertEquals("A".repeat(14), NavigationStreetNames.road("A".repeat(40), true, true))
        assertEquals("\u042f".repeat(12), NavigationStreetNames.road("\u042f".repeat(25), true, true))
    }

    @Test fun byteLimitNeverSplitsEmojiOrOtherUnicodeCodePoint() {
        assertEquals("🚙".repeat(7), NavigationStreetNames.road("🚙".repeat(10), true, true))
        assertEquals("A".repeat(14), NavigationStreetNames.road("A".repeat(35) + "🚙", true, true))
        assertEquals("\u4e2d".repeat(10), NavigationStreetNames.road("\u4e2d".repeat(13), true, true))
        for (source in listOf("\u042f🚙Main\u8def".repeat(8), "Test 👨‍👩‍👧‍👦 Street".repeat(3))) {
            val result = NavigationStreetNames.road(source, true, true)
            val bytes = result.toByteArray(Charsets.UTF_8)
            assertTrue(bytes.size <= 31)
            assertEquals(result, bytes.toString(Charsets.UTF_8))
            assertFalse(result.lastOrNull()?.isHighSurrogate() == true)
        }
    }

    @Test fun controlCharactersEmptyAndMalformedUtf16CannotReachTheReceiver() {
        assertEquals("\u0443\u043b. \u041b\u0435\u043d\u0438\u043d\u0430", NavigationStreetNames.road("  \u0443\u043b.\n \u041b\u0435\u043d\u0438\u043d\u0430\u0000\u0007 ", true, true))
        assertEquals("AB", NavigationStreetNames.road("A\uD800B", true, true))
        for (value in listOf("", " \r\n\t", "\u0000\u0007\uD800"))
            assertEquals("", NavigationStreetNames.road(value, true, true))
        assertEquals("", NavigationStreetNames.format(turn(action = 3), true, true).roadName)
    }

    @Test fun researchedHondaByteLimitDoesNotTruncateOtherHeadUnits() {
        assertEquals("Long Road " + "A".repeat(60), NavigationStreetNames.road("Long Road " + "A".repeat(60), true, false))
        val limited = NavigationStreetNames.road("🚙".repeat(300), true, false)
        assertEquals(256, limited.codePointCount(0, limited.length))
    }

    @Test fun roadTypesAreAbbreviatedAsWholeWordsBeforeApplyingReceiverLimits() {
        for ((source, expected) in listOf(
            "\u0443\u043b\u0438\u0446\u0430 \u041c\u0438\u0440\u0430" to "\u0443\u043b \u041c\u0438\u0440\u0430", "\u041c\u0438\u0440\u0430 \u0423\u041b\u0418\u0426\u0410" to "\u041c\u0438\u0440\u0430 \u0443\u043b",
            "\u041f\u0440\u043e\u0441\u043f\u0435\u043a\u0442 \u041c\u0438\u0440\u0430" to "\u043f\u0440 \u041c\u0438\u0440\u0430", "\u041c\u0438\u0440\u0430 \u041f\u0420\u041e\u0421\u041f\u0415\u041a\u0422" to "\u041c\u0438\u0440\u0430 \u043f\u0440",
            "  \u0443\u043b\u0438\u0446\u0430\u00a0  \u041c\u0438\u0440\u0430  " to "\u0443\u043b \u041c\u0438\u0440\u0430", "\u0443\u043b\u0438\u0446\u0430, \u043f\u0440\u043e\u0441\u043f\u0435\u043a\u0442;" to "\u0443\u043b, \u043f\u0440;",
            "\u041c\u0438\u043d\u0441\u043a\u0430\u044f \u0443\u043b\u0438\u0446\u0430" to "\u041c\u0438\u043d\u0441\u043a\u0430\u044f \u0443\u043b", "\u043f\u0440\u043e\u0441\u043f\u0435\u043a\u0442 \u041c\u0438\u0440\u0430, \u0443\u043b\u0438\u0446\u0430 \u041b\u0435\u043d\u0438\u043d\u0430" to "\u043f\u0440 \u041c\u0438\u0440\u0430, \u0443\u043b \u041b\u0435\u043d\u0438\u043d\u0430",
        )) {
            assertEquals(source, expected, NavigationStreetNames.road(source, true, false))
        }
        // Without abbreviation first, the full road type would use most of Honda's display cells.
        assertEquals("\u043f\u0440 \u041c\u0438\u0440\u0430", NavigationStreetNames.road("\u041f\u0420\u041e\u0421\u041f\u0415\u041a\u0422 \u041c\u0438\u0440\u0430", true, true))
        assertEquals("\u0443\u043b \u041b\u0435\u043d\u0438\u043d\u0430", NavigationStreetNames.road("\u0423\u043b\u0438\u0446\u0430 \u041b\u0435\u043d\u0438\u043d\u0430", true, true))
    }

    @Test fun abbreviationsDoNotRewritePartsOfStreetNamesOrAlreadyAbbreviatedTypes() {
        for (source in listOf("\u041f\u0440\u043e\u0441\u043f\u0435\u043a\u0442\u043d\u044b\u0439 \u043f\u0440\u043e\u0435\u0437\u0434", "\u0423\u043b\u0438\u0446\u0430\u043d\u0441\u043a\u0430\u044f", "\u0443\u043b\u0438\u0446\u0430\u043c\u0438", "\u041d\u043e\u0432\u043e-\u043f\u0440\u043e\u0441\u043f\u0435\u043a\u0442",
            "\u0443\u043b\u0438\u0446\u0430X", "_\u0443\u043b\u0438\u0446\u0430", "\u0443\u043b\u0438\u0446\u0430\u0301", "\u0443\u043b. \u041b\u0435\u043d\u0438\u043d\u0430", "\u043f\u0440 \u041c\u0438\u0440\u0430", "\u043f\u0440-\u0442 \u041c\u0438\u0440\u0430")) {
            assertEquals(source, source, NavigationStreetNames.road(source, true, false))
        }
    }

    @Test fun formattingAddsNeitherInterletterSpacesNorTrailingPadding() {
        for (honda in listOf(false, true)) {
            assertEquals("\u041d\u0430\u0445\u0438\u043c\u043e\u0432\u0441\u043a\u0438\u0439", NavigationStreetNames.road("\u041d\u0430\u0445\u0438\u043c\u043e\u0432\u0441\u043a\u0438\u0439", true, honda))
            assertEquals("\u0443\u043b \u041c\u0438\u0440\u0430", NavigationStreetNames.road("  \u0443\u043b\u0438\u0446\u0430   \u041c\u0438\u0440\u0430 ", true, honda))
        }
    }

    @Test fun hondaAlwaysIncludesRequiredBytesFieldSixWithLegacyIconOffSettings() {
        for (selected in NaviField6.values()) {
            val wire = PbReader.parse(Msgs.naviNextTurn(turn(), NavigationStreetNames.field6(selected, true), ByteArray(0)))!!
            val six = PbReader.all(wire, 6)
            assertEquals(1, six.count { it.wire == 2 && it.data?.isEmpty() == true })
            assertEquals(if (selected.time) 1 else 0, six.count { it.wire == 0 })
            assertEquals(selected, NavigationStreetNames.field6(selected, false))
        }
    }

    @Test fun toggleUpdatesCurrentManeuverAndRetiresQueuedOldText() {
        val state = NavigationStreetPresentation(true)
        val shown = state.accept(turn())
        state.submitted(shown)
        val queued = state.accept(turn("\u0443\u043b. \u041b\u0435\u043d\u0438\u043d\u0430", 2))
        val hidden = state.change(false)!!
        assertFalse(state.current(queued))
        assertTrue(state.current(hidden))
        assertEquals(2, hidden.info.action)
        assertEquals(7, hidden.info.nextTurn)
        assertEquals(180, hidden.info.remainDistance)
        assertEquals("", hidden.info.roadName)
        assertEquals("", NavigationStreetNames.format(hidden.info, hidden.enabled, true).roadName)
        val visible = state.change(true)!!
        assertFalse(state.current(hidden))
        assertEquals("", visible.info.roadName) // OFF erased the cache; ON needs a fresh, allowed sample.
        val fresh = state.accept(turn("\u0443\u043b. \u041b\u0435\u043d\u0438\u043d\u0430", 2))
        assertEquals("\u0443\u043b. \u041b\u0435\u043d\u0438\u043d\u0430", NavigationStreetNames.format(fresh.info, fresh.enabled, true).roadName)
        assertNull(state.change(true))
    }

    @Test fun aDisabledDeliveryDoesNotCacheStreetTextForLaterReplay() {
        val state = NavigationStreetPresentation(false)
        assertEquals("", state.accept(turn("Hidden Street")).info.roadName)
        assertEquals("", state.change(true)!!.info.roadName)
    }

    @Test fun toggleCannotReplaceAnUnsentInitialShowWithAnUpdate() {
        val state = NavigationStreetPresentation(false)
        val queuedShow = state.accept(turn())
        val queuedUpdate = state.accept(turn(action = 2))
        val replacement = state.change(true)!!
        assertEquals(1, replacement.info.action)
        assertFalse(state.current(queuedShow))
        assertFalse(state.current(queuedUpdate))
        state.submitted(replacement)
        assertEquals(2, state.change(false)!!.info.action)
    }

    @Test fun endAndStoppedSubscriptionCannotBeResurrectedBySettings() {
        val state = NavigationStreetPresentation(true)
        val queuedShow = state.accept(turn())
        val end = state.accept(turn(action = 3))
        assertNull(state.change(false))
        assertFalse(state.current(queuedShow))
        assertTrue(state.current(end)) // A settings change must never drop the end-of-route message.
        state.accept(turn())
        state.clear() // Subscription STOP clears the replay cache.
        assertNull(state.change(true))
    }
}

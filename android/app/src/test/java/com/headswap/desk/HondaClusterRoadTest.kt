package com.headswap.desk

import com.headswap.desk.aa.AaBridgeCore
import com.headswap.desk.aa.NaviField6
import com.headswap.desk.aa.NaviTurnInfo
import org.junit.Assert.*
import org.junit.Test

class HondaClusterRoadTest {
    private fun fit(value: String) = NavigationStreetNames.road(value, true, true)

    @Test fun knownHondaChannelsSelectCompatibilityWithoutAffectingOtherHeadUnits() {
        for (channel in listOf("20772115", "20772124", "20832109", "20832125"))
            assertTrue(channel, AaBridgeCore.isHondaChannel(channel))
        for (channel in listOf("20622116", "2077", "207721240", "", null))
            assertFalse("$channel", AaBridgeCore.isHondaChannel(channel))
        val road = "\u041d\u0430\u0445\u0438\u043c\u043e\u0432\u0441\u043a\u0438\u0439 \u043f\u0440\u043e\u0441\u043f\u0435\u043a\u0442"
        assertEquals("\u041d\u0430\u0445\u0438\u043c\u043e\u0432\u0441\u043a\u0438\u0439 \u043f\u0440", NavigationStreetNames.road(road, true, false))
    }

    @Test fun longRussianNameRetainsRecognizableNameWithinTheClusterWidth() {
        assertEquals("\u041c\u0438\u043d\u0441\u043a\u0430\u044f", fit("\u041c\u0438\u043d\u0441\u043a\u0430\u044f"))
        assertEquals("\u041d\u0430\u0445\u0438\u043c\u043e\u0432\u0441\u043a\u0438\u0439", fit("\u041d\u0430\u0445\u0438\u043c\u043e\u0432\u0441\u043a\u0438\u0439 \u043f\u0440\u043e\u0441\u043f\u0435\u043a\u0442"))
        assertEquals("\u0443\u043b. \u041e\u043a\u0442\u044f\u0431\u0440\u044c\u0441\u043a", fit("\u0443\u043b. \u041e\u043a\u0442\u044f\u0431\u0440\u044c\u0441\u043a\u0430\u044f"))
        assertEquals("\u0421\u043f\u0430\u0441\u043e-\u0422\u0443\u0448\u0438\u043d\u0441", fit("\u0421\u043f\u0430\u0441\u043e-\u0422\u0443\u0448\u0438\u043d\u0441\u043a\u0438\u0439 \u0431\u0443\u043b."))
    }

    @Test fun trailingSpaceAtTheCutDoesNotConsumeTheVisiblePrefix() {
        assertEquals("abcdefghijklm", fit("abcdefghijklm nop"))
    }

    @Test fun invisibleCharactersCannotExhaustTheDisplayBudget() {
        assertEquals(fit("\u041d\u0430\u0445\u0438\u043c\u043e\u0432\u0441\u043a\u0438\u0439"), fit("\u200e\u041d\u0430\u0445\u0438\u00ad\u043c\u043e\u0432\u0441\u043a\u0438\u0439\u200f"))
        assertEquals(fit("\u0443\u043b. \u041b\u0435\u043d\u0438\u043d\u0430"), fit("\u0443\u043b.\u00a0\u041b\u0435\u043d\u0438\u043d\u0430"))
        assertEquals("", fit("\u200f\u0000\uD800"))
    }

    @Test fun wireTextSatisfiesAllRendererLimitsAcrossUnicodeAndEveryBoundary() {
        val samples = buildList {
            addAll(listOf("\u041c\u0438\u0440\u0430", "\u041d\u0430\u0445\u0438\u043c\u043e\u0432\u0441\u043a\u0438\u0439 \u043f\u0440\u043e\u0441\u043f\u0435\u043a\u0442", "\u0443\u043b. \u041e\u043a\u0442\u044f\u0431\u0440\u044c\u0441\u043a\u0430\u044f", "\u4eba\u6c11\u8def", "\u041b\u0435\u043d\u0438\u043d\u0430 🚙 \u0443\u043b\u0438\u0446\u0430"))
            for (count in 0..80) for (unit in listOf("A", "\u042f", "\u4e2d", "🚙", "\u042f🚙Main\u8def ")) add(unit.repeat(count))
        }
        for (source in samples) {
            val wire = fit(source)
            val bytes = wire.toByteArray(Charsets.UTF_8)
            val visible = wire.trimEnd(' ')
            assertTrue(source, bytes.size <= 31)
            assertEquals(source, wire, bytes.toString(Charsets.UTF_8))
            assertEquals(source, wire, fit(wire))
            assertFalse(source, wire.contains('\u0000'))
            if (wire.isEmpty()) continue
            val points = visible.codePointCount(0, visible.length)
            assertTrue(source, points <= 14)
            assertTrue(source, visible.codePoints().map { if (it < 0x80) 1 else 2 }.sum() <= 24)
            assertEquals(source, visible, wire)
        }
    }

    @Test fun shortenedOrEmptyRoadNeverChangesManeuverOrDistanceInSerializedPackets() {
        for (road in listOf("\u041d\u0430\u0445\u0438\u043c\u043e\u0432\u0441\u043a\u0438\u0439 \u043f\u0440\u043e\u0441\u043f\u0435\u043a\u0442", "\u042f".repeat(100), "A".repeat(100), "\u0000", "")) {
            for (action in listOf(1, 2)) for (turn in listOf(3, 7, 21)) {
                val info = NaviTurnInfo(action, turn, road, 4391, 3811, 90)
                val formatted = NavigationStreetNames.format(info, true, true)
                val fields = PbReader.parse(Msgs.naviNextTurn(formatted, NaviField6.BOTH, ByteArray(0)))!!
                assertEquals(action, PbReader.int(fields, 1))
                assertEquals(turn, PbReader.int(fields, 2))
                assertEquals(4391, PbReader.int(fields, 4))
                assertEquals(3811, PbReader.int(fields, 5))
                assertTrue(PbReader.all(fields, 3).single().data!!.size <= 31)
                assertTrue(PbReader.all(fields, 6).any { it.wire == 2 })
                assertTrue(PbReader.all(fields, 6).any { it.wire == 0 && it.num == 90L })
            }
        }
    }
}

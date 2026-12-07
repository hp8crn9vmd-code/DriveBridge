package com.headswap.desk.cluster

import com.headswap.desk.aa.AaMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ForegroundYandexManeuverTest {
    private val labels = ForegroundYandexManeuver.labelTable {
        when (it) {
            "navi_turn_left" -> listOf("\u041f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043b\u0435\u0432\u043e", "Turn left")
            "navi_turn_right" -> listOf("\u041f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043f\u0440\u0430\u0432\u043e", "Turn right")
            else -> emptyList()
        }
    }

    @Test fun readsPrimaryArrowAndMetricLabelsInTheOpenApp() {
        assertEquals(ClusterNavigationHint(AaMeta.T_LEFT, "", 20),
            ForegroundYandexManeuver.parse("\u041f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043b\u0435\u0432\u043e", "20", "\u043c", null, false, labels))
        assertEquals(ClusterNavigationHint(AaMeta.T_RIGHT, "Street", 1200),
            ForegroundYandexManeuver.parse("Turn right", "1,2", "km", " Street ", false, labels))
        assertEquals(1150, ForegroundYandexManeuver.parse("Turn left", "1\u202f150", "m", null, false, labels)?.distanceMeters)
    }

    @Test fun rejectsWaypointsStaleDescriptionsAndUnrelatedText() {
        assertNull(ForegroundYandexManeuver.parse("Turn left", "20", "m", "Street", true, labels))
        assertNull(ForegroundYandexManeuver.parse("\u041c\u0430\u043d\u0451\u0432\u0440", "20", "\u043c", null, false, labels))
        assertNull(ForegroundYandexManeuver.parse("Then turn right", "20", "m", null, false, labels))
        assertNull(ForegroundYandexManeuver.parse("Turn left", "ETA 20", "min", null, false, labels))
        assertNull(ForegroundYandexManeuver.parse("Turn left", "20", "km/h", null, false, labels))
        assertNull(ForegroundYandexManeuver.parse("Turn left", null, "m", null, false, labels))
    }

    @Test fun conflictingTranslationsCannotSelectTheWrongTurn() {
        val conflict = ForegroundYandexManeuver.labelTable {
            if (it in setOf("navi_turn_left", "navi_turn_right")) listOf("Turn") else emptyList()
        }
        assertFalse(conflict.containsKey("Turn"))
    }

    @Test fun instructionFallbackAndRouteSummaryAreNotStreetNames() {
        for (road in listOf("\u041f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043b\u0435\u0432\u043e", "Turn right", "\u041e\u0441\u0442\u0430\u043b\u043e\u0441\u044c 8 \u043a\u043c", "120 \u043c", "Street\u0000Injected")) {
            assertEquals(ClusterNavigationHint(AaMeta.T_LEFT, "", 120),
                ForegroundYandexManeuver.parse("Turn left", "120", "m", road, false, labels))
        }
        assertEquals("\u0443\u043b\u0438\u0446\u0430 1905 \u0433\u043e\u0434\u0430", ForegroundYandexManeuver.parse("Turn left", "120", "m",
            "\u0443\u043b\u0438\u0446\u0430 1905 \u0433\u043e\u0434\u0430", false, labels)?.road)
    }
}

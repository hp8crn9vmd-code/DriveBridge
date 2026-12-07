package com.headswap.desk.cluster

import com.headswap.desk.aa.AaMeta
import org.junit.Assert.*
import org.junit.Test

class NavigationHintTest {
    @Test fun supportsManeuverTextAndDecimalUnits() {
        assertEquals(ClusterNavigationHint(AaMeta.T_LEFT, "", 450),
            NavigationHintParser.parse("\u0427\u0435\u0440\u0435\u0437 450 \u043c \u043f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043b\u0435\u0432\u043e", "\u0422\u0435\u0441\u0442\u043e\u0432\u0430\u044f \u0443\u043b\u0438\u0446\u0430", null, false))
        assertEquals(ClusterNavigationHint(AaMeta.T_RIGHT, "\u0422\u0435\u0441\u0442\u043e\u0432\u0430\u044f \u0443\u043b\u0438\u0446\u0430", 1200),
            NavigationHintParser.parse("1,2 \u043a\u043c", "\u0422\u0435\u0441\u0442\u043e\u0432\u0430\u044f \u0443\u043b\u0438\u0446\u0430", AaMeta.T_RIGHT, true))
        assertEquals(805, NavigationHintParser.metres("0.5 miles"))
        assertEquals(90, NavigationHintParser.metres("90 \u043c\u0435\u0442\u0440\u043e\u0432"))
    }
    @Test fun ignoresMissingManeuverDistanceSpeedAndEta() {
        assertNull(NavigationHintParser.parse("\u0414\u043e \u043a\u043e\u043d\u0446\u0430 \u043c\u0430\u0440\u0448\u0440\u0443\u0442\u0430 8 \u043a\u043c", "\u041f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043b\u0435\u0432\u043e", null, false))
        assertNull(NavigationHintParser.parse("\u0421\u043a\u043e\u0440\u043e\u0441\u0442\u044c 60 \u043a\u043c/\u0447", "\u041f\u043e\u0432\u043e\u0440\u043e\u0442 \u043d\u0430\u043b\u0435\u0432\u043e", null, false))
        assertNull(NavigationHintParser.parse("\u041f\u0435\u0440\u0435\u0441\u0442\u0440\u043e\u0435\u043d\u0438\u0435 \u043c\u0430\u0440\u0448\u0440\u0443\u0442\u0430", "220 \u043c", null, false))
        assertNull(NavigationHintParser.parse("\u041f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043f\u0440\u0430\u0432\u043e", "", null, false))
    }
    @Test fun usesTheUpcomingManeuverWhenTheInstructionPreviewsASecondTurn() {
        assertEquals(ClusterNavigationHint(AaMeta.T_RIGHT, "", 120),
            NavigationHintParser.parse("\u0427\u0435\u0440\u0435\u0437 120 \u043c \u043f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043f\u0440\u0430\u0432\u043e, \u0437\u0430\u0442\u0435\u043c \u0447\u0435\u0440\u0435\u0437 400 \u043c \u043f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043b\u0435\u0432\u043e", "", null, false))
        assertNull(NavigationHintParser.parse("\u041f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043f\u0440\u0430\u0432\u043e, \u0437\u0430\u0442\u0435\u043c \u0447\u0435\u0440\u0435\u0437 400 \u043c \u043f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043b\u0435\u0432\u043e", "", null, false))
    }

    @Test fun handlesEnglishAndRussianSequencingWithoutBorrowingPreviewDistance() {
        val expected = ClusterNavigationHint(AaMeta.T_RIGHT, "", 120)
        for (instruction in listOf(
            "In 120 m turn right, then in 400 m turn left",
            "In 120 m turn right and then in 400 m turn left",
            "\u0427\u0435\u0440\u0435\u0437 120 \u043c \u043f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043f\u0440\u0430\u0432\u043e, \u0417\u0410\u0422\u0415\u041c \u0447\u0435\u0440\u0435\u0437 400 \u043c \u043f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043b\u0435\u0432\u043e",
        )) assertEquals(expected, NavigationHintParser.parse(instruction, "", null, false))
        for (instruction in listOf(
            "Turn right, then in 400 m turn left",
            "Turn right and then in 400 m turn left",
            "\u041f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043f\u0440\u0430\u0432\u043e, \u0417\u0410\u0422\u0415\u041c \u0447\u0435\u0440\u0435\u0437 400 \u043c \u043f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043b\u0435\u0432\u043e",
        )) assertNull(NavigationHintParser.parse(instruction, "", null, false))
    }

    @Test fun sequencingTermsMustNotSplitInsideOtherWords() {
        assertEquals(ClusterNavigationHint(AaMeta.T_RIGHT, "", 120),
            NavigationHintParser.parse("Turn right at Northen in 120 m", "", null, false))
        assertEquals(ClusterNavigationHint(AaMeta.T_RIGHT, "", 120),
            NavigationHintParser.parse("\u041f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043f\u0440\u0430\u0432\u043e \u0443 \u0437\u0430\u0442\u0435\u043c\u043d\u0435\u043d\u0438\u044f \u0447\u0435\u0440\u0435\u0437 120 \u043c", "", null, false))
    }

    @Test fun onlyKnownGuidanceStreetFieldCanSupplyTheRoad() {
        assertEquals("\u0443\u043b\u0438\u0446\u0430 1905 \u0433\u043e\u0434\u0430", NavigationHintParser.parse("120 \u043c", "\u0443\u043b\u0438\u0446\u0430 1905 \u0433\u043e\u0434\u0430", AaMeta.T_LEFT, true)?.road)
        assertEquals("", NavigationHintParser.parse("120 \u043c", "\u0443\u043b\u0438\u0446\u0430 1905 \u0433\u043e\u0434\u0430", AaMeta.T_LEFT, false)?.road)
        for (detail in listOf("\u041f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043b\u0435\u0432\u043e", "\u041e\u0441\u0442\u0430\u043b\u043e\u0441\u044c 8 \u043a\u043c", "120 \u043c", "Street\u0000Injected"))
            assertEquals("", NavigationHintParser.parse("120 \u043c", detail, AaMeta.T_LEFT, true)?.road)
    }
}

package com.headswap.desk.cluster

import com.headswap.desk.aa.AaMeta
import org.junit.Assert.*
import org.junit.Test

class NavigationHintTest {
    @Test fun supportsManeuverTextAndDecimalUnits() {
        assertEquals(ClusterNavigationHint(AaMeta.T_LEFT, "", 450),
            NavigationHintParser.parse("Через 450 м поверните налево", "Тестовая улица", null, false))
        assertEquals(ClusterNavigationHint(AaMeta.T_RIGHT, "Тестовая улица", 1200),
            NavigationHintParser.parse("1,2 км", "Тестовая улица", AaMeta.T_RIGHT, true))
        assertEquals(805, NavigationHintParser.metres("0.5 miles"))
        assertEquals(90, NavigationHintParser.metres("90 метров"))
    }
    @Test fun ignoresMissingManeuverDistanceSpeedAndEta() {
        assertNull(NavigationHintParser.parse("До конца маршрута 8 км", "Поверните налево", null, false))
        assertNull(NavigationHintParser.parse("Скорость 60 км/ч", "Поворот налево", null, false))
        assertNull(NavigationHintParser.parse("Перестроение маршрута", "220 м", null, false))
        assertNull(NavigationHintParser.parse("Поверните направо", "", null, false))
    }
    @Test fun usesTheUpcomingManeuverWhenTheInstructionPreviewsASecondTurn() {
        assertEquals(ClusterNavigationHint(AaMeta.T_RIGHT, "", 120),
            NavigationHintParser.parse("Через 120 м поверните направо, затем через 400 м поверните налево", "", null, false))
        assertNull(NavigationHintParser.parse("Поверните направо, затем через 400 м поверните налево", "", null, false))
    }

    @Test fun handlesEnglishAndRussianSequencingWithoutBorrowingPreviewDistance() {
        val expected = ClusterNavigationHint(AaMeta.T_RIGHT, "", 120)
        for (instruction in listOf(
            "In 120 m turn right, then in 400 m turn left",
            "In 120 m turn right and then in 400 m turn left",
            "Через 120 м поверните направо, ЗАТЕМ через 400 м поверните налево",
        )) assertEquals(expected, NavigationHintParser.parse(instruction, "", null, false))
        for (instruction in listOf(
            "Turn right, then in 400 m turn left",
            "Turn right and then in 400 m turn left",
            "Поверните направо, ЗАТЕМ через 400 м поверните налево",
        )) assertNull(NavigationHintParser.parse(instruction, "", null, false))
    }

    @Test fun sequencingTermsMustNotSplitInsideOtherWords() {
        assertEquals(ClusterNavigationHint(AaMeta.T_RIGHT, "", 120),
            NavigationHintParser.parse("Turn right at Northen in 120 m", "", null, false))
        assertEquals(ClusterNavigationHint(AaMeta.T_RIGHT, "", 120),
            NavigationHintParser.parse("Поверните направо у затемнения через 120 м", "", null, false))
    }

    @Test fun onlyKnownGuidanceStreetFieldCanSupplyTheRoad() {
        assertEquals("улица 1905 года", NavigationHintParser.parse("120 м", "улица 1905 года", AaMeta.T_LEFT, true)?.road)
        assertEquals("", NavigationHintParser.parse("120 м", "улица 1905 года", AaMeta.T_LEFT, false)?.road)
        for (detail in listOf("Поверните налево", "Осталось 8 км", "120 м", "Street\u0000Injected"))
            assertEquals("", NavigationHintParser.parse("120 м", detail, AaMeta.T_LEFT, true)?.road)
    }
}

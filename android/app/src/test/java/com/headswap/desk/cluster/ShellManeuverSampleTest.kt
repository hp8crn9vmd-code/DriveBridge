package com.headswap.desk.cluster

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ShellManeuverSampleTest {
    @Test fun scopedCardSurvivesTransportWithoutStreetOrExtraWindowFields() {
        val fields = arrayOf("ru.yandex.yandexnavi", "\u041f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043b\u0435\u0432\u043e", "20", "\u043c", "ru-RU")
        val result = ShellManeuverSample.decode(fields)
        assertEquals(ShellManeuverSample.Card(fields[0], fields[1], fields[2], fields[3], fields[4]), result)
        assertArrayEquals(fields, result.encode())
    }

    @Test fun unavailableAndVisibleWithoutHintSurviveTransportSeparately() {
        for (state in listOf(ShellManeuverSample.Unavailable, ShellManeuverSample.VisibleWithoutHint))
            assertSame(state, ShellManeuverSample.decode(state.encode()))
    }

    @Test fun optedInStreetSurvivesTransportButDoesNotChangeLegacyFiveFields() {
        val card = ShellManeuverSample.Card("ru.yandex.yandexmaps", "Turn right", "100", "m", "en", "\u0443\u043b\u0438\u0446\u0430 \u041a\u0430\u0440\u043b\u0430 \u041c\u0430\u0440\u043a\u0441\u0430")
        assertEquals(6, card.encode()!!.size)
        assertEquals(card, ShellManeuverSample.decode(card.encode()))
        assertEquals(card.copy(road = ""), ShellManeuverSample.decode(card.encode()!!.take(5).toTypedArray()))
    }

    @Test fun malformedOrForeignCardsFailClosed() {
        val valid = arrayOf("ru.yandex.yandexmaps", "\u041f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 \u043d\u0430\u043b\u0435\u0432\u043e", "20", "\u043c", "ru")
        for (fields in listOf(valid + arrayOf("street", "more"), valid + "x".repeat(101), valid + "Street\u0000Injected", valid.copyOf(2),
            valid.clone().apply { this[0] = "com.other.app" },
            valid.clone().apply { this[1] = "" },
            valid.clone().apply { this[2] = "1234567890".repeat(4) },
            valid.clone().apply { this[3] = "m\n" })) {
            assertSame(ShellManeuverSample.Unavailable, ShellManeuverSample.decode(fields))
        }
    }
}

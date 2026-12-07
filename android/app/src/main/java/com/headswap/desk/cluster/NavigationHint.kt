package com.headswap.desk.cluster

import com.headswap.desk.aa.AaMeta
import kotlin.math.roundToInt

/** road is the next manoeuvre's street from a known navigation field, or empty; never an instruction fallback. */
internal data class ClusterNavigationHint(val nextTurn: Int, val road: String, val distanceMeters: Int?, val timeSeconds: Int? = null)

/** CarLife accepts a manoeuvre enum, not free text. Unknown directions stay unknown. */
internal object NavigationHintParser {
    private val distance = Regex("""(?<![\p{L}\d.,])(\d+(?:[.,]\d+)?)\s*(\u043a\u0438\u043b\u043e\u043c\u0435\u0442\u0440(?:\u0430|\u043e\u0432)?|\u043c\u0435\u0442\u0440(?:\u0430|\u043e\u0432)?|\u043a\u043c|\u043c|kilomet(?:er|re)s?|met(?:er|re)s?|km|m|mi|miles?|ft|feet|yd|yards?)(?![\p{L}/])""", RegexOption.IGNORE_CASE)
    private val durationOrTotal = Regex("""(?:\u043e\u0441\u0442\u0430\u043b\u043e\u0441\u044c|\u0434\u043e (?:\u043a\u043e\u043d\u0446\u0430|\u0444\u0438\u043d\u0438\u0448\u0430|\u043f\u0440\u0438\u0431\u044b\u0442\u0438\u044f|\u043c\u0435\u0441\u0442\u0430 \u043d\u0430\u0437\u043d\u0430\u0447\u0435\u043d\u0438\u044f)|remaining|to destination)""", RegexOption.IGNORE_CASE)
    // Explicit Unicode boundaries keep Cyrillic and English behavior consistent across JDKs.
    // Do not split inside street names or other words containing a sequencing term.
    private val nextInstruction = Regex("""(?:,?\s*(?<![\p{L}\p{M}\p{N}_])(?:\u0437\u0430\u0442\u0435\u043c|(?:and\s+)?then)(?![\p{L}\p{M}\p{N}_]))""", RegexOption.IGNORE_CASE)
    private val commands = listOf(
        """(?:\u0440\u0430\u0437\u0432\u0435\u0440\u043d\u0438\u0442\u0435\u0441\u044c|\u0440\u0430\u0437\u0432\u043e\u0440\u043e\u0442|(?:make a |take a )?u[- ]turn)""" to AaMeta.T_BACK,
        """(?:\u0432\u044a\u0435\u0437\u0436\u0430\u0439\u0442\u0435 \u043d\u0430 (?:\u043a\u0440\u0443\u0433|\u043a\u043e\u043b\u044c\u0446\u043e)|enter (?:the )?roundabout)""" to AaMeta.T_RING,
        """(?:\u0441\u044a\u0435\u0437\u0436\u0430\u0439\u0442\u0435 \u0441 (?:\u043a\u0440\u0443\u0433\u0430|\u043a\u043e\u043b\u044c\u0446\u0430)|exit (?:the )?roundabout)""" to AaMeta.T_RING_OUT,
        """(?:\u0440\u0435\u0437\u043a\u043e \u043d\u0430\u043b\u0435\u0432\u043e|sharp left)""" to AaMeta.T_LEFT_BACK,
        """(?:\u0440\u0435\u0437\u043a\u043e \u043d\u0430\u043f\u0440\u0430\u0432\u043e|sharp right)""" to AaMeta.T_RIGHT_BACK,
        """(?:\u043f\u043b\u0430\u0432\u043d\u043e \u043d\u0430\u043b\u0435\u0432\u043e|slight left|bear left)""" to AaMeta.T_LEFT_FRONT,
        """(?:\u043f\u043b\u0430\u0432\u043d\u043e \u043d\u0430\u043f\u0440\u0430\u0432\u043e|slight right|bear right)""" to AaMeta.T_RIGHT_FRONT,
        """(?:\u043f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 (?:\u043d\u0430\u043b\u0435\u0432\u043e|\u0432\u043b\u0435\u0432\u043e)|\u043f\u043e\u0432\u043e\u0440\u043e\u0442 \u043d\u0430\u043b\u0435\u0432\u043e|turn left)""" to AaMeta.T_LEFT,
        """(?:\u043f\u043e\u0432\u0435\u0440\u043d\u0438\u0442\u0435 (?:\u043d\u0430\u043f\u0440\u0430\u0432\u043e|\u0432\u043f\u0440\u0430\u0432\u043e)|\u043f\u043e\u0432\u043e\u0440\u043e\u0442 \u043d\u0430\u043f\u0440\u0430\u0432\u043e|turn right)""" to AaMeta.T_RIGHT,
        """(?:\u0434\u0432\u0438\u0433\u0430\u0439\u0442\u0435\u0441\u044c \u043f\u0440\u044f\u043c\u043e|\u043f\u0440\u043e\u0434\u043e\u043b\u0436\u0430\u0439\u0442\u0435 \u043f\u0440\u044f\u043c\u043e|go straight|continue straight)""" to AaMeta.T_FRONT,
    ).map { (pattern, turn) -> Regex("""(?<!\p{L})(?:$pattern)(?!\p{L})""", RegexOption.IGNORE_CASE) to turn }

    fun metres(value: String): Int? {
        if (durationOrTotal.containsMatchIn(value)) return null
        val m = distance.find(value) ?: return null
        val number = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val unit = m.groupValues[2].lowercase()
        val factor = when {
            unit == "km" || unit.startsWith("\u043a") || unit.startsWith("kilo") -> 1000.0
            unit.startsWith("mi") -> 1609.344
            unit == "ft" || unit == "feet" -> 0.3048
            unit == "yd" || unit.startsWith("yard") -> 0.9144
            else -> 1.0
        }
        val meters = number * factor
        return if (meters in 0.0..1_000_000.0) meters.roundToInt() else null
    }

    private fun turn(text: String): Int? =
        commands.mapNotNull { (pattern, action) -> pattern.find(text)?.let { it.range.first to action } }
            .minByOrNull { it.first }?.second

    internal fun roadLabel(value: String): String = value.trim().takeIf {
        it.length <= YandexNextRoad.MAX_CHARS && it.none(Char::isISOControl) && turn(it) == null &&
            distance.find(it) == null && !durationOrTotal.containsMatchIn(it)
    }.orEmpty()

    fun parse(title: String, detail: String, iconTurn: Int?, guidanceLayout: Boolean): ClusterNavigationHint? {
        val lines = listOf(title, detail).map { nextInstruction.split(it.take(260), limit = 2).first().trim() }
        val action = iconTurn ?: lines.firstNotNullOfOrNull(::turn) ?: return null
        val meters = lines.filter { turn(it) != null }.firstNotNullOfOrNull(::metres)
            ?: lines.firstNotNullOfOrNull(::metres) ?: return null
        // The known Yandex manoeuvre card puts its street below the primary title.
        // Do not send a whole notification, an ETA, or the distance left on the route as a street.
        val road = if (guidanceLayout) roadLabel(lines[1]) else ""
        return ClusterNavigationHint(action, road, meters)
    }
}

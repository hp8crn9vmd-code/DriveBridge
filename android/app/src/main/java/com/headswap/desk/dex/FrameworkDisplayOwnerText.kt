package com.headswap.desk.dex

/** Strict reader of the framework Display/DisplayInfo diagnostic format, not a shell or caller-supplied report.
 * The caller must supply an actual, valid framework Display and independently authorize its live lease.
 * Unknown or ambiguous formats fail closed. Never use this parser on arbitrary external input. */
internal object FrameworkDisplayOwnerText {
    data class Identity(val packageName: String, val uid: Int)
    private val safeName = Regex("[A-Za-z0-9 _.-]{1,96}")
    private val ownerLabel = Regex(", owner ")
    private val owner = Regex(", owner ([A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+) \\(uid ([1-9][0-9]{0,9})\\), removeMode [0-9]+(?:,|})")

    fun read(text: String, displayId: Int, name: String): Identity? {
        if (displayId <= 0 || !safeName.matches(name) || text.length !in 1..32768 ||
            text.any { it == '\n' || it == '\r' || it == '\u0000' }) return null
        if (!text.startsWith("Display id $displayId: DisplayInfo{\"$name\",") ||
            !text.endsWith(", isValid=true") || ownerLabel.findAll(text).count() != 1) return null
        val matches = owner.findAll(text).toList()
        val value = matches.singleOrNull() ?: return null
        val uid = value.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: return null
        return Identity(value.groupValues[1], uid)
    }
}

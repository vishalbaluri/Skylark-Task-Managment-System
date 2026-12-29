package com.skylark.tasks.core.common.text

import java.util.Locale

object TaskTextFormatter {
    private val LEADING_BULLET_REGEX = Regex("""^\s*(?:[•·*\-–—]+|\d+[.)])\s*""")

    fun formatTitle(raw: String): String = raw.uppercase(Locale.getDefault())

    fun stripLeadingBullet(line: String): String = line.replace(LEADING_BULLET_REGEX, "").trim()

    fun parseDescriptionPoints(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw
            .split(Regex("""\r?\n"""))
            .map(::stripLeadingBullet)
            .filter { it.isNotEmpty() }
    }

    fun formatPointsForStorage(points: List<String>): String = points
        .map(::stripLeadingBullet)
        .filter { it.isNotEmpty() }
        .joinToString("\n") { "• $it" }
}

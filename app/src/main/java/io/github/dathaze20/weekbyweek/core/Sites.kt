package io.github.dathaze20.weekbyweek.core

import io.github.dathaze20.weekbyweek.data.DoseLog

/** The eight spots, with where each sits on the body drawing (0..1 across and down, seen from the front). */
enum class Site(val label: String, val short: String, val x: Float, val y: Float) {
    // Left and right are the person's own, so the person's left is on the right of the drawing.
    BELLY_LEFT_UP("Belly, upper left", "Belly up L", 0.575f, 0.415f),
    BELLY_RIGHT_UP("Belly, upper right", "Belly up R", 0.425f, 0.415f),
    BELLY_LEFT_LOW("Belly, lower left", "Belly low L", 0.575f, 0.51f),
    BELLY_RIGHT_LOW("Belly, lower right", "Belly low R", 0.425f, 0.51f),
    THIGH_LEFT("Left thigh", "Thigh L", 0.60f, 0.76f),
    THIGH_RIGHT("Right thigh", "Thigh R", 0.40f, 0.76f),
    ARM_LEFT("Left upper arm", "Arm L", 0.80f, 0.31f),
    ARM_RIGHT("Right upper arm", "Arm R", 0.20f, 0.31f);

    companion object {
        fun of(name: String?): Site? = entries.firstOrNull { it.name == name }
    }
}

data class SiteStatus(val site: Site, val lastDay: Long?, val resting: Boolean)

object Sites {
    /** How long this app suggests leaving a spot alone: three doses, so four other spots get a turn. */
    fun restDays(everyDays: Int) = everyDays * 3

    fun status(taken: List<DoseLog>, today: Long, everyDays: Int): List<SiteStatus> = Site.entries.map { site ->
        val last = taken.filter { it.site == site.name && it.day <= today }.maxOfOrNull { it.day }
        SiteStatus(site, last, last != null && today - last <= restDays(everyDays))
    }

    /** Never used first, then the one that has rested longest. */
    fun suggest(taken: List<DoseLog>, today: Long, everyDays: Int): Site =
        status(taken, today, everyDays).minWith(compareBy({ it.lastDay ?: Long.MIN_VALUE }, { it.site.ordinal })).site
}

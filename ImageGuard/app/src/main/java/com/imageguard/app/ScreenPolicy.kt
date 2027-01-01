package com.imageguard.app

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Rules for on-screen checking. Pure Kotlin, unit-tested. */
object ScreenPolicy {

    /** Apps that are never checked (the user asked to leave YouTube and Netflix alone). */
    val EXCLUDED_APPS = setOf(
        "com.google.android.youtube",
        "com.google.android.apps.youtube.music",
        "com.google.android.apps.youtube.kids",
        "com.google.android.youtube.tv",
        "com.netflix.mediaclient",
    )

    /** Websites that are never checked when open in Chrome. */
    val EXCLUDED_SITES = setOf("youtube.com", "youtu.be", "netflix.com")

    data class Tile(val x: Int, val y: Int, val size: Int)

    /**
     * Square tiles that together cover the whole screen, so a tall phone screen isn't squashed
     * (which would hide smaller pictures). Neighbouring tiles overlap.
     */
    fun tiles(width: Int, height: Int): List<Tile> {
        val side = min(width, height)
        if (side <= 0) return emptyList()
        val long = max(width, height)
        val count = if (long - side < side / 4) 1 else ceil(long.toDouble() / side).toInt()
        val span = long - side
        return (0 until count).map { i ->
            val offset = if (count == 1) span / 2 else span * i / (count - 1)
            if (height >= width) Tile(0, offset, side) else Tile(offset, 0, side)
        }
    }

    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int)

    /**
     * Turns the on-screen bounds of pictures (from the accessibility tree) into crop boxes in
     * screenshot coordinates: shifted by the window's position, clipped to the screenshot, with
     * tiny pictures dropped and the largest ones first.
     */
    fun cropBoxes(
        images: List<Box>, offsetX: Int, offsetY: Int, width: Int, height: Int,
        minSide: Int = 120, max: Int = 6,
    ): List<Box> = images.asSequence()
        .map {
            Box(
                (it.left - offsetX).coerceIn(0, width), (it.top - offsetY).coerceIn(0, height),
                (it.right - offsetX).coerceIn(0, width), (it.bottom - offsetY).coerceIn(0, height),
            )
        }
        .filter { it.right - it.left >= minSide && it.bottom - it.top >= minSide }
        .distinct()
        .sortedByDescending { (it.right - it.left).toLong() * (it.bottom - it.top) }
        .take(max)
        .toList()

    /** Covering needs the full threshold; once covered, it stays until the score falls well below. */
    fun shouldCover(score: Float, threshold: Float, covered: Boolean): Boolean =
        if (covered) score >= threshold * 0.8f else score >= threshold

    /** True if the text of a browser address bar points at an excluded site. */
    fun isExcludedUrl(text: String): Boolean {
        val host = text.trim().lowercase()
            .substringAfter("://")
            .substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        if (host.isEmpty() || host.contains(' ')) return false
        return EXCLUDED_SITES.any { host == it || host.endsWith(".$it") }
    }
}

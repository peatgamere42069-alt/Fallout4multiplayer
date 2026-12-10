package com.imageguard.app

import java.security.SecureRandom

/** Rules for the lock: the hidden unlock code and the waiting period. Pure Kotlin, unit-tested. */
object UnlockPolicy {
    /** How long after requesting the code it is revealed. */
    const val WAIT_MS = 7L * 24 * 60 * 60 * 1000

    // No 0/O, 1/I/L, so a code copied by hand can't be misread.
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    /** A 12-character code like "K7QM-3XPA-HW9D" (about 59 bits of randomness). */
    fun newCode(random: SecureRandom = SecureRandom()): String =
        (0 until 12).map { ALPHABET[random.nextInt(ALPHABET.length)] }
            .chunked(4).joinToString("-") { it.joinToString("") }

    fun normalize(input: String): String = input.uppercase().filter { it in ALPHABET }

    fun matches(code: String?, input: String): Boolean =
        code != null && normalize(code).isNotEmpty() && normalize(code) == normalize(input)

    fun revealAt(requestedAt: Long): Long = requestedAt + WAIT_MS

    /** [now] must come from a trusted clock (network time), not the phone's adjustable clock. */
    fun canReveal(requestedAt: Long, now: Long): Boolean = requestedAt > 0 && now >= revealAt(requestedAt)

    /** While locked, the removal threshold may only go down (stricter), never up. */
    fun allowedThreshold(locked: Boolean, current: Float, requested: Float): Float =
        if (locked && requested > current) current else requested
}

package com.example.wandremote.bluetooth

import com.example.wandremote.shared.Packet

/** Pure helpers for typing text through the HID keyboard (US QWERTY layout). No Android imports. */

private const val ENTER = 0x28
private const val TAB = 0x2B

/** Unshifted punctuation: char -> usage; the shifted forms are in [SHIFTED_PUNCTUATION]. */
private val PUNCTUATION = mapOf(
    ' ' to 0x2C, '-' to 0x2D, '=' to 0x2E, '[' to 0x2F, ']' to 0x30, '\\' to 0x31,
    ';' to 0x33, '\'' to 0x34, '`' to 0x35, ',' to 0x36, '.' to 0x37, '/' to 0x38,
)

private val SHIFTED_PUNCTUATION = mapOf(
    '_' to 0x2D, '+' to 0x2E, '{' to 0x2F, '}' to 0x30, '|' to 0x31,
    ':' to 0x33, '"' to 0x34, '~' to 0x35, '<' to 0x36, '>' to 0x37, '?' to 0x38,
)

/** Shifted digit row: ! @ # $ % ^ & * ( ) for 1..9, 0. */
private const val SHIFTED_DIGITS = "!@#\$%^&*()"

/** Fallback for Romanian letters (both cedilla and comma-below forms) to their base letter. */
private val FALLBACKS = mapOf(
    'ă' to 'a', 'â' to 'a', 'î' to 'i', 'ș' to 's', 'ş' to 's', 'ț' to 't', 'ţ' to 't',
    'Ă' to 'A', 'Â' to 'A', 'Î' to 'I', 'Ș' to 'S', 'Ş' to 'S', 'Ț' to 'T', 'Ţ' to 'T',
)

/** (HID usage, needs Shift) for one character, or null when it can't be typed. */
fun hidKeystrokeFor(c: Char): Pair<Int, Boolean>? {
    val ch = FALLBACKS[c] ?: c
    return when (ch) {
        in 'a'..'z' -> (0x04 + (ch - 'a')) to false
        in 'A'..'Z' -> (0x04 + (ch - 'A')) to true
        in '1'..'9' -> (0x1E + (ch - '1')) to false
        '0' -> 0x27 to false
        '\n' -> ENTER to false
        '\t' -> TAB to false
        else -> {
            PUNCTUATION[ch]?.let { return it to false }
            SHIFTED_PUNCTUATION[ch]?.let { return it to true }
            val i = SHIFTED_DIGITS.indexOf(ch)
            if (i >= 0) (if (i == 9) 0x27 else 0x1E + i) to true else null
        }
    }
}

/** Keystrokes (usage, shift) typing [text]; characters without a mapping (and '\r') are skipped. */
fun hidKeystrokesFor(text: String): List<Pair<Int, Boolean>> = text.mapNotNull { hidKeystrokeFor(it) }

/**
 * Reassembles multi-part [Packet.Text] messages. Incomplete messages are dropped [timeoutMs] after their first part.
 * Not thread-safe (used from the HID executor thread only).
 */
class TextAssembler(
    private val timeProvider: () -> Long,
    private val timeoutMs: Long = 3000,
) {
    private class Pending(val startedAt: Long, val parts: Array<String?>)

    private val pending = HashMap<Int, Pending>()

    /** Adds a part; returns the whole message once every part has arrived, otherwise null. */
    fun add(id: Int, part: Int, count: Int, text: String): String? {
        val now = timeProvider()
        pending.values.removeAll { now - it.startedAt > timeoutMs }
        if (count <= 0 || part < 0 || part >= count) return null
        if (count == 1) {
            pending.remove(id)
            return text
        }
        var p = pending[id]
        if (p == null || p.parts.size != count) {
            p = Pending(now, arrayOfNulls(count))
            pending[id] = p
        }
        p.parts[part] = text
        if (p.parts.any { it == null }) return null
        pending.remove(id)
        return p.parts.joinToString("")
    }

    fun clear() = pending.clear()
}

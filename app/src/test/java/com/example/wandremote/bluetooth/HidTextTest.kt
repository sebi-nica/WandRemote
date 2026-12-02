package com.example.wandremote.bluetooth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HidTextTest {
    @Test
    fun lettersAndCase() {
        assertEquals(listOf(0x04 to false, 0x1D to false, 0x04 to true, 0x1D to true), hidKeystrokesFor("azAZ"))
    }

    @Test
    fun digitsAndShiftedDigits() {
        assertEquals(0x1E to false, hidKeystrokeFor('1'))
        assertEquals(0x26 to false, hidKeystrokeFor('9'))
        assertEquals(0x27 to false, hidKeystrokeFor('0'))
        assertEquals(0x1E to true, hidKeystrokeFor('!'))
        assertEquals(0x1F to true, hidKeystrokeFor('@'))
        assertEquals(0x26 to true, hidKeystrokeFor('('))
        assertEquals(0x27 to true, hidKeystrokeFor(')'))
    }

    @Test
    fun whitespaceAndPunctuation() {
        assertEquals(0x2C to false, hidKeystrokeFor(' '))
        assertEquals(0x28 to false, hidKeystrokeFor('\n'))
        assertEquals(0x2B to false, hidKeystrokeFor('\t'))
        assertEquals(0x2D to false, hidKeystrokeFor('-'))
        assertEquals(0x2D to true, hidKeystrokeFor('_'))
        assertEquals(0x2E to true, hidKeystrokeFor('+'))
        assertEquals(0x31 to false, hidKeystrokeFor('\\'))
        assertEquals(0x31 to true, hidKeystrokeFor('|'))
        assertEquals(0x34 to true, hidKeystrokeFor('"'))
        assertEquals(0x35 to true, hidKeystrokeFor('~'))
        assertEquals(0x38 to true, hidKeystrokeFor('?'))
        assertEquals(0x37 to false, hidKeystrokeFor('.'))
        assertEquals(0x36 to true, hidKeystrokeFor('<'))
    }

    @Test
    fun romanianLettersFallBackToBase() {
        assertEquals(hidKeystrokesFor("aaistAAIST"), hidKeystrokesFor("ăâișțĂÂÎȘȚ"))
        assertEquals(hidKeystrokesFor("st"), hidKeystrokesFor("şţ"))
    }

    @Test
    fun unmappableCharactersAreSkipped() {
        assertEquals(hidKeystrokesFor("ab"), hidKeystrokesFor("a€😀b\r"))
        assertEquals(emptyList<Pair<Int, Boolean>>(), hidKeystrokesFor(""))
    }

    @Test
    fun assemblerSinglePart() {
        val a = TextAssembler({ 0L })
        assertEquals("hi", a.add(1, 0, 1, "hi"))
    }

    @Test
    fun assemblerJoinsPartsInOrderEvenIfReordered() {
        val a = TextAssembler({ 0L })
        assertNull(a.add(7, 1, 3, "b"))
        assertNull(a.add(7, 2, 3, "c"))
        assertEquals("abc", a.add(7, 0, 3, "a"))
        // Completed message is gone: a repeated part starts afresh.
        assertNull(a.add(7, 0, 3, "a"))
    }

    @Test
    fun assemblerKeepsIdsSeparate() {
        val a = TextAssembler({ 0L })
        assertNull(a.add(1, 0, 2, "x"))
        assertNull(a.add(2, 0, 2, "p"))
        assertEquals("xy", a.add(1, 1, 2, "y"))
        assertEquals("pq", a.add(2, 1, 2, "q"))
    }

    @Test
    fun assemblerDropsIncompleteAfterTimeout() {
        var now = 0L
        val a = TextAssembler({ now })
        assertNull(a.add(5, 0, 2, "he"))
        now = 3001
        assertNull(a.add(5, 1, 2, "llo")) // first part expired, so this one alone is incomplete
        now = 4000
        assertEquals("ab", a.also { it.add(6, 0, 2, "a") }.add(6, 1, 2, "b"))
    }

    @Test
    fun assemblerWithinTimeoutCompletes() {
        var now = 0L
        val a = TextAssembler({ now })
        assertNull(a.add(5, 0, 2, "he"))
        now = 2900
        assertEquals("hello", a.add(5, 1, 2, "llo"))
    }

    @Test
    fun assemblerIgnoresInvalidParts() {
        val a = TextAssembler({ 0L })
        assertNull(a.add(1, 2, 2, "x"))
        assertNull(a.add(1, 0, 0, "x"))
    }
}

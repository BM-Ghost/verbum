package com.verbum.core.common.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ScriptureReferenceResolverTest {

    @Test
    fun resolvesSingleRange() {
        val segments = ScriptureReferenceResolver.resolveScriptureSegments("Luke 1:26-28")
        assertEquals(1, segments.size)
        assertEquals("Luke", segments[0].bookName)
        assertEquals(1, segments[0].chapter)
        assertEquals(listOf(26, 27, 28), segments[0].verses)
        assertEquals("Luke 1:26-28", segments[0].label)
    }

    @Test
    fun resolvesCommaContinuationIntoSeparateSegments() {
        val segments = ScriptureReferenceResolver.resolveScriptureSegments("Luke 1:26-28, 38")
        assertEquals(2, segments.size)
        assertEquals(listOf(26, 27, 28), segments[0].verses)
        assertEquals(listOf(38), segments[1].verses)
        assertEquals("1:38", segments[1].shortLabel)
    }

    @Test
    fun resolvesCrossBookSemicolonReference() {
        val segments = ScriptureReferenceResolver.resolveScriptureSegments("John 19:1; Isaiah 53:4-5")
        assertEquals(2, segments.size)
        assertEquals("John", segments[0].bookName)
        assertEquals(19, segments[0].chapter)
        assertEquals(listOf(1), segments[0].verses)
        assertEquals("Isaiah", segments[1].bookName)
        assertEquals(53, segments[1].chapter)
        assertEquals(listOf(4, 5), segments[1].verses)
    }

    @Test
    fun stripsAlternatePsalmNumbering() {
        val segments = ScriptureReferenceResolver.resolveScriptureSegments("Psalm 22 (23):1-6")
        assertEquals(1, segments.size)
        assertEquals("Psalms", segments[0].bookName)
        assertEquals(22, segments[0].chapter)
        assertEquals(listOf(1, 2, 3, 4, 5, 6), segments[0].verses)
    }

    @Test
    fun groupsOrderedLocationsPreservingOrder() {
        val locations = listOf(
            VerseLocation(49, "Luke", 1, 26),
            VerseLocation(49, "Luke", 1, 27),
            VerseLocation(49, "Luke", 1, 28),
            VerseLocation(49, "Luke", 1, 38),
            VerseLocation(29, "Isaiah", 53, 4),
            VerseLocation(29, "Isaiah", 53, 5),
        )
        val segments = ScriptureTargetSegment.fromOrderedLocations(locations)
        assertEquals(3, segments.size)
        assertEquals("Luke 1:26-28", segments[0].label)
        assertEquals("Luke 1:38", segments[1].label)
        assertEquals("Isaiah 53:4-5", segments[2].label)
    }
}

package com.verbum.feature.bible.domain

import com.verbum.feature.bible.data.BibleRepository
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class SearchBibleUseCaseTest {

    private val useCase = SearchBibleUseCase(mockk<BibleRepository>(relaxed = true))

    @Test
    fun parsesCommaAndSemicolonMultiReferences() {
        val multi1 = useCase.parseMultiReference("Luke 1:26-28, 38")
        assertNotNull(multi1)
        assertEquals(2, multi1!!.refs.size)
        assertEquals("Luke", multi1.refs[0].book)
        assertEquals(1, multi1.refs[0].chapter)
        assertEquals(26, multi1.refs[0].verseStart)
        assertEquals(28, multi1.refs[0].verseEnd)
        assertEquals("Luke", multi1.refs[1].book)
        assertEquals(1, multi1.refs[1].chapter)
        assertEquals(38, multi1.refs[1].verseStart)

        val multi2 = useCase.parseMultiReference("John 19:1; Isaiah 53:4-5")
        assertNotNull(multi2)
        assertEquals(2, multi2!!.refs.size)
        assertEquals("John", multi2.refs[0].book)
        assertEquals("Isaiah", multi2.refs[1].book)
        assertEquals(53, multi2.refs[1].chapter)
        assertEquals(4, multi2.refs[1].verseStart)
        assertEquals(5, multi2.refs[1].verseEnd)
    }

    @Test
    fun parsesLectionaryPsalmAndDeuterocanonicalBooks() {
        val multi = useCase.parseMultiReference("Ps 25(24):4-5ab, 6")
        assertNotNull(multi)
        assertEquals(2, multi!!.refs.size)
        assertEquals("Psalms", multi.refs[0].book)
        assertEquals(25, multi.refs[0].chapter)
        assertEquals(4, multi.refs[0].verseStart)
        assertEquals(5, multi.refs[0].verseEnd)
        assertEquals(6, multi.refs[1].verseStart)

        val sirach = useCase.parseReference("Sir 2:1-5")
        assertNotNull(sirach)
        assertEquals("Sirach", sirach!!.book)
    }

    @Test
    fun parsesInReaderShorthandRanges() {
        val vRange = useCase.parseInReaderShorthand("16-20", currentChapter = 3)
        assertNotNull(vRange)
        assertEquals(3, vRange!!.chapter)
        assertEquals(listOf(16, 17, 18, 19, 20), vRange.verses)

        val chRange = useCase.parseInReaderShorthand("3:16-18", currentChapter = 1)
        assertNotNull(chRange)
        assertEquals(3, chRange!!.chapter)
        assertEquals(listOf(16, 17, 18), chRange.verses)
    }
}

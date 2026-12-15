package com.verbum.core.network.service

import com.verbum.core.common.model.MissalReadingType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class DailyReadingsServiceTest {

    @Test
    fun formatsEuropeanReferencesCleanly() {
        assertEquals("Num 24:2-7, 15-17a", DailyReadingsService.formatReference("Num 24,2-7.15-17a."))
        assertEquals("Ps 25:4-5ab, 6", DailyReadingsService.formatReference("Ps 25(24),4-5ab.6."))
    }

    @Test
    fun parsesEvangelizoXmlPayload() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <evangelizo>
                <litugic_t>Wednesday of the 3rd Week of Easter</litugic_t>
                <saint>Saint Catherine of Siena</saint>
                <reading_text1_st>Acts 8,1b-8.</reading_text1_st>
                <reading_text1_lt>Acts of the Apostles 8,1b-8.</reading_text1_lt>
                <reading_text1>There broke out a severe persecution of the Church in Jerusalem.</reading_text1>
                <reading_gospel_st>Jn 6,35-40.</reading_gospel_st>
                <reading_gospel_lt>Holy Gospel according to John 6,35-40.</reading_gospel_lt>
                <reading_gospel>Jesus said to the crowds: I am the bread of life.</reading_gospel>
                <comment_t>The Bread of Eternal Life</comment_t>
                <comment_a>Saint Augustine</comment_a>
                <comment>Come to him and be enlightened.</comment>
            </evangelizo>
        """.trimIndent().toByteArray()

        val payload = DailyReadingsService.parseXmlPayload("2026-04-29", xml)
        assertEquals("Wednesday of the 3rd Week of Easter", payload.liturgicalTitle)
        assertEquals("Saint Catherine of Siena", payload.saint)
        assertEquals(2, payload.readings.size)
        assertEquals(MissalReadingType.FIRST_READING, payload.readings[0].type)
        assertEquals("Acts 8:1b-8", payload.readings[0].reference)
        assertEquals(MissalReadingType.GOSPEL, payload.readings[1].type)
        assertEquals("Jn 6:35-40", payload.readings[1].reference)
        assertNotNull(payload.commentary)
        assertEquals("Saint Augustine", payload.commentary?.author)
    }
}

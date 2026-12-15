package com.verbum.feature.bible.domain

import com.verbum.feature.bible.data.BibleRepository
import com.verbum.feature.bible.domain.model.Verse
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class InReaderNav(
    val chapter: Int,
    val verseStart: Int?,
    val verseEnd: Int?,
) {
    val verse: Int? get() = verseStart
    val verses: List<Int>
        get() {
            val start = verseStart ?: return emptyList()
            val end = max(start, verseEnd ?: start)
            return (start..min(end, start + 60)).toList()
        }
}

/**
 * Smart Bible search that understands:
 * - Single & multi-part Scripture references: "John 3:16", "Luke 1:26-28, 38", "Luke 1:26-28, 2:7",
 *   "John 19:1; Isaiah 53:4-5", "Ps 25(24):4-5ab, 6", "1 Cor 13:4-7"
 * - Concatenated: "Genesis1 2" -> Genesis 1:2, "1cor13:4" -> 1 Cor 13:4
 * - Fuzzy book names: "Genoasis 2 1" -> Genesis 2:1, "Phillipians 4" -> Philippians 4
 * - Catholic 73-book canon including deuterocanonical books
 * - Word/phrase search
 */
class SearchBibleUseCase @Inject constructor(
    private val repository: BibleRepository,
) {
    suspend operator fun invoke(query: String): List<Verse> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()

        // 1. Multi-reference (comma or semicolon separated, including continuations)
        val multiRef = parseMultiReference(trimmed)
        if (multiRef != null) {
            val allVerses = mutableListOf<Verse>()
            for (ref in multiRef.refs) {
                val results = repository.searchByReference(
                    bookQuery = ref.book,
                    chapter = ref.chapter,
                    verseStart = ref.verseStart,
                    verseEnd = ref.verseEnd,
                )
                allVerses.addAll(results)
            }
            if (allVerses.isNotEmpty()) return allVerses
        }

        // 2. Single reference
        val ref = parseReference(trimmed)
        if (ref != null) {
            val results = repository.searchByReference(
                bookQuery = ref.book,
                chapter = ref.chapter,
                verseStart = ref.verseStart,
                verseEnd = ref.verseEnd,
            )
            if (results.isNotEmpty()) return results
        }

        // 3. Full-text search
        return repository.searchVerses(trimmed)
    }

    fun parseInReaderShorthand(query: String, currentChapter: Int): InReaderNav? {
        val s = normalizeReferenceInput(query)
        if (s.isEmpty()) return null

        // Plain verse number ("16")
        s.toIntOrNull()?.takeIf { it >= 1 }?.let { v ->
            return InReaderNav(currentChapter, v, v)
        }

        // Plain verse range in current chapter ("16-20")
        verseRangeRegex.matchEntire(s)?.let { m ->
            val start = m.groupValues[1].toIntOrNull() ?: return null
            val end = m.groupValues[2].toIntOrNull() ?: start
            if (start >= 1) return InReaderNav(currentChapter, start, max(start, end))
        }

        // Chapter + verse or range ("3:16", "3:16-20", "3.16", "3 16")
        val m = chapterVerseShorthandRegex.matchEntire(s) ?: return null
        val ch = m.groupValues[1].toIntOrNull() ?: return null
        val vStart = m.groupValues[2].toIntOrNull() ?: return null
        val vEnd = m.groupValues[3].toIntOrNull()?.let { max(vStart, it) } ?: vStart
        return InReaderNav(ch, vStart, vEnd)
    }

    internal fun parseMultiReference(input: String): MultiScriptureRef? {
        val normalized = normalizeReferenceInput(input)
        val parts = normalized
            .split(',', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (parts.size <= 1) return null

        val refs = mutableListOf<ScriptureRef>()
        var lastBook: String? = null
        var lastChapter: Int? = null

        for (part in parts) {
            val full = parseReference(part)
            if (full != null) {
                refs.add(full)
                lastBook = full.book
                lastChapter = full.chapter
                continue
            }
            val book = lastBook
            if (book != null) {
                val chCont = parseChapterVerseSegment(part)
                if (chCont != null) {
                    lastChapter = chCont.first
                    refs.add(ScriptureRef(book, chCont.first, chCont.second, chCont.third))
                    continue
                }
            }
            val chapter = lastChapter
            if (book != null && chapter != null) {
                val verseCont = parseVerseSegment(part)
                if (verseCont != null) {
                    refs.add(ScriptureRef(book, chapter, verseCont.first, verseCont.second))
                }
            }
        }

        return if (refs.isNotEmpty()) MultiScriptureRef(refs) else null
    }

    internal fun parseReference(input: String): ScriptureRef? {
        val s = normalizeReferenceInput(input)
        val match = singleRefRegex.matchEntire(s) ?: return null

        val bookRaw = match.groupValues[1].trim()
        val chapter = match.groupValues[2].toIntOrNull() ?: return null
        val verseStart = match.groupValues[3].toIntOrNull()
        val verseEnd = match.groupValues[4].toIntOrNull()

        val resolvedBook = fuzzyResolveBook(bookRaw) ?: bookRaw
        return ScriptureRef(
            book = resolvedBook,
            chapter = chapter,
            verseStart = verseStart,
            verseEnd = verseEnd ?: verseStart,
        )
    }

    private fun parseChapterVerseSegment(segment: String): Triple<Int, Int, Int>? {
        val m = chapterColonVerseRegex.matchEntire(segment.trim()) ?: return null
        val chapter = m.groupValues[1].toIntOrNull() ?: return null
        val start = m.groupValues[2].toIntOrNull() ?: return null
        if (chapter < 1 || start < 1) return null
        val end = m.groupValues[3].toIntOrNull()?.let { max(start, it) } ?: start
        return Triple(chapter, start, end)
    }

    private fun parseVerseSegment(segment: String): Pair<Int, Int>? {
        val clean = segment.trim()
        clean.toIntOrNull()?.takeIf { it >= 1 }?.let { return it to it }
        val m = verseRangeRegex.matchEntire(clean) ?: return null
        val start = m.groupValues[1].toIntOrNull() ?: return null
        val end = m.groupValues[2].toIntOrNull() ?: return null
        if (start < 1) return null
        return start to max(start, end)
    }

    internal fun fuzzyResolveBook(input: String): String? {
        val q = input.trim().lowercase()

        BOOK_ALIASES.entries.firstOrNull { (_, aliases) ->
            aliases.any { it.equals(q, ignoreCase = true) }
        }?.key?.let { return it }

        if (q.length >= 3) {
            BOOK_ALIASES.entries.firstOrNull { (_, aliases) ->
                aliases.any { alias ->
                    alias.length >= q.length && alias.startsWith(q, ignoreCase = true)
                }
            }?.key?.let { return it }
        }

        val threshold = when {
            q.length <= 3 -> 1
            q.length <= 5 -> 2
            else -> 3
        }
        var bestBook: String? = null
        var bestDist = Int.MAX_VALUE

        for ((book, aliases) in BOOK_ALIASES) {
            for (alias in aliases) {
                if (abs(alias.length - q.length) > threshold + 1) continue
                val dist = levenshtein(q, alias.lowercase())
                if (dist < bestDist && dist <= threshold) {
                    bestDist = dist
                    bestBook = book
                }
            }
        }
        return bestBook
    }

    private fun levenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j
        for (i in 1..m) {
            for (j in 1..n) {
                dp[i][j] = if (a[i - 1] == b[j - 1]) {
                    dp[i - 1][j - 1]
                } else {
                    1 + min(dp[i - 1][j - 1], min(dp[i - 1][j], dp[i][j - 1]))
                }
            }
        }
        return dp[m][n]
    }

    internal data class ScriptureRef(
        val book: String,
        val chapter: Int,
        val verseStart: Int?,
        val verseEnd: Int?,
    )

    internal data class MultiScriptureRef(
        val refs: List<ScriptureRef>,
    )

    companion object {
        private val altPsalmRegex = Regex("""\(\d+\)""")
        private val verseSuffixRegex = Regex("""(\d+)[a-zA-Z]+""")
        private val multiSpaceRegex = Regex("""\s+""")
        private val singleRefRegex = Regex(
            """^(\d?\s*[A-Za-z]+(?:\s+[A-Za-z]+){0,2})\s*(\d+)(?:[\s:.]\s*(\d+)(?:\s*[-–—]\s*(\d+))?)?$"""
        )
        private val chapterColonVerseRegex = Regex("""^(\d+)\s*:\s*(\d+)(?:\s*[-–—]\s*(\d+))?$""")
        private val chapterVerseShorthandRegex = Regex("""^(\d+)\s*[:\s.]\s*(\d+)(?:\s*[-–—]\s*(\d+))?$""")
        private val verseRangeRegex = Regex("""^(\d+)\s*[-–—]\s*(\d+)$""")

        internal fun normalizeReferenceInput(input: String): String =
            input
                .trim()
                .replace(altPsalmRegex, "")
                .replace(verseSuffixRegex, "$1")
                .replace(multiSpaceRegex, " ")
                .trim('.', ' ')

        val BOOK_ALIASES: Map<String, List<String>> = mapOf(
            "Genesis" to listOf("genesis", "gen", "ge", "gn"),
            "Exodus" to listOf("exodus", "exod", "exo", "ex"),
            "Leviticus" to listOf("leviticus", "lev", "le", "lv"),
            "Numbers" to listOf("numbers", "num", "nu", "nb", "nm"),
            "Deuteronomy" to listOf("deuteronomy", "deut", "deu", "dt"),
            "Joshua" to listOf("joshua", "josh", "jos"),
            "Judges" to listOf("judges", "judg", "jdg", "jgs"),
            "Ruth" to listOf("ruth", "ru"),
            "1 Samuel" to listOf("1 samuel", "1samuel", "1sam", "1sa", "1 sm", "1sm"),
            "2 Samuel" to listOf("2 samuel", "2samuel", "2sam", "2sa", "2 sm", "2sm"),
            "1 Kings" to listOf("1 kings", "1kings", "1ki", "1kgs", "1 kgs"),
            "2 Kings" to listOf("2 kings", "2kings", "2ki", "2kgs", "2 kgs"),
            "1 Chronicles" to listOf("1 chronicles", "1chronicles", "1chr", "1ch", "1chron", "1 chr"),
            "2 Chronicles" to listOf("2 chronicles", "2chronicles", "2chr", "2ch", "2chron", "2 chr"),
            "Ezra" to listOf("ezra", "ezr", "ez"),
            "Nehemiah" to listOf("nehemiah", "neh", "ne"),
            "Tobit" to listOf("tobit", "tob", "tb"),
            "Judith" to listOf("judith", "jdt"),
            "Esther" to listOf("esther", "est", "esth"),
            "1 Maccabees" to listOf("1 maccabees", "1maccabees", "1 macc", "1macc", "1 mc", "1mc"),
            "2 Maccabees" to listOf("2 maccabees", "2maccabees", "2 macc", "2macc", "2 mc", "2mc"),
            "Job" to listOf("job", "jb"),
            "Psalms" to listOf("psalms", "psalm", "ps", "psa"),
            "Proverbs" to listOf("proverbs", "prov", "pro", "prv"),
            "Ecclesiastes" to listOf("ecclesiastes", "eccl", "ecc", "qoh"),
            "Song of Songs" to listOf("song of songs", "song of solomon", "song", "sos", "cant", "sg"),
            "Wisdom" to listOf("wisdom", "wis"),
            "Sirach" to listOf("sirach", "sir", "ecclesiasticus"),
            "Isaiah" to listOf("isaiah", "isa", "is"),
            "Jeremiah" to listOf("jeremiah", "jer", "je"),
            "Lamentations" to listOf("lamentations", "lam", "la"),
            "Baruch" to listOf("baruch", "bar"),
            "Ezekiel" to listOf("ezekiel", "ezek", "eze", "ez"),
            "Daniel" to listOf("daniel", "dan", "da", "dn"),
            "Hosea" to listOf("hosea", "hos", "ho"),
            "Joel" to listOf("joel", "jl"),
            "Amos" to listOf("amos", "am"),
            "Obadiah" to listOf("obadiah", "obad", "ob"),
            "Jonah" to listOf("jonah", "jon"),
            "Micah" to listOf("micah", "mic", "mi"),
            "Nahum" to listOf("nahum", "nah", "na"),
            "Habakkuk" to listOf("habakkuk", "hab", "hb"),
            "Zephaniah" to listOf("zephaniah", "zeph", "zep"),
            "Haggai" to listOf("haggai", "hag", "hg"),
            "Zechariah" to listOf("zechariah", "zech", "zec"),
            "Malachi" to listOf("malachi", "mal"),
            "Matthew" to listOf("matthew", "matt", "mat", "mt"),
            "Mark" to listOf("mark", "mk", "mar"),
            "Luke" to listOf("luke", "lk", "luk"),
            "John" to listOf("john", "jn", "joh"),
            "Acts" to listOf("acts", "act", "ac"),
            "Romans" to listOf("romans", "rom", "ro"),
            "1 Corinthians" to listOf("1 corinthians", "1corinthians", "1cor", "1co"),
            "2 Corinthians" to listOf("2 corinthians", "2corinthians", "2cor", "2co"),
            "Galatians" to listOf("galatians", "gal", "ga"),
            "Ephesians" to listOf("ephesians", "eph"),
            "Philippians" to listOf("philippians", "phil"),
            "Colossians" to listOf("colossians", "col"),
            "1 Thessalonians" to listOf("1 thessalonians", "1thessalonians", "1thess", "1th"),
            "2 Thessalonians" to listOf("2 thessalonians", "2thessalonians", "2thess", "2th"),
            "1 Timothy" to listOf("1 timothy", "1timothy", "1tim", "1ti", "1 tm", "1tm"),
            "2 Timothy" to listOf("2 timothy", "2timothy", "2tim", "2ti", "2 tm", "2tm"),
            "Titus" to listOf("titus", "tit"),
            "Philemon" to listOf("philemon", "phlm", "phm"),
            "Hebrews" to listOf("hebrews", "heb"),
            "James" to listOf("james", "jas", "jm"),
            "1 Peter" to listOf("1 peter", "1peter", "1pet", "1pe", "1 pt", "1pt"),
            "2 Peter" to listOf("2 peter", "2peter", "2pet", "2pe", "2 pt", "2pt"),
            "1 John" to listOf("1 john", "1john", "1jn", "1jo"),
            "2 John" to listOf("2 john", "2john", "2jn", "2jo"),
            "3 John" to listOf("3 john", "3john", "3jn", "3jo"),
            "Jude" to listOf("jude", "jud"),
            "Revelation" to listOf("revelation", "rev", "re", "apoc", "apocalypse", "rv"),
        )
    }
}

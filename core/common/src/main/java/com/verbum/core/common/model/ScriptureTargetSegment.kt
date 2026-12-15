package com.verbum.core.common.model

import java.io.Serializable

/**
 * Lightweight 73-book Catholic canon entry usable across all modules without DB queries.
 */
data class CanonBook(
    val id: Int,
    val name: String,
    val abbreviation: String,
    val isOldTestament: Boolean,
    val totalChapters: Int,
)

/**
 * A single contiguous verse or verse range within a Bible chapter (e.g., `Luke 1:26-28` or `Luke 1:38`).
 * Multi-part Scripture references like `Luke 1:26-28, 38` or `John 19:1; Isaiah 53:4-5`
 * resolve into an ordered list of [ScriptureTargetSegment] steps so the reader highlights
 * the active passage first and lets the user step forward/backward cleanly.
 */
data class ScriptureTargetSegment(
    val bookId: Int,
    val bookName: String,
    val chapter: Int,
    val verses: List<Int>,
) : Serializable {

    val id: String
        get() = "${bookId}_${chapter}_${verses.firstOrNull() ?: 0}_${verses.lastOrNull() ?: 0}"

    val firstVerse: Int
        get() = verses.firstOrNull() ?: 1

    val label: String
        get() {
            val first = verses.firstOrNull() ?: return "$bookName $chapter"
            val last = verses.lastOrNull()
            return if (last != null && last > first) {
                "$bookName $chapter:$first-$last"
            } else {
                "$bookName $chapter:$first"
            }
        }

    val shortLabel: String
        get() {
            val first = verses.firstOrNull() ?: return "$bookName $chapter"
            val last = verses.lastOrNull()
            return if (last != null && last > first) {
                "$chapter:$first-$last"
            } else {
                "$chapter:$first"
            }
        }

    companion object {
        private const val serialVersionUID: Long = 1L

        /**
         * Groups an unsorted or non-contiguous list of verse numbers in a single chapter into
         * ordered contiguous [ScriptureTargetSegment] steps (e.g. `[26, 27, 28, 38]` -> `[26-28, 38]`).
         */
        fun grouped(bookId: Int, bookName: String, chapter: Int, verses: List<Int>): List<ScriptureTargetSegment> {
            val sorted = verses.toSet().sorted()
            if (sorted.isEmpty()) {
                return listOf(ScriptureTargetSegment(bookId, bookName, chapter, listOf(1)))
            }
            val segments = mutableListOf<ScriptureTargetSegment>()
            var runStart = sorted.first()
            var runPrev = sorted.first()
            for (v in sorted.drop(1)) {
                if (v == runPrev + 1) {
                    runPrev = v
                } else {
                    segments.add(ScriptureTargetSegment(bookId, bookName, chapter, (runStart..runPrev).toList()))
                    runStart = v
                    runPrev = v
                }
            }
            segments.add(ScriptureTargetSegment(bookId, bookName, chapter, (runStart..runPrev).toList()))
            return segments
        }

        /**
         * Groups an ordered list of `(bookId, bookName, chapter, verseNumber)` tuples into contiguous
         * segments while preserving original order.
         */
        fun fromOrderedLocations(
            items: List<VerseLocation>,
        ): List<ScriptureTargetSegment> {
            if (items.isEmpty()) return emptyList()
            val result = mutableListOf<ScriptureTargetSegment>()
            var runBookId = items.first().bookId
            var runBookName = items.first().bookName
            var runChapter = items.first().chapter
            val runVerses = mutableListOf(items.first().verseNumber)

            for (v in items.drop(1)) {
                val last = runVerses.lastOrNull() ?: -1
                when {
                    v.bookId == runBookId && v.chapter == runChapter && v.verseNumber == last + 1 -> {
                        runVerses.add(v.verseNumber)
                    }
                    v.bookId == runBookId && v.chapter == runChapter && v.verseNumber == last -> {
                        continue
                    }
                    else -> {
                        result.add(ScriptureTargetSegment(runBookId, runBookName, runChapter, runVerses.toList()))
                        runBookId = v.bookId
                        runBookName = v.bookName
                        runChapter = v.chapter
                        runVerses.clear()
                        runVerses.add(v.verseNumber)
                    }
                }
            }
            result.add(ScriptureTargetSegment(runBookId, runBookName, runChapter, runVerses.toList()))
            return result
        }
    }
}

data class VerseLocation(
    val bookId: Int,
    val bookName: String,
    val chapter: Int,
    val verseNumber: Int,
)

/**
 * Pure, offline Scripture reference resolver backed by the 73-book Catholic canon.
 * Supports single ranges (`Luke 1:26-38`), comma continuations (`Luke 1:26-28, 38`),
 * chapter continuations (`Luke 1:26-28, 2:7`), cross-book clauses (`John 19:1; Isaiah 53:4-5`),
 * and alternate Septuagint psalm numbers (`Psalm 22 (23):1-6`).
 */
object ScriptureReferenceResolver {

    val allBooks: List<CanonBook> = listOf(
        // Old Testament (46 books — Catholic Canon)
        CanonBook(1, "Genesis", "Gn", true, 50),
        CanonBook(2, "Exodus", "Ex", true, 40),
        CanonBook(3, "Leviticus", "Lv", true, 27),
        CanonBook(4, "Numbers", "Nm", true, 36),
        CanonBook(5, "Deuteronomy", "Dt", true, 34),
        CanonBook(6, "Joshua", "Jos", true, 24),
        CanonBook(7, "Judges", "Jgs", true, 21),
        CanonBook(8, "Ruth", "Ru", true, 4),
        CanonBook(9, "1 Samuel", "1 Sm", true, 31),
        CanonBook(10, "2 Samuel", "2 Sm", true, 24),
        CanonBook(11, "1 Kings", "1 Kgs", true, 22),
        CanonBook(12, "2 Kings", "2 Kgs", true, 25),
        CanonBook(13, "1 Chronicles", "1 Chr", true, 29),
        CanonBook(14, "2 Chronicles", "2 Chr", true, 36),
        CanonBook(15, "Ezra", "Ezr", true, 10),
        CanonBook(16, "Nehemiah", "Neh", true, 13),
        CanonBook(17, "Tobit", "Tb", true, 14),
        CanonBook(18, "Judith", "Jdt", true, 16),
        CanonBook(19, "Esther", "Est", true, 10),
        CanonBook(20, "1 Maccabees", "1 Mc", true, 16),
        CanonBook(21, "2 Maccabees", "2 Mc", true, 15),
        CanonBook(22, "Job", "Jb", true, 42),
        CanonBook(23, "Psalms", "Ps", true, 150),
        CanonBook(24, "Proverbs", "Prv", true, 31),
        CanonBook(25, "Ecclesiastes", "Eccl", true, 12),
        CanonBook(26, "Song of Songs", "Sg", true, 8),
        CanonBook(27, "Wisdom", "Wis", true, 19),
        CanonBook(28, "Sirach", "Sir", true, 51),
        CanonBook(29, "Isaiah", "Is", true, 66),
        CanonBook(30, "Jeremiah", "Jer", true, 52),
        CanonBook(31, "Lamentations", "Lam", true, 5),
        CanonBook(32, "Baruch", "Bar", true, 6),
        CanonBook(33, "Ezekiel", "Ez", true, 48),
        CanonBook(34, "Daniel", "Dn", true, 14),
        CanonBook(35, "Hosea", "Hos", true, 14),
        CanonBook(36, "Joel", "Jl", true, 4),
        CanonBook(37, "Amos", "Am", true, 9),
        CanonBook(38, "Obadiah", "Ob", true, 1),
        CanonBook(39, "Jonah", "Jon", true, 4),
        CanonBook(40, "Micah", "Mi", true, 7),
        CanonBook(41, "Nahum", "Na", true, 3),
        CanonBook(42, "Habakkuk", "Hb", true, 3),
        CanonBook(43, "Zephaniah", "Zep", true, 3),
        CanonBook(44, "Haggai", "Hg", true, 2),
        CanonBook(45, "Zechariah", "Zec", true, 14),
        CanonBook(46, "Malachi", "Mal", true, 4),
        // New Testament (27 books)
        CanonBook(47, "Matthew", "Mt", false, 28),
        CanonBook(48, "Mark", "Mk", false, 16),
        CanonBook(49, "Luke", "Lk", false, 24),
        CanonBook(50, "John", "Jn", false, 21),
        CanonBook(51, "Acts", "Acts", false, 28),
        CanonBook(52, "Romans", "Rom", false, 16),
        CanonBook(53, "1 Corinthians", "1 Cor", false, 16),
        CanonBook(54, "2 Corinthians", "2 Cor", false, 13),
        CanonBook(55, "Galatians", "Gal", false, 6),
        CanonBook(56, "Ephesians", "Eph", false, 6),
        CanonBook(57, "Philippians", "Phil", false, 4),
        CanonBook(58, "Colossians", "Col", false, 4),
        CanonBook(59, "1 Thessalonians", "1 Thes", false, 5),
        CanonBook(60, "2 Thessalonians", "2 Thes", false, 3),
        CanonBook(61, "1 Timothy", "1 Tm", false, 6),
        CanonBook(62, "2 Timothy", "2 Tm", false, 4),
        CanonBook(63, "Titus", "Ti", false, 3),
        CanonBook(64, "Philemon", "Phlm", false, 1),
        CanonBook(65, "Hebrews", "Heb", false, 13),
        CanonBook(66, "James", "Jas", false, 5),
        CanonBook(67, "1 Peter", "1 Pt", false, 5),
        CanonBook(68, "2 Peter", "2 Pt", false, 3),
        CanonBook(69, "1 John", "1 Jn", false, 5),
        CanonBook(70, "2 John", "2 Jn", false, 1),
        CanonBook(71, "3 John", "3 Jn", false, 1),
        CanonBook(72, "Jude", "Jude", false, 1),
        CanonBook(73, "Revelation", "Rv", false, 22),
    )

    val booksById: Map<Int, CanonBook> = allBooks.associateBy { it.id }

    private val abbreviationMap: Map<String, String> = mapOf(
        "gn" to "Genesis", "gen" to "Genesis",
        "ex" to "Exodus", "exod" to "Exodus",
        "lv" to "Leviticus", "lev" to "Leviticus",
        "nm" to "Numbers", "num" to "Numbers",
        "dt" to "Deuteronomy", "deut" to "Deuteronomy",
        "jos" to "Joshua", "josh" to "Joshua",
        "jgs" to "Judges", "judg" to "Judges",
        "ru" to "Ruth", "rth" to "Ruth",
        "1 sm" to "1 Samuel", "1 sam" to "1 Samuel",
        "2 sm" to "2 Samuel", "2 sam" to "2 Samuel",
        "1 kgs" to "1 Kings", "2 kgs" to "2 Kings",
        "1 chr" to "1 Chronicles", "2 chr" to "2 Chronicles",
        "ezr" to "Ezra", "neh" to "Nehemiah",
        "tb" to "Tobit", "tob" to "Tobit",
        "jdt" to "Judith", "est" to "Esther",
        "1 mc" to "1 Maccabees", "1 macc" to "1 Maccabees",
        "2 mc" to "2 Maccabees", "2 macc" to "2 Maccabees",
        "jb" to "Job", "job" to "Job",
        "ps" to "Psalms", "psa" to "Psalms", "psalm" to "Psalms", "psalms" to "Psalms",
        "prv" to "Proverbs", "prov" to "Proverbs",
        "eccl" to "Ecclesiastes", "qoh" to "Ecclesiastes",
        "sg" to "Song of Songs", "song" to "Song of Songs", "song of solomon" to "Song of Songs", "cant" to "Song of Songs",
        "wis" to "Wisdom", "sir" to "Sirach", "ecclesiasticus" to "Sirach",
        "is" to "Isaiah", "isa" to "Isaiah",
        "jer" to "Jeremiah", "lam" to "Lamentations",
        "bar" to "Baruch", "ez" to "Ezekiel", "ezek" to "Ezekiel",
        "dn" to "Daniel", "dan" to "Daniel",
        "hos" to "Hosea", "jl" to "Joel", "am" to "Amos",
        "ob" to "Obadiah", "jon" to "Jonah", "mi" to "Micah", "mic" to "Micah",
        "na" to "Nahum", "hb" to "Habakkuk", "hab" to "Habakkuk",
        "zep" to "Zephaniah", "zeph" to "Zephaniah",
        "hg" to "Haggai", "hag" to "Haggai",
        "zec" to "Zechariah", "zech" to "Zechariah",
        "mal" to "Malachi",
        "mt" to "Matthew", "matt" to "Matthew",
        "mk" to "Mark", "mrk" to "Mark",
        "lk" to "Luke", "luk" to "Luke",
        "jn" to "John", "joh" to "John",
        "acts" to "Acts", "act" to "Acts",
        "rom" to "Romans", "rm" to "Romans",
        "1 cor" to "1 Corinthians", "2 cor" to "2 Corinthians",
        "gal" to "Galatians", "eph" to "Ephesians",
        "phil" to "Philippians", "php" to "Philippians",
        "col" to "Colossians",
        "1 thes" to "1 Thessalonians", "1 thess" to "1 Thessalonians",
        "2 thes" to "2 Thessalonians", "2 thess" to "2 Thessalonians",
        "1 tm" to "1 Timothy", "1 tim" to "1 Timothy",
        "2 tm" to "2 Timothy", "2 tim" to "2 Timothy",
        "ti" to "Titus", "tit" to "Titus",
        "phlm" to "Philemon", "heb" to "Hebrews",
        "jas" to "James", "jm" to "James",
        "1 pt" to "1 Peter", "1 pet" to "1 Peter",
        "2 pt" to "2 Peter", "2 pet" to "2 Peter",
        "1 jn" to "1 John", "2 jn" to "2 John", "3 jn" to "3 John",
        "jude" to "Jude",
        "rv" to "Revelation", "rev" to "Revelation", "apoc" to "Revelation", "apocalypse" to "Revelation",
    )

    private val fullClauseRegex = Regex("""^((?:[1-3]\s+)?[A-Za-z][A-Za-z\s\.]+?)\s+(\d+)(?::(\d+)[a-z]?(?:\s*-\s*(\d+)[a-z]?)?)?$""")
    private val chapterVerseRegex = Regex("""^(\d+):(\d+)[a-z]?(?:\s*-\s*(\d+)[a-z]?)?$""")
    private val verseOnlyRegex = Regex("""^(\d+)[a-z]?(?:\s*-\s*(\d+)[a-z]?)?$""")
    private val altPsalmRegex = Regex("""\s*\(\d+\)""")

    fun resolveBookName(fromReference: String): String? {
        val trimmed = fromReference.trim()
        if (trimmed.isEmpty()) return null

        val tokens = trimmed.split(Regex("\\s+"))
        if (tokens.isEmpty()) return null

        val bookPrefix = if (tokens.size >= 2 && tokens[0] in setOf("1", "2", "3", "I", "II", "III")) {
            val num = when (tokens[0]) {
                "I" -> "1"
                "II" -> "2"
                "III" -> "3"
                else -> tokens[0]
            }
            "$num ${tokens[1]}"
        } else {
            tokens[0]
        }

        val cleaned = bookPrefix.trim('.', ',', ';', ':').lowercase()
        abbreviationMap[cleaned]?.let { return it }

        allBooks.firstOrNull {
            it.name.equals(cleaned, ignoreCase = true) || it.abbreviation.equals(cleaned, ignoreCase = true)
        }?.let { return it.name }

        if (cleaned.length >= 3) {
            allBooks.firstOrNull { it.name.lowercase().startsWith(cleaned) }?.let { return it.name }
        }
        return null
    }

    fun resolveScriptureSegments(reference: String): List<ScriptureTargetSegment> {
        val normalized = reference
            .trim()
            .replace("\u2013", "-")
            .replace("\u2014", "-")
            .replace(altPsalmRegex, "")
            .trim()
        if (normalized.isEmpty()) return emptyList()

        val segments = mutableListOf<ScriptureTargetSegment>()
        var lastBook: CanonBook? = null
        var lastChapter: Int? = null

        val semicolonClauses = normalized.split(";").map { it.trim() }.filter { it.isNotEmpty() }
        for (clause in semicolonClauses) {
            val commaParts = clause.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            for (part in commaParts) {
                val parsedFull = parseFullClause(part)
                if (parsedFull != null) {
                    lastBook = parsedFull.first
                    lastChapter = parsedFull.second
                    val verses = parsedFull.third.ifEmpty { listOf(1) }
                    segments.add(
                        ScriptureTargetSegment(
                            bookId = parsedFull.first.id,
                            bookName = parsedFull.first.name,
                            chapter = parsedFull.second,
                            verses = verses,
                        )
                    )
                    continue
                }
                val currentBook = lastBook
                if (currentBook != null) {
                    val chVerse = parseChapterVerseOnly(part, currentBook)
                    if (chVerse != null) {
                        lastChapter = chVerse.first
                        segments.add(
                            ScriptureTargetSegment(
                                bookId = currentBook.id,
                                bookName = currentBook.name,
                                chapter = chVerse.first,
                                verses = chVerse.second,
                            )
                        )
                        continue
                    }
                }
                val currentChapter = lastChapter
                if (currentBook != null && currentChapter != null) {
                    val verseRange = parseVerseOnly(part)
                    if (verseRange != null) {
                        segments.add(
                            ScriptureTargetSegment(
                                bookId = currentBook.id,
                                bookName = currentBook.name,
                                chapter = currentChapter,
                                verses = verseRange,
                            )
                        )
                    }
                }
            }
        }
        return segments
    }

    private fun parseFullClause(text: String): Triple<CanonBook, Int, List<Int>>? {
        val match = fullClauseRegex.matchEntire(text) ?: return null
        val rawBook = match.groupValues[1].trim(' ', '.').lowercase()
        val rawChapter = match.groupValues[2].toIntOrNull() ?: return null

        val book = when {
            rawBook == "psalm" || rawBook == "ps" || rawBook == "psa" -> allBooks.firstOrNull { it.name == "Psalms" }
            else -> allBooks.firstOrNull {
                it.name.equals(rawBook, ignoreCase = true) || it.abbreviation.equals(rawBook, ignoreCase = true)
            } ?: resolveBookName("$rawBook 1")?.let { resolved ->
                allBooks.firstOrNull { it.name.equals(resolved, ignoreCase = true) }
            } ?: allBooks.firstOrNull { rawBook.length >= 3 && it.name.lowercase().startsWith(rawBook) }
        } ?: return null

        val safeChapter = rawChapter.coerceIn(1, book.totalChapters)
        val startVerse = match.groupValues[3].toIntOrNull()
        val endVerse = match.groupValues[4].toIntOrNull()
        val verses = when {
            startVerse != null && endVerse != null && endVerse >= startVerse ->
                (startVerse..minOf(endVerse, startVerse + 60)).toList()
            startVerse != null -> listOf(startVerse)
            else -> emptyList()
        }
        return Triple(book, safeChapter, verses)
    }

    private fun parseChapterVerseOnly(text: String, book: CanonBook): Pair<Int, List<Int>>? {
        val match = chapterVerseRegex.matchEntire(text) ?: return null
        val rawChapter = match.groupValues[1].toIntOrNull() ?: return null
        val startVerse = match.groupValues[2].toIntOrNull() ?: return null
        val endVerse = match.groupValues[3].toIntOrNull()
        val safeChapter = rawChapter.coerceIn(1, book.totalChapters)
        val verses = if (endVerse != null && endVerse >= startVerse) {
            (startVerse..minOf(endVerse, startVerse + 60)).toList()
        } else {
            listOf(startVerse)
        }
        return safeChapter to verses
    }

    private fun parseVerseOnly(text: String): List<Int>? {
        val match = verseOnlyRegex.matchEntire(text) ?: return null
        val startVerse = match.groupValues[1].toIntOrNull() ?: return null
        val endVerse = match.groupValues[2].toIntOrNull()
        return if (endVerse != null && endVerse >= startVerse) {
            (startVerse..minOf(endVerse, startVerse + 60)).toList()
        } else {
            listOf(startVerse)
        }
    }
}

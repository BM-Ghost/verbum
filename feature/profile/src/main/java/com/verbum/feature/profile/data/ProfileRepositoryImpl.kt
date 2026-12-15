package com.verbum.feature.profile.data

import android.content.Context
import com.verbum.core.common.model.ScriptureReferenceResolver
import com.verbum.core.database.dao.BibleDao
import com.verbum.core.database.dao.BookmarkDao
import com.verbum.core.database.dao.ReadingHistoryDao
import com.verbum.feature.profile.domain.model.ProfileStats
import com.verbum.feature.profile.domain.model.SavedBookmarkItem
import com.verbum.feature.profile.domain.model.UserProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class ProfileRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context,
    private val bookmarkDao: BookmarkDao,
    private val readingHistoryDao: ReadingHistoryDao,
    private val bibleDao: BibleDao,
) : ProfileRepository {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override suspend fun getProfile(): UserProfile {
        val displayName = prefs.getString(KEY_DISPLAY_NAME, null)?.takeIf { it.isNotBlank() } ?: "Pilgrim"
        val bio = prefs.getString(KEY_BIO, null) ?: "Seeking Christ in Scripture, liturgy, and daily prayer."
        val parish = prefs.getString(KEY_PARISH, null)?.takeIf { it.isNotBlank() }
        val favoriteVerse = prefs.getString(KEY_FAVORITE_VERSE, null)?.takeIf { it.isNotBlank() }
            ?: "In the beginning was the Word, and the Word was with God, and the Word was God. — John 1:1"
        val joined = prefs.getLong(KEY_JOINED_DATE, 0L).let { stored ->
            if (stored > 0L) stored else System.currentTimeMillis().also {
                prefs.edit().putLong(KEY_JOINED_DATE, it).apply()
            }
        }
        val stats = getStats("local")

        return UserProfile(
            id = "local",
            displayName = displayName,
            bio = bio,
            parish = parish,
            favoriteVerse = favoriteVerse,
            postsCount = stats.totalReadings,
            joinedDate = joined,
            readingStreak = stats.readingStreak,
            bookmarksCount = stats.bookmarks,
        )
    }

    override suspend fun getStats(userId: String): ProfileStats {
        val bookmarkCount = runCatching { bookmarkDao.getBookmarkCount() }.getOrDefault(0)
        val history = runCatching { readingHistoryDao.getRecentHistoryImmediate(limit = 500) }.getOrDefault(emptyList())
        val uniqueChapters = history.map { "${it.bookId}_${it.chapter}" }.toSet().size
        val streak = runCatching { readingHistoryDao.getReadingStreak() }.getOrDefault(0)

        return ProfileStats(
            totalReadings = uniqueChapters,
            readingStreak = streak,
            bookmarks = bookmarkCount,
            reflectionsPosted = 0,
        )
    }

    override suspend fun getSavedBookmarks(): List<SavedBookmarkItem> {
        val bookmarks = runCatching { bookmarkDao.getAllBookmarks().first() }.getOrDefault(emptyList())
        val booksById = ScriptureReferenceResolver.booksById
        return bookmarks.mapNotNull { entry ->
            val bookName = booksById[entry.bookId]?.name ?: return@mapNotNull null
            val text = runCatching {
                bibleDao.getExactVerse(entry.bookId, entry.chapter, entry.verse, "en")?.text
                    ?: bibleDao.getExactVerse(entry.bookId, entry.chapter, entry.verse, "la")?.text
            }.getOrNull().orEmpty()
            SavedBookmarkItem(
                bookId = entry.bookId,
                bookName = bookName,
                chapter = entry.chapter,
                verse = entry.verse,
                text = text,
            )
        }
    }

    override suspend fun updateProfile(profile: UserProfile) {
        prefs.edit()
            .putString(KEY_DISPLAY_NAME, profile.displayName.trim().ifBlank { "Pilgrim" })
            .putString(KEY_BIO, profile.bio.trim())
            .putString(KEY_PARISH, profile.parish?.trim().orEmpty())
            .putString(KEY_FAVORITE_VERSE, profile.favoriteVerse?.trim().orEmpty())
            .apply()
    }

    override suspend fun signOut() {
        // Local offline profile; no remote session to clear.
    }

    private companion object {
        const val PREFS_NAME = "verbum_local_profile_prefs"
        const val KEY_DISPLAY_NAME = "display_name"
        const val KEY_BIO = "bio"
        const val KEY_PARISH = "parish"
        const val KEY_FAVORITE_VERSE = "favorite_verse"
        const val KEY_JOINED_DATE = "joined_date"
    }
}

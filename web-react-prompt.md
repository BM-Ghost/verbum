# Verbum Web React Component Generation Prompt

## Context
Verbum is a Catholic faith formation app with a sophisticated liturgical design system. We need to extract web-compatible React components that maintain Instagram's familiar social shell/UX while preserving Verbum's unique sacred aesthetic and liturgical theming.

## Current Android Architecture (Reference)
- **Tech Stack**: Kotlin + Jetpack Compose + Material 3
- **Modules**: app/, core/ (common, ui, network, database), feature/ (bible, missal, prayer, community, ai-verbum, auth, calendar)
- **Design System**: Liturgical theme engine with 6 seasons, each with unique color palettes

## Instagram Shell Requirements
The web version should feel familiar to Instagram users with these UX patterns:

### Navigation & Layout
- **Bottom Navigation Bar** (mobile) / **Sidebar Navigation** (desktop)
  - Home feed
  - Search/Explore
  - Create post
  - Community feed
  - Profile

- **Top Bar**
  - Logo/brand on left
  - Search bar (desktop) / Icons (mobile)
  - Notification, DM, Profile icons on right

### Social Feed Components (Instagram-style)
1. **Post Card** - Similar to Instagram's post layout
   - User avatar + username + timestamp + more options
   - Content (text/image/video)
   - Action bar (heart/Amen, comment, share, bookmark)
   - Engagement counts (amen count, comment count)
   - Caption/reaction text

2. **Story/Reflection**
   - Circular avatar with colored ring
   - Tap to view full reflection
   - Swipe navigation

3. **Create Post Modal**
   - Image/video upload
   - Caption input
   - Tag verse reference
   - Share options

## Web React Components to Generate

### 1. Core UI Components (Preserving Verbum Design)

#### LiturgicalThemeProvider
```typescript
// Theme provider that adapts colors based on liturgical season
// Should accept:
// - season: 'ADVENT' | 'CHRISTMAS' | 'LENT' | 'EASTER' | 'PENTECOST' | 'ORDINARY_TIME'
// - darkMode: boolean
// Returns Material UI or styled-components theme object
```

**Color Palettes** (preserve exactly from Android):
- **Advent**: Deep purple (#6A1B9A) + soft glow lilac
- **Christmas**: Royal gold (#BF8C00) + warm gold
- **Lent**: Deep violet (#4A148C) + muted plum
- **Easter**: Resurrection gold (#E6B800) + purity white
- **Pentecost**: Sacred red (#C62828) + fire orange
- **Ordinary Time**: Living green (#2E7D32) + growth green

#### Typography System
```typescript
// Font families (use web equivalents):
// - Headings/Display: Cinzel (Google Fonts)
// - Body: EB Garamond (Google Fonts)
// - Scripture: Crimson Text (Google Fonts)
// - UI/Labels: Inter (Google Fonts)
```

#### Spacing & Shapes
```typescript
// Spacing scale: 2px, 4px, 8px, 16px, 24px, 32px, 48px
// Border radius: 4px, 8px, 12px, 16px, 24px
// Elevation: 2px, 4px, 8px
```

### 2. Feature Components (Instagram-style with Verbum branding)

#### CommunityPostCard (Instagram Post Style)
```typescript
interface CommunityPostCardProps {
  authorName: string;
  authorAvatar: string;
  timeAgo: string;
  verseReference?: string;
  reflectionText: string;
  imageUrl?: string;
  amenCount: number;
  commentCount: number;
  isAmened: boolean;
  isBookmarked: boolean;
  onAmenClick: () => void;
  onCommentClick: () => void;
  onShareClick: () => void;
  onBookmarkClick: () => void;
  onAuthorClick: () => void;
}

// Layout (Instagram-style):
// Header: Avatar + Username + Time + More menu (...)
// Content: Image/video + Caption + Verse reference badge
// Action bar: Heart (filled/outline) + Comment + Share + Bookmark
// Footer: "X Amen" + "Y comments" + timestamp
```

#### VerseCard (Preserve sacred presentation)
```typescript
interface VerseCardProps {
  bookName: string;
  chapter: number;
  verseNumber: number;
  verseText: string;
  isBookmarked: boolean;
  onBookmarkClick: () => void;
  onShareClick: () => void;
  onAskAiClick: () => void;
  highlightColor?: string;
}

// Layout:
// Card with subtle shadow
// Reference (primary color)
// Verse number (superscript) + text (Crimson Text, italic)
// Action icons: Bookmark, Share, AI spark
```

#### MissalReadingCard
```typescript
interface MissalReadingCardProps {
  readingLabel: string; // "FIRST READING", "GOSPEL", etc.
  reference: string;
  text: string;
}

// Layout:
// Reading label (primary color, uppercase, letter-spacing)
// Reference (title style)
// Text (ScriptureTypography.verseText - Crimson Text)
```

#### LiturgicalSeasonBanner
```typescript
interface LiturgicalSeasonBannerProps {
  season: LiturgicalSeason;
  dateLabel: string;
  seasonSubtitle: string;
}

// Layout:
// Calendar icon + date
// Season name (headline)
// Season subtitle (italic)
// Background: primaryContainer with seasonal gradient
```

### 3. Navigation Components (Instagram-style)

#### BottomNavigation (Mobile)
```typescript
// 5 icons: Home, Search, Create, Community, Profile
// Active indicator (liturgical primary color)
// Minimal design, similar to Instagram
```

#### SidebarNavigation (Desktop)
```typescript
// Left sidebar with:
// Logo (Verbum Dei)
// Navigation items with icons
// Liturgical season indicator
// User profile at bottom
```

#### TopBar
```typescript
// Logo on left
// Search bar (desktop only)
// Notification, DM, Profile icons on right
// Season indicator (optional)
```

### 4. Home Feed Components

#### HeroCard (Season + Verse of the Day)
```typescript
interface HeroCardProps {
  season: LiturgicalSeason;
  verseOfDay: {
    text: string;
    reference: string;
  };
  seasonEmoji: string;
  seasonGreeting: string;
}

// Layout:
// Radial gradient background (seasonal)
// Season badge (emoji + name + greeting)
// Divider
// "VERSE OF THE DAY" label
// Verse text (italic, Crimson Text)
// Reference
```

#### TodaysMassCard
```typescript
interface TodaysMassCardProps {
  title: string;
  firstReading: string;
  gospel: string;
  onClick: () => void;
}

// Layout:
// Building icon + "TODAY'S MASS" label
// Title
- First reading (book icon)
- Gospel (open book icon)
// Gradient background
// Hover state with scale effect
```

#### DailyPrayerCard
```typescript
// Similar size to Continue Reading card
// Prayer icon + "Daily Prayer"
// Season-specific preview
```

#### ContinueReadingCard
```typescript
interface ContinueReadingCardProps {
  bookName: string;
  chapter: number;
  lastVerse: number;
  onClick: () => void;
}

// Layout:
// Book icon
// "Continue Reading"
// Reference
// Progress indicator
```

### 5. Additional Components

#### AiChatBubble
```typescript
interface AiChatBubbleProps {
  isUser: boolean;
  message: string;
  timestamp: string;
}

// User: right-aligned, primary color
// AI: left-aligned, surface color
// Markdown support for scripture references
```

#### CreatePostModal
```typescript
// Instagram-style creation modal
// Image/video upload area
// Caption textarea
// Verse reference tagger
// Share button
```

#### ProfileScreen
```typescript
// Instagram profile layout:
// Avatar + username + bio
// Stats: Posts, Reflections, Amens
// Grid of posts/reflections
// Seasonal accent colors
```

## API Layer & Data Access

### REST API Endpoints (Backend - to be implemented)

**IMPORTANT**: The Android app uses a **local-first seeding strategy**. The Bible is NOT fetched verse-by-verse via API. Instead:
1. Full Bible is downloaded as a bulk file (CSV/JSON) on first load
2. Stored locally (Room on Android, IndexedDB on web)
3. All verse queries are local database operations
4. Optional bulk refresh endpoint to update the full Bible

```typescript
// Base URL: https://api.verbum.app/v1

// ── Bible Data Endpoints (Bulk Download - Primary Source)
GET    /bible/download/drc?format=json (Full English DRC Bible - ~31K verses)
GET    /bible/download/vulgate?format=json (Full Latin Vulgate - 73 books)
GET    /bible/download/cross-references?format=json (Cross-reference data)
GET    /bible/download/books?format=json (Book metadata - 73 Catholic books)

// ── Bible Data Endpoints (Optional - for dynamic updates if needed)
GET    /bible/books
GET    /bible/books/:id
GET    /bible/books/:id/chapters
GET    /bible/verses?bookId=:bookId&chapter=:chapter&language=:language
GET    /bible/verses/search?q=:query&language=:language&limit=:limit
GET    /bible/verses/reference?book=:book&chapter=:chapter&verseStart=:verseStart&verseEnd=:verseEnd
GET    /bible/cross-references?bookId=:bookId&chapter=:chapter&verse=:verse&limit=:limit
GET    /bible/languages

// ── Missal/Liturgy Endpoints
GET    /missal/readings/:date (YYYY-MM-DD format)
GET    /missal/verse-of-the-day
GET    /missal/calendar (liturgical calendar data)

// ── AI Chat Endpoints
POST   /ai/chat
POST   /ai/verse-explanation
POST   /ai/reflection-guide

// ── Community Endpoints
GET    /community/feed?page=:page&size=:size
POST   /community/posts
GET    /community/posts/:id
DELETE /community/posts/:id
POST   /community/posts/:id/amen
DELETE /community/posts/:id/amen
GET    /community/posts/:id/comments
POST   /community/posts/:id/comments

// ── User Endpoints
GET    /users/:id
GET    /users/me (current user profile)
PATCH  /users/me (update profile)
POST   /users/:id/follow
DELETE /users/:id/follow
GET    /users/:id/followers
GET    /users/:id/following

// ── Bible Study Groups
GET    /groups
GET    /groups/:id
POST   /groups
POST   /groups/:id/join
DELETE /groups/:id/join
GET    /groups/:id/members
POST   /groups/:id/discussions
```

### Data Models (TypeScript interfaces)

```typescript
// ── Bible Models
export interface BibleBook {
  id: number;
  name: string;
  abbreviation: string;
  testament: 'OLD' | 'NEW';
  totalChapters: number;
  orderIndex: number;
}

export interface BibleLanguage {
  code: string;
  displayName: string;
}

export interface Verse {
  bookId: number;
  bookName: string;
  chapter: number;
  verseNumber: number;
  text: string;
  languageCode: string;
  isBookmarked?: boolean;
  highlightColor?: string;
  note?: string;
}

export interface BibleCrossReference {
  fromBookId: number;
  fromChapter: number;
  fromVerse: number;
  toBookId: number;
  toBookName: string;
  toChapter: number;
  toVerseStart: number;
  toVerseEnd: number;
  votes: number;
}

export interface Bookmark {
  id: string;
  bookId: number;
  chapter: number;
  verse: number;
  createdAt: string;
  note?: string;
}

export interface ReadingPosition {
  bookId: number;
  chapter: number;
  lastVerse: number;
  timestamp: string;
}

// ── Missal Models
export interface MissalReadings {
  date: string;
  liturgicalSeason: string;
  feast: string;
  color: string;
  readings: {
    firstReading?: Reading;
    psalm?: Reading;
    secondReading?: Reading;
    gospel: Reading;
  };
}

export interface Reading {
  citation: string;
  text: string;
  reference: string;
}

export interface VerseOfTheDay {
  text: string;
  reference: string;
  date: string;
}

// ── Community Models
export interface CommunityPost {
  id: string;
  authorId: string;
  authorName: string;
  authorAvatar: string;
  text: string;
  verseReference?: string;
  imageUrl?: string;
  amenCount: number;
  commentCount: number;
  isAmenedByUser: boolean;
  createdAt: string;
}

export interface Comment {
  id: string;
  postId: string;
  authorId: string;
  authorName: string;
  authorAvatar: string;
  text: string;
  createdAt: string;
}

// ── AI Models
export interface AiChatMessage {
  role: 'user' | 'assistant';
  content: string;
  timestamp: string;
}

export interface AiChatRequest {
  message: string;
  context?: {
    verseReference?: string;
    topic?: string;
  };
}

export interface AiChatResponse {
  message: string;
  relatedVerses?: Verse[];
}

// ── User Models
export interface UserProfile {
  id: string;
  username: string;
  displayName: string;
  avatar: string;
  bio?: string;
  followerCount: number;
  followingCount: number;
  postCount: number;
  isFollowing?: boolean;
}
```

### Repository Pattern Implementation (Local-First with Bulk Download)

```typescript
// src/lib/api/bibleRepository.ts
import { apiClient } from './apiClient';
import { localStorage } from '../storage/indexedDB';
import { BibleBook, Verse, BibleCrossReference, Bookmark, ReadingPosition } from '../types';

class BibleRepository {
  private chapterCache = new Map<string, Verse[]>();
  private isSeeded = false;

  // ── Bulk Download & Seeding (Primary Data Source) ──

  /**
   * Download and seed the full Bible from bulk API
   * This should be called on app first launch or when updating
   */
  async seedBibleFromOnline(): Promise<{ englishCount: number; latinCount: number }> {
    try {
      // Download book metadata
      const booksResponse = await apiClient.get<BibleBook[]>('/bible/download/books?format=json');
      const books = booksResponse.data;
      await localStorage.cacheBooks(books);

      // Download English DRC Bible (bulk)
      const englishResponse = await apiClient.get<Verse[]>('/bible/download/drc?format=json');
      const englishVerses = englishResponse.data;
      await localStorage.cacheVerses(englishVerses);

      // Download Latin Vulgate (bulk - optional)
      let latinCount = 0;
      try {
        const latinResponse = await apiClient.get<Verse[]>('/bible/download/vulgate?format=json');
        const latinVerses = latinResponse.data;
        await localStorage.cacheVerses(latinVerses);
        latinCount = latinVerses.length;
      } catch (e) {
        console.warn('Latin Bible download failed, continuing without it');
      }

      // Download cross-references
      const crossRefResponse = await apiClient.get<BibleCrossReference[]>('/bible/download/cross-references?format=json');
      const crossRefs = crossRefResponse.data;
      await localStorage.cacheCrossReferences(crossRefs);

      this.isSeeded = true;
      localStorage.setItem('bibleAssetVersion', '1.0'); // Track version

      return {
        englishCount: englishVerses.length,
        latinCount
      };
    } catch (error) {
      console.error('Failed to seed Bible from online:', error);
      throw error;
    }
  }

  /**
   * Ensure Bible is seeded (from local assets or online)
   * Call this on app bootstrap
   */
  async ensureSeeded(): Promise<void> {
    if (this.isSeeded) return;

    const version = localStorage.getItem('bibleAssetVersion');
    const currentVersion = '1.0';

    if (version === currentVersion) {
      // Already seeded, check if data exists
      const books = await localStorage.getCachedBooks();
      if (books.length > 0) {
        this.isSeeded = true;
        return;
      }
    }

    // Try to seed from local assets (JSON files in public/ folder)
    try {
      await this.seedFromLocalAssets();
    } catch (e) {
      console.warn('Local assets seeding failed, falling back to online:', e);
      // Fallback to online download
      await this.seedBibleFromOnline();
    }
  }

  /**
   * Seed Bible from local assets (public/bible/*.json)
   * Used for offline-first initial load
   */
  private async seedFromLocalAssets(): Promise<void> {
    const booksResponse = await fetch('/bible/books.json');
    const books = await booksResponse.json();
    await localStorage.cacheBooks(books);

    const versesResponse = await fetch('/bible/drc.json');
    const verses = await versesResponse.json();
    await localStorage.cacheVerses(verses);

    const crossRefResponse = await fetch('/bible/cross-references.json');
    const crossRefs = await crossRefResponse.json();
    await localStorage.cacheCrossReferences(crossRefs);

    this.isSeeded = true;
    localStorage.setItem('bibleAssetVersion', '1.0');
  }

  // ── Local Database Queries (IndexedDB) ──

  // Get all Bible books (from IndexedDB)
  async getAllBooks(): Promise<BibleBook[]> {
    await this.ensureSeeded();
    return localStorage.getCachedBooks();
  }

  // Get verses for a specific chapter (from IndexedDB with caching)
  async getVerses(bookId: number, chapter: number, language: string = 'en'): Promise<Verse[]> {
    await this.ensureSeeded();
    
    const cacheKey = `${language}:${bookId}:${chapter}`;
    
    if (this.chapterCache.has(cacheKey)) {
      return this.chapterCache.get(cacheKey)!;
    }

    // Query IndexedDB
    const verses = await localStorage.getCachedVerses(bookId, chapter, language);
    
    // Fallback to English if selected language not available
    if (verses.length === 0 && language !== 'en') {
      const englishVerses = await localStorage.getCachedVerses(bookId, chapter, 'en');
      this.chapterCache.set(cacheKey, englishVerses);
      return englishVerses;
    }

    this.chapterCache.set(cacheKey, verses);
    return verses;
  }

  // Get paginated verses (for infinite scroll)
  async getPagedVerses(
    bookId: number,
    chapter: number,
    page: number = 0,
    pageSize: number = 50,
    language: string = 'en'
  ): Promise<{ verses: Verse[]; hasMore: boolean }> {
    const allVerses = await this.getVerses(bookId, chapter, language);
    const start = page * pageSize;
    const verses = allVerses.slice(start, start + pageSize);
    
    return {
      verses,
      hasMore: start + pageSize < allVerses.length
    };
  }

  // Search verses by text (IndexedDB full-text search)
  async searchVerses(query: string, language: string = 'en', limit: number = 50): Promise<Verse[]> {
    await this.ensureSeeded();
    
    // For multi-word search, split and filter
    const words = query.trim().split(/\s+/).filter(w => w.length >= 2);
    
    if (words.length <= 1) {
      // Single word: use IndexedDB search (if indexed) or filter in memory
      const allVerses = await localStorage.getAllVerses(language);
      return allVerses
        .filter(v => v.text.toLowerCase().includes(query.toLowerCase()))
        .slice(0, limit);
    }

    // Multi-word: search first word, then filter
    const allVerses = await localStorage.getAllVerses(language);
    const primaryResults = allVerses.filter(v => 
      v.text.toLowerCase().includes(words[0].toLowerCase())
    );
    
    return primaryResults
      .filter(v => words.every(w => v.text.toLowerCase().includes(w.toLowerCase())))
      .slice(0, limit);
  }

  // Search verses by reference (e.g., "John 3:16-18")
  async searchByReference(
    book: string,
    chapter: number,
    verseStart?: number,
    verseEnd?: number,
    language: string = 'en'
  ): Promise<Verse[]> {
    await this.ensureSeeded();
    
    const books = await this.getAllBooks();
    const bookEntity = books.find(b => 
      b.name.toLowerCase() === book.toLowerCase() ||
      b.abbreviation.toLowerCase() === book.toLowerCase()
    );

    if (!bookEntity) return [];

    if (verseStart !== undefined && verseEnd !== undefined && verseEnd > verseStart) {
      // Range: e.g., "John 3:16-18"
      const allVerses = await this.getVerses(bookEntity.id, chapter, language);
      return allVerses.filter(v => v.verseNumber >= verseStart && v.verseNumber <= verseEnd);
    } else if (verseStart !== undefined) {
      // Single verse: e.g., "John 3:16"
      const allVerses = await this.getVerses(bookEntity.id, chapter, language);
      return allVerses.filter(v => v.verseNumber === verseStart);
    } else {
      // Whole chapter: e.g., "John 3"
      return this.getVerses(bookEntity.id, chapter, language);
    }
  }

  // Get cross-references for a verse (from IndexedDB)
  async getCrossReferences(
    bookId: number,
    chapter: number,
    verse: number,
    limit: number = 20
  ): Promise<BibleCrossReference[]> {
    await this.ensureSeeded();
    return localStorage.getCachedCrossReferences(bookId, chapter, verse, limit);
  }

  // Toggle bookmark (API call + local cache)
  async toggleBookmark(bookId: number, chapter: number, verse: number): Promise<void> {
    // Check if bookmark exists locally
    const bookmarks = await this.getBookmarks();
    const existing = bookmarks.find(b => 
      b.bookId === bookId && b.chapter === chapter && b.verse === verse
    );

    if (existing) {
      await apiClient.delete(`/bible/bookmarks/${existing.id}`);
      await localStorage.removeBookmark(existing.id);
    } else {
      const response = await apiClient.post<Bookmark>('/bible/bookmarks', { bookId, chapter, verse });
      await localStorage.cacheBookmark(response.data);
    }
  }

  // Get user's bookmarks (API call)
  async getBookmarks(): Promise<Bookmark[]> {
    const response = await apiClient.get<Bookmark[]>('/bible/bookmarks');
    return response.data;
  }

  // Get chapter count for a book (from IndexedDB)
  async getChapterCount(bookId: number, language: string = 'en'): Promise<number> {
    await this.ensureSeeded();
    const verses = await localStorage.getCachedVerses(bookId, 1, language); // Get first chapter to check
    if (verses.length === 0) return 0;
    
    // Calculate max chapter from all verses
    const allVerses = await localStorage.getAllVersesByBook(bookId, language);
    const chapters = new Set(allVerses.map(v => v.chapter));
    return chapters.size;
  }

  // Get available languages (from IndexedDB)
  async getAvailableLanguages(): Promise<BibleLanguage[]> {
    await this.ensureSeeded();
    const languages = await localStorage.getAvailableLanguages();
    return languages.map(code => ({
      code,
      displayName: code === 'en' ? 'English' : code === 'la' ? 'Latin' : code.charAt(0).toUpperCase() + code.slice(1)
    }));
  }

  // Record reading position (API call)
  async recordReadingPosition(bookId: number, chapter: number, verse: number): Promise<void> {
    await apiClient.post('/bible/reading-history', { bookId, chapter, lastVerse: verse });
  }

  // Get last reading position (API call)
  async getLastReadPosition(): Promise<ReadingPosition | null> {
    const response = await apiClient.get<ReadingPosition>('/bible/reading-history');
    return response.data;
  }

  // Clear cache
  clearCache(): void {
    this.chapterCache.clear();
  }
}

export const bibleRepository = new BibleRepository();
```

### Database Schema (for Backend Reference)

The backend should implement these database tables matching the Android Room entities:

```sql
-- Bible Books
CREATE TABLE bible_books (
  id INTEGER PRIMARY KEY,
  name TEXT NOT NULL,
  abbreviation TEXT NOT NULL UNIQUE,
  testament TEXT NOT NULL, -- 'OT' or 'NT'
  totalChapters INTEGER NOT NULL,
  orderIndex INTEGER NOT NULL
);

-- Bible Verses
CREATE TABLE bible_verses (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  bookId INTEGER NOT NULL,
  chapter INTEGER NOT NULL,
  verse INTEGER NOT NULL,
  text TEXT NOT NULL,
  languageCode TEXT NOT NULL, -- 'en', 'la', etc.
  FOREIGN KEY (bookId) REFERENCES bible_books(id)
);

CREATE INDEX idx_verses_book_chapter ON bible_verses(bookId, chapter, languageCode);
CREATE INDEX idx_verses_language ON bible_verses(languageCode);
CREATE INDEX idx_verses_search ON bible_verses(text COLLATE NOCASE);

-- Cross References
CREATE TABLE bible_cross_references (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  fromBookId INTEGER NOT NULL,
  fromChapter INTEGER NOT NULL,
  fromVerse INTEGER NOT NULL,
  toBookId INTEGER NOT NULL,
  toChapter INTEGER NOT NULL,
  toVerseStart INTEGER NOT NULL,
  toVerseEnd INTEGER NOT NULL,
  votes INTEGER DEFAULT 0,
  FOREIGN KEY (fromBookId) REFERENCES bible_books(id),
  FOREIGN KEY (toBookId) REFERENCES bible_books(id)
);

CREATE INDEX idx_cross_refs_from ON bible_cross_references(fromBookId, fromChapter, fromVerse);

-- Bookmarks
CREATE TABLE bookmarks (
  id TEXT PRIMARY KEY,
  userId TEXT NOT NULL,
  bookId INTEGER NOT NULL,
  chapter INTEGER NOT NULL,
  verse INTEGER NOT NULL,
  note TEXT,
  createdAt DATETIME DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (bookId) REFERENCES bible_books(id)
);

CREATE INDEX idx_bookmarks_user ON bookmarks(userId);

-- Reading History
CREATE TABLE reading_history (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  userId TEXT NOT NULL,
  bookId INTEGER NOT NULL,
  chapter INTEGER NOT NULL,
  lastVerse INTEGER NOT NULL,
  timestamp DATETIME DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (bookId) REFERENCES bible_books(id)
);

CREATE INDEX idx_reading_history_user ON reading_history(userId);

-- Community Posts
CREATE TABLE community_posts (
  id TEXT PRIMARY KEY,
  authorId TEXT NOT NULL,
  text TEXT NOT NULL,
  verseReference TEXT,
  imageUrl TEXT,
  amenCount INTEGER DEFAULT 0,
  commentCount INTEGER DEFAULT 0,
  createdAt DATETIME DEFAULT CURRENT_TIMESTAMP
);

-- Post Amen (Likes)
CREATE TABLE post_amens (
  id TEXT PRIMARY KEY,
  postId TEXT NOT NULL,
  userId TEXT NOT NULL,
  createdAt DATETIME DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (postId) REFERENCES community_posts(id),
  UNIQUE(postId, userId)
);

-- Comments
CREATE TABLE comments (
  id TEXT PRIMARY KEY,
  postId TEXT NOT NULL,
  authorId TEXT NOT NULL,
  text TEXT NOT NULL,
  createdAt DATETIME DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (postId) REFERENCES community_posts(id)
);

-- Users
CREATE TABLE users (
  id TEXT PRIMARY KEY,
  username TEXT UNIQUE NOT NULL,
  displayName TEXT NOT NULL,
  avatar TEXT,
  bio TEXT,
  createdAt DATETIME DEFAULT CURRENT_TIMESTAMP
);

-- Follows
CREATE TABLE follows (
  followerId TEXT NOT NULL,
  followingId TEXT NOT NULL,
  createdAt DATETIME DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (followerId, followingId),
  FOREIGN KEY (followerId) REFERENCES users(id),
  FOREIGN KEY (followingId) REFERENCES users(id)
);
```

### API Client Setup

```typescript
// src/lib/api/apiClient.ts
import axios, { AxiosInstance, AxiosError } from 'axios';

const apiClient: AxiosInstance = axios.create({
  baseURL: process.env.NEXT_PUBLIC_API_URL || 'https://api.verbum.app/v1',
  timeout: 10000,
  headers: {
    'Content-Type': 'application/json',
  },
});

// Request interceptor - add auth token
apiClient.interceptors.request.use((config) => {
  const token = localStorage.getItem('authToken');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// Response interceptor - handle errors
apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    if (error.response?.status === 401) {
      // Redirect to login or refresh token
      window.location.href = '/auth/login';
    }
    return Promise.reject(error);
  }
);

export { apiClient };
```

### Local Storage Strategy (IndexedDB for offline-first)

```typescript
// src/lib/storage/indexedDB.ts
import { openDB, DBSchema, IDBPDatabase } from 'idb';
import { BibleBook, Verse, BibleCrossReference, Bookmark } from '../types';

interface VerbumDB extends DBSchema {
  books: {
    key: number;
    value: BibleBook;
  };
  verses: {
    key: string; // `${language}:${bookId}:${chapter}:${verse}`
    value: Verse;
    indexes: {
      'by-book-chapter': [number, number];
      'by-language': string;
      'by-book': number;
    };
  };
  crossReferences: {
    key: string; // `${fromBookId}:${fromChapter}:${fromVerse}:${toBookId}:${toChapter}:${toVerseStart}`
    value: BibleCrossReference;
    indexes: {
      'from-reference': [number, number, number];
    };
  };
  bookmarks: {
    key: string;
    value: Bookmark;
  };
  readingHistory: {
    key: string;
    value: ReadingPosition;
  };
  metadata: {
    key: string;
    value: any;
  };
}

class LocalStorage {
  private db: IDBPDatabase<VerbumDB> | null = null;

  async init() {
    this.db = await openDB<VerbumDB>('verbum-db', 1, {
      upgrade(db) {
        // Books store
        db.createObjectStore('books');

        // Verses store with indexes
        const verseStore = db.createObjectStore('verses');
        verseStore.createIndex('by-book-chapter', ['bookId', 'chapter']);
        verseStore.createIndex('by-language', 'languageCode');
        verseStore.createIndex('by-book', 'bookId');

        // Cross-references store
        const crossRefStore = db.createObjectStore('crossReferences');
        crossRefStore.createIndex('from-reference', ['fromBookId', 'fromChapter', 'fromVerse']);

        // User data stores
        db.createObjectStore('bookmarks');
        db.createObjectStore('readingHistory');
        db.createObjectStore('metadata');
      },
    });
  }

  // ── Books ──
  async cacheBooks(books: BibleBook[]): Promise<void> {
    if (!this.db) await this.init();
    const tx = this.db!.transaction('books', 'readwrite');
    await Promise.all(books.map(book => tx.store.put(book)));
    await tx.done;
  }

  async getCachedBooks(): Promise<BibleBook[]> {
    if (!this.db) await this.init();
    return this.db!.getAll('books');
  }

  // ── Verses ──
  async cacheVerses(verses: Verse[]): Promise<void> {
    if (!this.db) await this.init();
    const tx = this.db!.transaction('verses', 'readwrite');
    
    // Batch insert in chunks to avoid blocking
    const BATCH_SIZE = 1000;
    for (let i = 0; i < verses.length; i += BATCH_SIZE) {
      const batch = verses.slice(i, i + BATCH_SIZE);
      await Promise.all(batch.map(verse => 
        tx.store.put(verse, `${verse.languageCode}:${verse.bookId}:${verse.chapter}:${verse.verseNumber}`)
      ));
    }
    
    await tx.done;
  }

  async getCachedVerses(bookId: number, chapter: number, language: string): Promise<Verse[]> {
    if (!this.db) await this.init();
    return this.db!.getAllFromIndex('verses', 'by-book-chapter', [bookId, chapter])
      .then(verses => verses.filter(v => v.languageCode === language));
  }

  async getAllVerses(language: string): Promise<Verse[]> {
    if (!this.db) await this.init();
    return this.db!.getAllFromIndex('verses', 'by-language', language);
  }

  async getAllVersesByBook(bookId: number, language: string): Promise<Verse[]> {
    if (!this.db) await this.init();
    const allVerses = await this.db!.getAllFromIndex('verses', 'by-book', bookId);
    return allVerses.filter(v => v.languageCode === language);
  }

  async getAvailableLanguages(): Promise<string[]> {
    if (!this.db) await this.init();
    const verses = await this.db!.getAll('verses');
    const languages = new Set(verses.map(v => v.languageCode));
    return Array.from(languages);
  }

  // ── Cross References ──
  async cacheCrossReferences(references: BibleCrossReference[]): Promise<void> {
    if (!this.db) await this.init();
    const tx = this.db!.transaction('crossReferences', 'readwrite');
    
    const BATCH_SIZE = 1000;
    for (let i = 0; i < references.length; i += BATCH_SIZE) {
      const batch = references.slice(i, i + BATCH_SIZE);
      await Promise.all(batch.map(ref => 
        tx.store.put(ref, `${ref.fromBookId}:${ref.fromChapter}:${ref.fromVerse}:${ref.toBookId}:${ref.toChapter}:${ref.toVerseStart}`)
      ));
    }
    
    await tx.done;
  }

  async getCachedCrossReferences(
    bookId: number,
    chapter: number,
    verse: number,
    limit: number = 20
  ): Promise<BibleCrossReference[]> {
    if (!this.db) await this.init();
    const refs = await this.db!.getAllFromIndex('crossReferences', 'from-reference', [bookId, chapter, verse]);
    return refs
      .sort((a, b) => b.votes - a.votes) // Sort by votes descending
      .slice(0, limit);
  }

  // ── Bookmarks ──
  async cacheBookmark(bookmark: Bookmark): Promise<void> {
    if (!this.db) await this.init();
    const tx = this.db!.transaction('bookmarks', 'readwrite');
    await tx.store.put(bookmark, bookmark.id);
    await tx.done;
  }

  async removeBookmark(bookmarkId: string): Promise<void> {
    if (!this.db) await this.init();
    const tx = this.db!.transaction('bookmarks', 'readwrite');
    await tx.store.delete(bookmarkId);
    await tx.done;
  }

  // ── Metadata ──
  async setItem(key: string, value: string): Promise<void> {
    if (!this.db) await this.init();
    const tx = this.db!.transaction('metadata', 'readwrite');
    await tx.store.put(value, key);
    await tx.done;
  }

  async getItem(key: string): Promise<string | null> {
    if (!this.db) await this.init();
    const value = await this.db!.get('metadata', key);
    return value || null;
  }

  // ── Clear Cache ──
  async clearCache(): Promise<void> {
    if (!this.db) await this.init();
    const tx = this.db!.transaction(['books', 'verses', 'crossReferences'], 'readwrite');
    await tx.objectStore('books').clear();
    await tx.objectStore('verses').clear();
    await tx.objectStore('crossReferences').clear();
    await tx.done;
  }
}

export const localStorage = new LocalStorage();
```

### React Hooks for Data Access

```typescript
// src/hooks/useBibleData.ts
import { useState, useEffect, useCallback } from 'react';
import { bibleRepository } from '../lib/api/bibleRepository';
import { BibleBook, Verse } from '../types';

export function useBibleBooks() {
  const [books, setBooks] = useState<BibleBook[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    async function loadBooks() {
      try {
        setLoading(true);
        const data = await bibleRepository.getAllBooks();
        setBooks(data);
      } catch (err) {
        setError('Failed to load Bible books');
      } finally {
        setLoading(false);
      }
    }
    loadBooks();
  }, []);

  return { books, loading, error };
}

export function useVerses(bookId: number, chapter: number, language: string = 'en') {
  const [verses, setVerses] = useState<Verse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    async function loadVerses() {
      try {
        setLoading(true);
        const data = await bibleRepository.getVerses(bookId, chapter, language);
        setVerses(data);
      } catch (err) {
        setError('Failed to load verses');
      } finally {
        setLoading(false);
      }
    }
    loadVerses();
  }, [bookId, chapter, language]);

  return { verses, loading, error };
}

export function useVerseSearch() {
  const [results, setResults] = useState<Verse[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const search = useCallback(async (query: string, language: string = 'en') => {
    if (!query.trim()) {
      setResults([]);
      return;
    }

    try {
      setLoading(true);
      setError(null);
      const data = await bibleRepository.searchVerses(query, language);
      setResults(data);
    } catch (err) {
      setError('Search failed');
    } finally {
      setLoading(false);
    }
  }, []);

  return { results, loading, error, search };
}

export function useBookmarks() {
  const [bookmarks, setBookmarks] = useState<Bookmark[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    async function loadBookmarks() {
      try {
        const data = await bibleRepository.getBookmarks();
        setBookmarks(data);
      } finally {
        setLoading(false);
      }
    }
    loadBookmarks();
  }, []);

  const toggleBookmark = useCallback(async (bookId: number, chapter: number, verse: number) => {
    await bibleRepository.toggleBookmark(bookId, chapter, verse);
    // Refresh bookmarks
    const data = await bibleRepository.getBookmarks();
    setBookmarks(data);
  }, []);

  return { bookmarks, loading, toggleBookmark };
}
```

### Language Selection Strategy

```typescript
// src/hooks/useBibleLanguage.ts
import { useState, useEffect } from 'react';
import { bibleRepository } from '../lib/api/bibleRepository';
import { BibleLanguage } from '../types';

const ENGLISH_CODE = 'en';
const LATIN_CODE = 'la';

export function useBibleLanguage() {
  const [languages, setLanguages] = useState<BibleLanguage[]>([]);
  const [selectedLanguage, setSelectedLanguage] = useState<string>(ENGLISH_CODE);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    async function initLanguage() {
      try {
        // Get available languages from API
        const available = await bibleRepository.getAvailableLanguages();
        setLanguages(available);

        // Get user preference from localStorage
        const saved = localStorage.getItem('preferredBibleLanguage');
        if (saved && available.some(l => l.code === saved)) {
          setSelectedLanguage(saved);
        } else {
          // Detect from browser locale
          const browserLang = navigator.language.split('-')[0];
          const matched = available.find(l => l.code === browserLang);
          setSelectedLanguage(matched?.code || ENGLISH_CODE);
        }
      } finally {
        setLoading(false);
      }
    }
    initLanguage();
  }, []);

  const changeLanguage = useCallback(async (languageCode: string) => {
    setSelectedLanguage(languageCode);
    localStorage.setItem('preferredBibleLanguage', languageCode);
    bibleRepository.clearCache(); // Clear verse cache when language changes
  }, []);

  return {
    languages,
    selectedLanguage,
    setSelectedLanguage: changeLanguage,
    loading
  };
}
```

### Additional Repository Implementations

```typescript
// src/lib/api/missalRepository.ts
import { apiClient } from './apiClient';
import { MissalReadings, VerseOfTheDay } from '../types';

class MissalRepository {
  async getReadingsForDate(date: string): Promise<MissalReadings> {
    const response = await apiClient.get<MissalReadings>(`/missal/readings/${date}`);
    return response.data;
  }

  async getTodaysReadings(): Promise<MissalReadings> {
    const today = new Date().toISOString().split('T')[0];
    return this.getReadingsForDate(today);
  }

  async getVerseOfTheDay(): Promise<VerseOfTheDay> {
    const response = await apiClient.get<VerseOfTheDay>('/missal/verse-of-the-day');
    return response.data;
  }

  async getLiturgicalCalendar(year: number): Promise<any> {
    const response = await apiClient.get('/missal/calendar', { params: { year } });
    return response.data;
  }
}

export const missalRepository = new MissalRepository();
```

```typescript
// src/lib/api/communityRepository.ts
import { apiClient } from './apiClient';
import { CommunityPost, Comment, UserProfile } from '../types';

class CommunityRepository {
  async getFeed(page: number = 0, size: number = 20): Promise<CommunityPost[]> {
    const response = await apiClient.get<CommunityPost[]>('/community/feed', {
      params: { page, size }
    });
    return response.data;
  }

  async createPost(data: {
    text: string;
    verseReference?: string;
    imageUrl?: string;
  }): Promise<CommunityPost> {
    const response = await apiClient.post<CommunityPost>('/community/posts', data);
    return response.data;
  }

  async deletePost(postId: string): Promise<void> {
    await apiClient.delete(`/community/posts/${postId}`);
  }

  async amenPost(postId: string): Promise<void> {
    await apiClient.post(`/community/posts/${postId}/amen`);
  }

  async removeAmen(postId: string): Promise<void> {
    await apiClient.delete(`/community/posts/${postId}/amen`);
  }

  async getComments(postId: string): Promise<Comment[]> {
    const response = await apiClient.get<Comment[]>(`/community/posts/${postId}/comments`);
    return response.data;
  }

  async addComment(postId: string, text: string): Promise<Comment> {
    const response = await apiClient.post<Comment>(`/community/posts/${postId}/comments`, { text });
    return response.data;
  }

  async getUserProfile(userId: string): Promise<UserProfile> {
    const response = await apiClient.get<UserProfile>(`/users/${userId}`);
    return response.data;
  }

  async followUser(userId: string): Promise<void> {
    await apiClient.post(`/users/${userId}/follow`);
  }

  async unfollowUser(userId: string): Promise<void> {
    await apiClient.delete(`/users/${userId}/follow`);
  }
}

export const communityRepository = new CommunityRepository();
```

```typescript
// src/lib/api/aiRepository.ts
import { apiClient } from './apiClient';
import { AiChatMessage, AiChatRequest, AiChatResponse } from '../types';

class AiRepository {
  async sendMessage(request: AiChatRequest): Promise<AiChatResponse> {
    const response = await apiClient.post<AiChatResponse>('/ai/chat', request);
    return response.data;
  }

  async getVerseExplanation(
    verseReference: string,
    question?: string
  ): Promise<AiChatResponse> {
    const response = await apiClient.post<AiChatResponse>('/ai/verse-explanation', {
      verseReference,
      question
    });
    return response.data;
  }

  async getReflectionGuide(
    topic: string,
    scriptureReference?: string
  ): Promise<AiChatResponse> {
    const response = await apiClient.post<AiChatResponse>('/ai/reflection-guide', {
      topic,
      scriptureReference
    });
    return response.data;
  }
}

export const aiRepository = new AiRepository();
```

### React Hooks for Other Features

```typescript
// src/hooks/useMissal.ts
import { useState, useEffect } from 'react';
import { missalRepository } from '../lib/api/missalRepository';
import { MissalReadings, VerseOfTheDay } from '../types';

export function useTodaysReadings() {
  const [readings, setReadings] = useState<MissalReadings | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    async function loadReadings() {
      try {
        setLoading(true);
        const data = await missalRepository.getTodaysReadings();
        setReadings(data);
      } catch (err) {
        setError('Failed to load readings');
      } finally {
        setLoading(false);
      }
    }
    loadReadings();
  }, []);

  return { readings, loading, error };
}

export function useVerseOfTheDay() {
  const [verseOfTheDay, setVerseOfTheDay] = useState<VerseOfTheDay | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    async function loadVerse() {
      try {
        const data = await missalRepository.getVerseOfTheDay();
        setVerseOfTheDay(data);
      } finally {
        setLoading(false);
      }
    }
    loadVerse();
  }, []);

  return { verseOfTheDay, loading };
}
```

```typescript
// src/hooks/useCommunity.ts
import { useState, useEffect, useCallback } from 'react';
import { communityRepository } from '../lib/api/communityRepository';
import { CommunityPost, Comment } from '../types';

export function useCommunityFeed() {
  const [posts, setPosts] = useState<CommunityPost[]>([]);
  const [loading, setLoading] = useState(true);
  const [hasMore, setHasMore] = useState(true);
  const [page, setPage] = useState(0);

  const loadMore = useCallback(async () => {
    if (loading || !hasMore) return;

    try {
      setLoading(true);
      const newPosts = await communityRepository.getFeed(page, 20);
      setPosts(prev => [...prev, ...newPosts]);
      setPage(prev => prev + 1);
      setHasMore(newPosts.length === 20);
    } finally {
      setLoading(false);
    }
  }, [page, loading, hasMore]);

  useEffect(() => {
    loadMore();
  }, []);

  const refresh = useCallback(async () => {
    setPosts([]);
    setPage(0);
    setHasMore(true);
    await loadMore();
  }, [loadMore]);

  return { posts, loading, hasMore, loadMore, refresh };
}

export function usePostActions() {
  const createPost = useCallback(async (data: {
    text: string;
    verseReference?: string;
    imageUrl?: string;
  }) => {
    return await communityRepository.createPost(data);
  }, []);

  const amenPost = useCallback(async (postId: string) => {
    await communityRepository.amenPost(postId);
  }, []);

  const removeAmen = useCallback(async (postId: string) => {
    await communityRepository.removeAmen(postId);
  }, []);

  return { createPost, amenPost, removeAmen };
}
```

```typescript
// src/hooks/useAiChat.ts
import { useState, useCallback } from 'react';
import { aiRepository } from '../lib/api/aiRepository';
import { AiChatMessage } from '../types';

export function useAiChat() {
  const [messages, setMessages] = useState<AiChatMessage[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const sendMessage = useCallback(async (content: string, context?: any) => {
    try {
      setLoading(true);
      setError(null);

      // Add user message
      const userMessage: AiChatMessage = {
        role: 'user',
        content,
        timestamp: new Date().toISOString()
      };
      setMessages(prev => [...prev, userMessage]);

      // Send to AI
      const response = await aiRepository.sendMessage({
        message: content,
        context
      });

      // Add AI response
      const aiMessage: AiChatMessage = {
        role: 'assistant',
        content: response.message,
        timestamp: new Date().toISOString()
      };
      setMessages(prev => [...prev, aiMessage]);

      return response;
    } catch (err) {
      setError('Failed to send message');
      throw err;
    } finally {
      setLoading(false);
    }
  }, []);

  const clearChat = useCallback(() => {
    setMessages([]);
    setError(null);
  }, []);

  return { messages, loading, error, sendMessage, clearChat };
}
```

## Technical Requirements

### Framework & Libraries
- **React 18+** with TypeScript
- **Styling**: Tailwind CSS OR Material UI (MUI) OR styled-components
  - Choose one and stick to it consistently
  - If MUI: customize theme for liturgical colors
  - If Tailwind: define custom color palette in tailwind.config
- **Icons**: Material Icons (mui/icons-material) or Lucide React
- **Fonts**: Google Fonts (Cinzel, EB Garamond, Crimson Text, Inter)
- **Animations**: Framer Motion for smooth transitions
- **State Management**: React Context or Zustand for theme state
- **HTTP Client**: Axios for API calls
- **Local Storage**: idb (IndexedDB wrapper) for offline-first
- **Data Fetching**: React Query (TanStack Query) for caching and synchronization

### Responsive Design
- Mobile-first approach
- Breakpoints: sm (640px), md (768px), lg (1024px), xl (1280px)
- Bottom nav on mobile, sidebar on desktop
- Grid layouts that adapt to screen size

### Accessibility
- Semantic HTML
- ARIA labels for icons
- Keyboard navigation
- Color contrast compliance (WCAG AA)

### Performance
- Lazy loading for images
- Code splitting for routes
- Memoization for expensive components
- Virtual scrolling for long feeds

## Design Principles to Maintain

1. **Liturgical Theming**: All components must respond to the current liturgical season
2. **Sacred Typography**: Use serif fonts for scripture, elegant fonts for headings
3. **Subtle Gradients**: Use the radial/linear gradients from the Android app
4. **Soft Shadows**: Elevation should be subtle (2-8px)
5. **Rounded Corners**: Consistent border radius (8-24px)
6. **Instagram Familiarity**: Layout patterns should feel like Instagram
7. **Whitespace**: Generous padding and spacing (VerbumSpacing scale)

## Component Generation Order

1. **Phase 1: Core UI**
   - LiturgicalThemeProvider
   - Typography utilities
   - Spacing/shape utilities
   - Button components

2. **Phase 2: Feature Components**
   - VerseCard
   - MissalReadingCard
   - LiturgicalSeasonBanner
   - AiChatBubble

3. **Phase 3: Social Components (Instagram-style)**
   - CommunityPostCard
   - CreatePostModal
   - CommentThread

4. **Phase 4: Navigation**
   - BottomNavigation
   - SidebarNavigation
   - TopBar

5. **Phase 5: Screens**
   - HomeScreen (with HeroCard, TodaysMassCard, etc.)
   - CommunityFeedScreen
   - ProfileScreen
   - BibleReaderScreen
   - MissalScreen

## File Structure Suggestion

```
src/
├── components/
│   ├── core/
│   │   ├── LiturgicalThemeProvider.tsx
│   │   ├── Button.tsx
│   │   ├── Card.tsx
│   │   └── ...
│   ├── bible/
│   │   ├── VerseCard.tsx
│   │   ├── BibleReader.tsx
│   │   ├── BibleSearch.tsx
│   │   └── ...
│   ├── community/
│   │   ├── CommunityPostCard.tsx
│   │   ├── CreatePostModal.tsx
│   │   ├── CommentThread.tsx
│   │   └── ...
│   ├── missal/
│   │   ├── MissalReadingCard.tsx
│   │   ├── TodaysMassCard.tsx
│   │   └── ...
│   ├── navigation/
│   │   ├── BottomNavigation.tsx
│   │   ├── SidebarNavigation.tsx
│   │   └── TopBar.tsx
│   ├── ai/
│   │   ├── AiChatBubble.tsx
│   │   ├── AiChatInterface.tsx
│   │   └── ...
│   └── home/
│       ├── HeroCard.tsx
│       ├── DailyPrayerCard.tsx
│       └── ContinueReadingCard.tsx
├── lib/
│   ├── api/
│   │   ├── apiClient.ts
│   │   ├── bibleRepository.ts
│   │   ├── missalRepository.ts
│   │   ├── communityRepository.ts
│   │   └── aiRepository.ts
│   └── storage/
│       └── indexedDB.ts
├── theme/
│   ├── colors.ts
│   ├── typography.ts
│   ├── spacing.ts
│   └── index.ts
├── hooks/
│   ├── useLiturgicalSeason.ts
│   ├── useTheme.ts
│   ├── useBibleData.ts
│   ├── useBibleLanguage.ts
│   ├── useMissal.ts
│   ├── useCommunity.ts
│   └── useAiChat.ts
├── types/
│   └── index.ts
└── utils/
    ├── bibleReferenceParser.ts
    └── liturgicalCalendar.ts
```

## Utility Functions

### Bible Reference Parser

```typescript
// src/utils/bibleReferenceParser.ts
export interface ParsedReference {
  book: string;
  chapter: number;
  verseStart?: number;
  verseEnd?: number;
  isValid: boolean;
}

/**
 * Parse Bible reference strings like:
 * - "John 3:16"
 * - "John 3:16-18"
 * - "John 3"
 * - "Gen 1:1-3"
 * - "Matt 5"
 */
export function parseBibleReference(reference: string): ParsedReference {
  const trimmed = reference.trim();
  
  // Pattern: Book Name (optional space) Chapter (:verse or :verse-verse)
  const pattern = /^([A-Za-z]+(?:\s+[A-Za-z]+)*)\s+(\d+)(?::(\d+)(?:-(\d+))?)?$/;
  const match = trimmed.match(pattern);

  if (!match) {
    return { book: '', chapter: 0, isValid: false };
  }

  const [, book, chapterStr, verseStartStr, verseEndStr] = match;
  const chapter = parseInt(chapterStr, 10);
  const verseStart = verseStartStr ? parseInt(verseStartStr, 10) : undefined;
  const verseEnd = verseEndStr ? parseInt(verseEndStr, 10) : undefined;

  return {
    book: book.trim(),
    chapter,
    verseStart,
    verseEnd,
    isValid: true
  };
}

/**
 * Format reference for display
 */
export function formatReference(reference: ParsedReference): string {
  if (!reference.isValid) return '';
  
  let result = `${reference.book} ${reference.chapter}`;
  
  if (reference.verseStart !== undefined) {
    if (reference.verseEnd !== undefined && reference.verseEnd > reference.verseStart) {
      result += `:${reference.verseStart}-${reference.verseEnd}`;
    } else {
      result += `:${reference.verseStart}`;
    }
  }
  
  return result;
}

/**
 * Convert reference to API query parameters
 */
export function referenceToQuery(reference: ParsedReference) {
  return {
    book: reference.book,
    chapter: reference.chapter,
    verseStart: reference.verseStart,
    verseEnd: reference.verseEnd
  };
}
```

### Liturgical Calendar Utility

```typescript
// src/utils/liturgicalCalendar.ts
export enum LiturgicalSeason {
  ADVENT = 'ADVENT',
  CHRISTMAS = 'CHRISTMAS',
  LENT = 'LENT',
  EASTER = 'EASTER',
  PENTECOST = 'PENTECOST',
  ORDINARY_TIME = 'ORDINARY_TIME'
}

export interface LiturgicalDate {
  date: Date;
  season: LiturgicalSeason;
  seasonName: string;
  color: string;
  emoji: string;
  greeting: string;
}

/**
 * Get current liturgical season based on date
 * This is a simplified version - full implementation requires complex calculations
 */
export function getLiturgicalSeason(date: Date = new Date()): LiturgicalSeason {
  const month = date.getMonth(); // 0-11
  const day = date.getDate();

  // Advent (4 Sundays before Christmas)
  if (month === 11 && day >= 1) return LiturgicalSeason.ADVENT;
  
  // Christmas (Dec 25 - Jan 12)
  if (month === 11 && day >= 25) return LiturgicalSeason.CHRISTMAS;
  if (month === 0 && day <= 12) return LiturgicalSeason.CHRISTMAS;
  
  // Lent (Ash Wednesday to Holy Saturday)
  // Simplified: Approx Feb/Mar
  if (month === 1 || month === 2) return LiturgicalSeason.LENT;
  
  // Easter (Easter Sunday to Pentecost)
  // Simplified: Approx Apr/May
  if (month === 3 || month === 4) return LiturgicalSeason.EASTER;
  
  // Pentecost (Sunday after Easter)
  if (month === 4 && day >= 20) return LiturgicalSeason.PENTECOST;
  
  // Ordinary Time (rest of the year)
  return LiturgicalSeason.ORDINARY_TIME;
}

export function getSeasonInfo(season: LiturgicalSeason): {
  displayName: string;
  emoji: string;
  greeting: string;
} {
  switch (season) {
    case LiturgicalSeason.ADVENT:
      return {
        displayName: 'Advent',
        emoji: '🕯️',
        greeting: 'Come, Lord Jesus'
      };
    case LiturgicalSeason.CHRISTMAS:
      return {
        displayName: 'Christmas',
        emoji: '⭐',
        greeting: 'Glory to God in the highest'
      };
    case LiturgicalSeason.LENT:
      return {
        displayName: 'Lent',
        emoji: '🔥',
        greeting: 'Repent and believe'
      };
    case LiturgicalSeason.EASTER:
      return {
        displayName: 'Easter',
        emoji: '✝️',
        greeting: 'He is risen indeed'
      };
    case LiturgicalSeason.PENTECOST:
      return {
        displayName: 'Pentecost',
        emoji: '🔥',
        greeting: 'Spirit of the living God'
      };
    case LiturgicalSeason.ORDINARY_TIME:
      return {
        displayName: 'Ordinary Time',
        emoji: '🌿',
        greeting: 'Walk in the light'
      };
  }
}
```

## Example Component Template

```typescript
import React from 'react';
import { useTheme } from '../theme';
import { Card, CardContent, Typography } from '@mui/material';

interface VerseCardProps {
  bookName: string;
  chapter: number;
  verseNumber: number;
  verseText: string;
  isBookmarked?: boolean;
  onBookmarkClick?: () => void;
  onShareClick?: () => void;
  onAskAiClick?: () => void;
}

export const VerseCard: React.FC<VerseCardProps> = ({
  bookName,
  chapter,
  verseNumber,
  verseText,
  isBookmarked = false,
  onBookmarkClick,
  onShareClick,
  onAskAiClick,
}) => {
  const theme = useTheme();

  return (
    <Card
      sx={{
        borderRadius: 3,
        boxShadow: theme.shadows[1],
        backgroundColor: theme.palette.surface.main,
      }}
    >
      <CardContent sx={{ p: 3 }}>
        {/* Reference */}
        <Typography
          variant="labelMedium"
          sx={{ color: theme.palette.primary.main }}
        >
          {bookName} {chapter}:{verseNumber}
        </Typography>

        {/* Verse text */}
        <Typography
          variant="verseText"
          sx={{
            fontFamily: 'Crimson Text',
            fontStyle: 'italic',
            mt: 1,
            color: theme.palette.text.primary,
          }}
        >
          <sup style={{ fontSize: '0.75em' }}>{verseNumber}</sup> {verseText}
        </Typography>

        {/* Actions */}
        {/* ... bookmark, share, AI icons */}
      </CardContent>
    </Card>
  );
};
```

## Key Instructions for v20

1. **Generate complete, production-ready React components** with TypeScript
2. **Use the exact color values** from the Android Color.kt file
3. **Match the component structure** from the Android Jetpack Compose files
4. **Implement Instagram-style layouts** for social features
5. **Include proper TypeScript interfaces** for all props
6. **Add responsive design** with Tailwind/MUI breakpoints
7. **Include accessibility attributes** (aria-labels, semantic HTML)
8. **Add smooth animations** using Framer Motion
9. **Use the specified font families** via Google Fonts
10. **Ensure all components work with the LiturgicalThemeProvider**
11. **Generate preview/storybook examples** for each component
12. **Follow the suggested file structure**
13. **Implement in the suggested order** (Phase 1 → Phase 5)
14. **Implement the complete API layer** with repository pattern
15. **Create all data models** as TypeScript interfaces
16. **Implement React hooks** for data access (useBibleData, useMissal, useCommunity, useAiChat)
17. **Set up IndexedDB** for offline-first verse caching
18. **Implement language selection** with fallback logic (user preference → browser locale → English → Latin)
19. **Include utility functions** for Bible reference parsing and liturgical calendar
20. **Ensure all API calls** match the repository interface pattern

## Output Format

For each component, provide:
1. Complete TypeScript code
2. Prop interface definition
3. Styling (Tailwind classes or MUI sx prop)
4. Accessibility considerations
5. Responsive design notes
6. Example usage with preview
7. Any dependencies required

---

**Important**: Maintain the sacred, reverent aesthetic of Verbum while adopting Instagram's familiar social UX patterns. The liturgical theming must be the foundation of all visual design decisions.

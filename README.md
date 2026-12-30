# Vellum — Premium Digital Book Reader

Vellum is an Android reading application with a deep ink / midnight navy palette, champagne gold and warm ivory accents, and a selectable open-license app font (Inter by default; ten free fonts available under Profile → Preferences → Font).

**Current release: 1.0.38.1** (Version number 1.0 · Commit 38 · Attempt 1) — see [CHANGELOG.md](CHANGELOG.md) for the full release notes.

**Only Phases 0–3 are complete. Phase 4, Phase 5, Phase 6 and anything after are not started yet — they are future work.**

**Phases 0–3 are implemented:** foundation + CI, the six reference screens with working interactions, the book ecosystem (Z-Library, LibGen, Project Gutenberg, Google Books, Open Library, Internet Archive), and the reading engine (EPUB, PDF, TXT, CBZ) with a fully native Z-Library flow, anonymous free-provider fallback, the persistent Vellum folder, and the native reader (pagination, themes, bookmarks, zoom, auto-hiding chrome).

---

## 1. Technology

| Layer | Choice |
|---|---|
| Language | Kotlin 2.0.21 |
| UI | Jetpack Compose (BOM 2024.12.01), Material 3 base with a fully custom theme |
| Build | Gradle 8.9, AGP 8.7.3, Kotlin DSL, version catalog |
| Database | Room 2.6.1 (KSP), exported schema v2, explicit migrations |
| Background | WorkManager 2.10.0 (sync only when Supabase is configured; daily reminder only when enabled) |
| Navigation | Navigation Compose 2.8.5, state-preserving tab switching |
| Architecture | MVVM + repository pattern, manual DI (`AppContainer`) |
| Async | Coroutines + Flow |
| Network | OkHttp 4.12.0 |
| HTML/EPUB parsing | Jsoup 1.18.3 |
| Images | Coil 2.7.0 |
| Min / target SDK | 29 (Android 10) / 35 |

---

## 2. Project structure

```
vellum/
├── .github/workflows/android.yml      # CI: test + assemble + upload APK
├── gradle/libs.versions.toml
├── app/
│   ├── build.gradle.kts
│   ├── schemas/                       # Room schema JSON (v1, v2 committed)
│   └── src/
│       ├── main/java/com/vellum/reader/
│       │   ├── VellumApplication.kt   # owns AppContainer, notification channel
│       │   ├── MainActivity.kt        # edge-to-edge Compose host
│       │   ├── di/AppContainer.kt     # manual dependency graph
│       │   ├── core/                  # AppResult, KeystoreCipher, TimeProvider
│       │   ├── domain/model/          # Book, Quota, Reader models, Summary, Library
│       │   ├── data/
│       │   │   ├── local/             # Room database, entities, DAOs, converters
│       │   │   ├── provider/          # BookProvider + repositories + registry
│       │   │   │   ├── GoogleBooksProvider.kt
│       │   │   │   ├── OpenLibraryProvider.kt
│       │   │   │   ├── InternetArchiveProvider.kt
│       │   │   │   └── zlib/          # Z-Library EAPI contract, provider, login, download
│       │   │   ├── repository/        # Library, Preferences, ReaderSettings, Stats, Summary, SummarySeed
│       │   │   ├── sync/              # Auth/Sync abstractions, SyncWorker, ReminderWorker
│       │   │   │   └── supabase/      # Config + REST client (optional)
│       │   │   └── importfile/        # SAF importer + reader engines
│       │   │       └── reader/        # Txt, Epub, Pdf, Cbz engines + registry
│       │   └── ui/
│       │       ├── theme/             # Color, Type, Shape, Theme
│       │       ├── components/        # GlassCard, GoldButton, BookCover, QuotaBadge…
│       │       ├── navigation/        # VellumDestination, bottom bar, NavHost
│       │       └── screens/           # home, discover, library, summaries, profile,
│       │                              # book, reader, summary, collection, zlib
│       └── test/                      # JVM unit tests
```

### Architectural decisions

- **Single module.** Fast CI, one dependency graph. Feature modules can split out later.
- **Manual DI.** `AppContainer` is the one place every wiring decision is visible.
- **Provider-independent catalogue.** `BookProvider` is the only contract above connectors. `ProviderRegistry` holds Google Books, Open Library, Internet Archive and Z-Library. Adding a connector is one class + one `register()` call.
- **Availability is explicit.** Every `Book` carries `metadata`, `preview`, `borrow`, `download`, `locallyImported` flags.
- **Offline-first.** Room is the local source of truth. Supabase is optional and disabled by default.
- **Files are not rows.** Imported/downloaded ebooks live in `filesDir/books/`; Room stores only metadata and provenance.
- **Migrations are explicit.** Schema v2 is committed at `app/schemas/com.vellum.reader.data.local.VellumDatabase/2.json`; `MIGRATION_1_2` adds the summary library, richer saved summaries and `books.sourceUrl`. No destructive fallback.

---

## 3. Screens (Phases 1–3)

| Screen | What works |
|---|---|
| **Home** | Time-based greeting, Continue Reading card (real progress ring, page count, opens reader), Your Library row, Reading Streak (computed from daily stats), Recommended summary card. Search/settings icons open Discover/Profile. |
| **Discover** | Live search across Google Books, Open Library, Internet Archive and (when signed in) Z-Library. Modes: For You, Trending, Genres, Authors, Hidden. Curated collection, trending row, genre grid, summary row, recent searches, pagination ("Load more"), per-provider error reporting. |
| **Library** | Filters (All, Reading, Want to Read, Completed, Favourites), real stats card, collections (create, delete, open), recently added list with like/bookmark toggles, reading goal editor, SAF import. |
| **Summaries** | Ten original public-domain summaries. Modes: For You, Trending, Popular, Genres. Swipeable summary cards with cover, headline, body, quote, like/share/bookmark, "Explore author" and "Read Full Book" (opens Discover search). |
| **Summary reader** | Full summary text, save, like, share, "Read Full Book". |
| **Profile** | Reading stats, daily goal, reading reminders (WorkManager + notification permission), Z-Library connection (native email/password sign-in, quota badge, reconnect, sign out, personal domain), optional Supabase account (sign in/up/out when configured), storage info, clear search history, about. |
| **Book detail** | Cover, metadata, availability chips, description, save/like, add to collection, open source link. For Z-Library: dedicated native detail screen (EAPI book metadata, quota indicator "X of Y downloads left today", Download with foreground progress notification, Read in the native reader once downloaded, Save to Library, Like). For local books: "Read". |
| **Reader** | EPUB/TXT text reader with font size, line height, margins, serif/sans, four themes, paper textures (Linen/Grain/Vellum), page curvature, table of contents, bookmark, progress persistence, reading-time stats. PDF via platform PdfRenderer with page pager. CBZ image pages. CBR/MOBI import but report unsupported for in-app reading. |
| **Z-Library search** | Native Compose search over `POST /eapi/book/search` (300 ms debounce, pagination, cover/title/author/year/language/format/size cards). |
| **Z-Library login** | Native Compose email/password form, one `POST /eapi/user/login` per tap, domain probing, profile seeding, optional personal-domain step, encrypted session write. |
| **Z-Library download** | Quota refresh → `/file` resolve on the personal domain → device-side stream to app storage → Room import, with a quiet foreground progress notification and Retry action on failure. |
| **Collection detail** | Books in a collection, remove book, delete collection. |

---

## 4. Visual identity

- **Palette** (`ui/theme/Color.kt`): Ink `#07080C`, Midnight `#0B0E17`, Navy `#101728`, Surface `#12141C`, Gold `#D9B36C`, GoldBright `#E8C98A`, Ivory `#F3EBDD`, Slate `#8A8F9C`.
- **Type** (`ui/theme/Type.kt`): bundled Playfair Display (variable) for display/headline/title, Manrope (variable) for body/labels.
- **Surfaces**: matte vertical gradient, hairline champagne border, restrained corner glow.
- **Components**: `GlassCard`, `GlassPill`, `GoldButton`, `GhostButton`, `IconCircleButton`, `SectionHeader`, `VellumChip`, `EmptyState`, `BookCover`, `QuotaBadge`, `StatRing`, `VellumTopBar`, `VellumBottomBar`.
- **Navigation**: five persistent destinations with `saveState`/`restoreState`/`launchSingleTop`; bottom bar hides on detail/reader routes.

---

## 5. Database (v2)

| Entity | Purpose |
|---|---|
| `BookEntity`, `AuthorEntity`, `BookAuthorCrossRef` | Catalogue records and authorship |
| `BookEditionEntity` | Format/edition variants |
| `ImportedFileEntity` | SAF/Z-Library provenance + local path (never bytes) |
| `ReadingProgressEntity`, `ReadingHistoryEntity` | Position and session history |
| `LikeEntity`, `SavedBookEntity`, `SavedSummaryEntity` | Personal signals |
| `SummaryEntity` | Built-in summary library (seeded on first launch) |
| `CollectionEntity`, `CollectionBookCrossRef` | Named shelves |
| `UserPreferenceEntity` | Key/value preferences (incl. reader settings, summary likes) |
| `ReadingStatEntity` | Daily minutes/pages/finished |
| `SearchHistoryEntity`, `UserInterestEntity` | Discovery inputs |
| `PendingSyncEntity` | Offline outbox for future cloud sync |

---

## 6. Catalogue connectors

| Provider | API | Availability flags |
|---|---|---|
| Google Books | `googleapis.com/books/v1/volumes` | metadata, preview (previewLink) |
| Open Library | `openlibrary.org/search.json`, `/works/{id}.json` | metadata, preview, borrow, download (public scans) |
| Internet Archive | `archive.org/advancedsearch.php`, `/metadata/{id}` | metadata, preview, borrow |
| Z-Library | EAPI (device-side, see §8) | metadata, preview (reader), download |
| Local import | SAF | metadata, locallyImported |

All connectors use documented APIs only. No scraping for non-Z-Library providers.

---

## 7. Reading engine

- `ReaderEngine` contract: `extractMetadata(source)` + `loadDocument(source)`.
- `TxtReaderEngine`: chapter headings (`Chapter/Part/Book/Prologue/Epilogue`), blank-line paragraphs.
- `EpubReaderEngine`: `container.xml` → OPF → manifest/spine → XHTML chapters via Jsoup; extracts title, authors, language, description, cover image.
- `PdfReaderEngine`: page count via `PdfRenderer`; pages rendered on demand in the reader.
- `CbzReaderEngine`: ordered image entries from the zip; pages rendered on demand.
- CBR and MOBI import and store correctly; the reader reports that in-app reading is not yet available for them.
- Reader settings persist in `UserPreferenceEntity`: font size, line height, margins, typeface, theme (Ink/Paper/Sepia/Midnight), paper texture (None/Linen/Grain/Vellum), page curvature.
- Progress is saved as item/page index + percent; reading minutes feed `ReadingStatEntity` and the Home streak.

---

## 8. Z-Library integration contract

Z-Library is a first-class provider using its unofficial EAPI. The implementation follows the contract exactly.

### Device-side only

All EAPI calls originate on the device. `/file` links are IP-bound, so a backend cannot resolve them for the client. Each user has their own rate-limit budget and quota. Supabase never sees Z-Library credentials.

### Static constants — `ZlibConstants`

Only fixed values: EAPI paths, seed domain candidates, header names, token/cookie names used by the profile auth fallback, search form fields, response fields, auth failure markers, static user agents, timeouts (`8000 ms` probe, `20000 ms` request), search limits (`25` default, `100` max) and the quota message. No token, cookie value, email or account id.

### Per-user session — `ZlibSession`

Fields: `appUserId`, `remixUserId`, `remixUserKey`, `email`, `personalDomain`, `publicDomain`, `readerDomain`, `downloadsLimit`, `downloadsUsed`, `capturedAt`, `lastQuotaRefreshAt`, `lastValidatedAt`, `expiresAt`. `toString()` is redacted.

### Encrypted store — `ZlibSessionStore`

`EncryptedZlibSessionStore` keeps one encrypted blob per `appUserId` in `zlib_session_store` SharedPreferences. Encryption is AES-256-GCM with a non-exportable Android Keystore key (`KeystoreCipher`). Excluded from cloud backup and device transfer. Never synced.

### Native login — `ZlibLoginScreen` / `ZlibAuthRepository`

1. The app is the client; the EAPI is the backend. Every Z-Library screen is native Compose and the user never sees the Z-Library website. There is no WebView, no `CookieManager`, no embedded web content.
2. On submit, the app probes a public domain, then sends **one** form-encoded `POST {publicDomain}/eapi/user/login` with `email=<email>&password=<password>` (`Content-Type: application/x-www-form-urlencoded`, static mobile UA). `/eapi/user/login` is never probed, never called automatically and never retried on failure.
3. Success (`success: 1`): `remix_userid` / `remix_userkey` are read from the JSON root or `user` object (Set-Cookie response headers are a fallback), email/user fields are captured, `GET /eapi/user/profile` seeds `downloadsLimit` / `downloadsUsed` (four auth shapes: headers, headers + cookie, cookie only, query params), and the personal domain is taken from the login response (`domain`, `personal_domain`, `personalDomain`) or the profile.
4. If no personal domain is found, a native step asks for it ("Personal domain (from your Z-Library registration email)"), normalised to `https://`; **Skip** saves an empty personal domain and `/file` falls back to the healthy public host. The domain can be edited later in Profile.
5. The `ZlibSession` is written to `EncryptedZlibSessionStore` keyed by `appUserId`. The password is never stored — only the session tokens, encrypted.
6. Failures: wrong credentials → inline error under the fields, email kept, password cleared; rate limit (HTTP 429 or "too many") → "Too many attempts. Try again later." with no auto-retry; captcha/challenge (HTML body, HTTP 403 or challenge markers) → "Z-Library requires verification. Sign in at z-library.ec in your browser, then try again." and stop cleanly (no WebView, no bypass); network error → Retry button keeping the form state.
7. **Deviation:** if the EAPI indicates two-factor authentication, the login form shows a verification-code field and posts `code=<code>` as an additional form field to `/eapi/user/login` (one request per user action).

### Domain probing — `DomainProber`

- Public: `GET {candidate}/eapi/info/domains`; healthy = HTTP 200 and JSON containing `domains`. First healthy candidate wins.
- Reader: `HEAD {candidate}`; healthy = HTTP 200..399 (the reader host is not used by the native flow, which reads downloaded files in the native reader).
- Runs on login, and is re-probed on network/5xx failure during search/details/download (`ZlibProvider.withPublicDomain` swaps to a healthy host and retries once).
- Every probe sends the static mobile UA (Cloudflare rejects OkHttp's default UA with 403).
- Seed lists are candidates only; no live host is hardcoded.

### Quota — `QuotaPolicy` / `Quota`

- Before every `/file` call, `GET /eapi/user/profile` refreshes `downloads_limit` and `downloads_today`.
- If `downloads_today >= downloads_limit`, the download is refused with: `Daily Z-Library download limit reached. Resets at 00:00 UTC.`
- `QuotaBadge` renders `"7 of 10 left today"` (or "Daily limit reached").
- Quota is per-user; there is no shared pool or account aggregation.

### Session expiry

- Auth failure markers: `Please login` or `success:0`.
- On auth failure: no retry of the same call; `expiresAt` is set, download counters are cleared, and the UI prompts for native re-login ("Sign in again"). The app never re-logs in with a stored password (it does not store one).
- Network/5xx failures re-probe the public domain and retry once; they never trigger re-login.

### Native search — `ZlibSearchScreen`

- Search input is debounced 300 ms; `POST {publicDomain}/eapi/book/search` with `message=<query>&page=<n>&limit=25` and the session headers + mobile UA.
- Native result cards show cover (EAPI cover URL when present), title, author, year, language, format badge and size; "Load more" paginates; loading, empty, error+Retry and session-expired states are native Compose.
- Results are cached into the catalogue (`BookSearchRepository.cache`) so Z-Library books appear in Discover, Summaries and Library search.

### Native book detail — `ZlibBookDetailScreen`

- `GET {publicDomain}/eapi/book/{id}/{hash}` on open; native metadata (title, authors, year, language, format, size, cleaned description, cover).
- Quota indicator "X of Y downloads left today" from the session counters, refreshed via `GET /eapi/user/profile` (also refreshed before every download).
- Actions: **Download**, **Read** (enabled only when a local file exists; otherwise disabled with the note "Download the book to read it in the native reader"), **Save to Library**, **Like**.
- When the quota is exhausted the Download button is disabled and the exact message `Daily Z-Library download limit reached. Resets at 00:00 UTC.` is shown.

### Download path

1. Tap **Download** → `ZlibDownloadCoordinator` starts `ZlibDownloadService` as a foreground service with a quiet, low-importance progress notification (no modal, no sound).
2. `ZlibDownloadManager` refreshes quota via `GET /eapi/user/profile`; if `downloads_today >= downloads_limit` it fails with the quota message and stops.
3. `GET {personalDomain}/eapi/book/{id}/{hash}/file` with the session's remix headers (falls back to the healthy public host when no personal domain is set). A 404/403/410 on the file link re-resolves once; the link is never reused or cached.
4. The returned link is fetched immediately from the same device, streamed to `filesDir/books/`, and hashed. The link is never cached, persisted, or sent to a backend.
5. On completion the book is upserted into the Room library (`locallyImported = true`, local path recorded in `ImportedFileEntity`), `downloadsUsed` is incremented in the session store, and a quiet "Downloaded" notification is posted.
6. Failures surface natively (error card in the detail screen + notification with a **Retry** action that starts a fresh resolve on explicit tap).

### Reader path (native only)

Downloaded EPUB/PDF/TXT/CBZ opens in the Phase 3 native reader engine (`ReaderScreen`). The Z-Library online reader (`{readerDomain}/?source={sha256}`) is not used and `ZlibProvider.readerUrl` has been removed.

### Provider mapping — `ZlibProvider`

- `source = "zlib"`, `sourceId = "{id}:{hash}"`, `license = "shadow"`.
- Maps `title`, `author` (split on `, ; & /`), `year`, `language`, `extension` → formats, `filesizeString` → size, `md5`, `sha256`.
- Availability: `metadata = true`, `preview = false`, `download = true`, `borrow = false`.
- Suspend API: `search(...)`, `details(id, hash)`, `quota()`, `downloadUrl(id, hash)`, `coverUrl(book)`.

### Verification checklist

1. `grep -rniE "WebView|WebViewClient|CookieManager|AndroidView|onPageFinished" app/src/main/java/com/vellum/reader/data/provider/zlib app/src/main/java/com/vellum/reader/ui/screens/zlib` → zero hits.
2. `ZlibLoginScreen` is pure Compose (no `AndroidView`, no WebView, no browser hand-off button).
3. `ZlibSearchScreen`, `ZlibBookDetailScreen` and the download flow are native Compose using the app design system.
4. Login POSTs form-encoded `email` + `password` to `/eapi/user/login`, once per user action.
5. The session is populated from the login response fields / Set-Cookie headers, not from a WebView cookie jar.
6. `DomainProber` runs on login and on network/5xx failure.
7. Quota is refreshed and checked before every download.
8. The reader path uses the native reader engine, never a webview or the reader redirect URL.
9. No Z-Library credentials are logged, synced to Supabase/Neon, or embedded in the app.
10. CI builds and runs the unit tests on GitHub Actions.

---

## 9. Supabase scaffolding (optional)

- `SupabaseConfig` reads `BuildConfig.SUPABASE_URL` / `SUPABASE_ANON_KEY` from Gradle properties `VELLUM_SUPABASE_URL` / `VELLUM_SUPABASE_ANON_KEY`. Both default to empty.
- With empty config, `NoopSupabaseClient` is used: every call fails cleanly, no network request is made, and `SyncScheduler` is not scheduled.
- With config present, `HttpSupabaseClient` talks to `/auth/v1/*` and `/rest/v1/*` using the anon key only. No service-role key ever ships in the app.
- `AuthRepository` and `SyncRepository` are interfaces; `DefaultSyncRepository` drains `pending_sync` through `SyncWorker` (6-hour periodic work with network constraint).
- **Z-Library credentials are never enqueued, synced, or sent to Supabase.**

To enable later, add to `~/.gradle/gradle.properties` or CI secrets:

```properties
VELLUM_SUPABASE_URL=https://your-project.supabase.co
VELLUM_SUPABASE_ANON_KEY=your-anon-key
```

---

## 10. File import

- `BookFileImporter` uses the Storage Access Framework URI, copies the stream into `filesDir/books/<uuid>.<ext>`, computes SHA-256 while copying, and records `ImportedFileEntity` with the original URI, name, MIME, format, size and hash.
- Supported formats: EPUB, PDF, TXT, CBZ, CBR, MOBI. Unknown types are rejected with a clear message.
- Metadata is extracted through the registered reader engine when available (EPUB title/author/language/description/cover); otherwise the filename is used.
- Originals are never modified.

---

## 11. Build pipeline — GitHub Actions

Workflow: `.github/workflows/android.yml`

- Triggers: every push, every pull request, manual `workflow_dispatch`.
- JDK 17 (Temurin), Gradle 8.9 via wrapper, `gradle/actions/setup-gradle` caching, wrapper validation.
- Runs `./gradlew testDebugUnitTest` then `./gradlew assembleDebug`.
- Uploads `app/build/outputs/apk/debug/app-debug.apk` as artifact **`vellum-debug-apk`** (30-day retention), test reports as **`test-reports`**, and the exported Room schema as **`room-schema`**.
- Fails the job if tests or compilation fail, or if the APK is missing.
- No Z-Library or Supabase secrets are needed for CI.

### Downloading the APK from your phone

1. Open the repository on GitHub → **Actions**.
2. Tap the latest green **Android CI** run.
3. Scroll to **Artifacts** → tap **vellum-debug-apk** to download the zip.
4. Unzip and install `app-debug.apk` (allow "Install unknown apps" for your browser/file manager if prompted).

### Local build (optional, needs JDK 17 + Android SDK)

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

---

## 12. Performance notes (Redmi K20 / Android 10)

- Lazy lists everywhere; no full catalogue is ever loaded into memory.
- Repository-level caching in Room; provider results are paginated (`page`, `limit`).
- Coil handles cover memory/disk caching; local covers load from `File`.
- No background services; WorkManager is scheduled only for configured sync or enabled reminders.
- `collectAsStateWithLifecycle` and `WhileSubscribed(5_000)` prevent off-screen collection.
- Single `OkHttpClient` shared across providers; per-call timeouts derived without rebuilding the pool.
- Paper textures are generated once as a small tiled shader, not per frame.
- PDF/CBZ pages render on demand in `Dispatchers.IO`.

---

## 13. Phases — status and updates

> **Status: only Phases 0–3 are complete. Phase 4 and above are not started yet — they are planned future work.**

| Phase | Status | Scope |
|---|---|---|
| **0** | **Done** | Foundation, design system, Room, providers, Supabase scaffolding, file import, Z-Library scaffolding, CI APK |
| **1** | **Done** | Six reference screens with real navigation and interactions |
| **2** | **Done** | Free book ecosystem: Z-Library (primary), LibGen, Project Gutenberg, Google Books, Open Library, Internet Archive; native search, details, multi-provider sources |
| **3** | **Done** | Native EPUB/PDF/TXT/CBZ reading engine, paper textures, page curvature, typography controls, bookmarks, zoom, auto-hiding chrome, Vellum folder persistence |
| **4** | **Not started** | Personalised, continuously expanding summary library |
| **5** | **Not started** | Accounts, sync, likes, bookmarks, collections, recommendations |
| **6** | **Not started** | Performance, animations, accessibility, testing, final release hardening |

### Phase 0 — Foundation & CI (done)

- Kotlin 2.0.21, Jetpack Compose (BOM 2024.12.01), Material3 custom theme, AGP 8.7.3, Gradle 8.9, minSdk 29 / targetSdk 35.
- Room (KSP) database v4 with explicit migrations 1→2→3→4 (summaries, `books.readUrl`, `bookmarks`), WorkManager, Navigation Compose, MVVM + repositories, Coroutines/Flow, OkHttp, Jsoup, Coil.
- Manual DI in `AppContainer`, Supabase scaffolding (optional, disabled by default; Z-Library credentials never leave the device), SAF file import, CI workflow (tests + APK + artifacts + Room schema).

### Phase 1 — Six reference screens (done)

- **Home**: greeting, Continue Reading card, Your Library row, Reading Streak, recommended summary; long-press on Continue Reading (Remove from Continue Reading, Mark as finished, Remove from library).
- **Discover**: search across providers (Z-Library first), For You / Trending / Genres / Authors / Hidden modes, curated collection, trending, genre grid, recent searches under the search bar with Clear, Load more.
- **Library**: filters, stats, collections, Recently Added list, per-book delete icon, long-press menu (Open, Favourite, Bookmark, Share, Delete from library & device), reading goal.
- **Summaries**: vertical book pager + horizontal section pager, like/save/share, Explore author, Read Full Book, stable ordering, one-book-per-swipe fling, tab re-press refreshes the feed.
- **Summary reader** and **Profile**: reading stats, daily goal, appearance (Light / Dark / Midnight / System), font picker (10 open-license fonts), custom reading-reminder time, Z-Library connection, Supabase account, Vellum folder info, Remove all data.
- Tab re-press resets/refreshes the active tab (Discover returns to the main feed, Summaries refreshes, Library resets filter, Home/Profile scroll to top).

### Phase 2 — Free book ecosystem (done)

- **Z-Library (primary)**: native Compose login/search/details/download with EAPI; anonymous HTML fallback (`ZlibWeb`: native OkHttp + Jsoup challenge solver for z-lib.help SHA-1 proof-of-work; no WebView) so search, details and read work without an account; local anonymous quota 5 downloads/day; official `z-lib.sk` first everywhere and clone domains rewritten to it.
- **LibGen** (`LibGenProvider`): HTML index search and `/get.php?md5=` downloads.
- **Project Gutenberg** (`GutenbergSearch`): catalogue search and EPUB/TXT downloads.
- **Internet Archive**, **Open Library**, **Google Books**: catalogue connectors and open-file downloads.
- **Multi-provider Sources**: book detail lists Z-Library, LibGen, Project Gutenberg and Internet Archive with Read + Download, or Open when that provider's copy is downloaded; Z-Library-first resolution for other sources.
- **Reading without downloading**: Z-Library online reader opens inside Vellum's minted `WebReaderScreen` (Save, Like, page bookmarks); LibGen/Gutenberg quick-read into the native reader; downloaded books always open in the native reader.
- **Vellum folder** (`/storage/emulated/0/Vellum`): `library.json`, `activity.json`, `raw/<bookId>.json` and downloaded books in the folder root; restore on reinstall/data clear; first-run storage permission prompt and Z-Library connect prompt.

### Phase 3 — Native reading engine (done)

- EPUB, PDF, TXT, CBZ readers; CBR/MOBI import but report unsupported for in-app reading.
- Line-accurate pagination with `TextMeasurer`; justified serif/sans body; four reader themes (Ink/Paper/Sepia/Midnight), paper textures, page curvature, typography controls.
- Page controls (Prev / Page X/Y jump dialog / Next / Bookmark / Bookmarks sheet), bookmarks persisted in Room.
- Unified chrome across text and PDF/CBZ readers, auto-hiding after ~3.5 s with single-tap toggle and fixed page layout (no reflow when chrome hides).
- Pinch zoom + `− 100% +` zoom meter; PDF/CBZ zoom 1×–4× with pan.
- Reader keeps its own Serif/Sans toggle (`ReaderSerifFamily`/`ReaderSansFamily`); the app-wide font preference applies to the rest of the app.

### Phase 4 — Personalised summaries (not started)

Planned: a personalised, continuously expanding summary library driven by the user's reading interests, saved books and activity.

### Phase 5 — Accounts & sync (not started)

Planned: accounts, cloud sync (activity, read/completed/saves/likes/bookmarks/collections), recommendations. Server sync is intentionally deferred; today everything is local/encrypted on-device and in the Vellum folder.

### Phase 6 — Polish & release hardening (not started)

Planned: performance, animations, accessibility, broader testing, final release hardening.

---

## 13b. Versioning, signing and releases

- Version scheme: **`<version number>.<commit>.<attempt>`** — e.g. Version 1.0, Commit 38, Attempt 1 → **`1.0.38.1`**.
- Variables live in `gradle.properties`:
  ```properties
  vellum.version.number=1.0
  vellum.version.commit=38
  vellum.version.attempt=1
  ```
  `app/build.gradle.kts` derives `versionName = 1.0.38.1` and a monotonic `versionCode = major*1,000,000 + minor*10,000 + commit*100 + attempt` (1,003,801 for this release), and exposes `VELLUM_VERSION_NUMBER`, `VELLUM_VERSION_COMMIT`, `VELLUM_VERSION_ATTEMPT` as `BuildConfig` fields.
- **Signed release build:** `keystore.properties` + `app/vellum-release.p12` (PKCS12, alias `vellum`) configure `signingConfigs.release`; CI builds `assembleRelease` and uploads the signed `vellum-release-apk` artifact alongside `vellum-debug-apk`. The committed key is the Vellum project release key for this open-source app — replace it with your own key for production distribution.
- Public releases are published on GitHub Releases with the version tag (e.g. `v1.0.38.1`), the changelog from `CHANGELOG.md`, and the signed APK attached.

---

## 14. Unit tests

`app/src/test/java/com/vellum/reader/`

- `ZlibCookieParserTest` — cookie header parsing, `=` in values, malformed segments, both-cookie login detection.
- `DomainProberTest` — first healthy public/reader candidate selection, rejection of 200 without `domains`, network failure skipping, timeout usage, trailing-slash normalisation.
- `QuotaPolicyTest` — allow/refuse boundaries, exact refusal message, remaining clamping, profile clamping.
- `ZlibSessionTest` — JSON round-trip, null expiry, corrupt input, redacted `toString`, domain normalisation.
- `ReaderEnginesTest` — TXT chapter/paragraph splitting, EPUB metadata + spine parsing, CBZ image ordering.
- `SummarySeedTest` — ten unique summaries with complete content.
- `SummaryLinksTest` — every summary has an in-app full-book link; sections split correctly.
- `HtmlTextTest` — HTML tags/entities stripped from catalogue descriptions.

---

## 15. Changelog

### 0.4.0 — fixes after device testing
- **Library is user-owned only.** `observeLibraryBooks()` returns books that are imported/downloaded, saved, liked, in progress, or in a collection. Catalogue search cache no longer floods Home/Library/Profile counts.
- **No browser hand-off.** Removed "Open source". External books now open in the in-app `WebReaderScreen` ("Read in Vellum") using the provider's read URL (Internet Archive embed, Google Books preview, Open Library scan). Books without a preview say so.
- **HTML-free descriptions.** `HtmlText.clean()` strips markup and decodes entities in every provider and again at render time (fixes Internet Archive descriptions).
- **Trending crash fixed.** Open Library source ids no longer contain `/works/` slashes; navigation arguments are URL-encoded.
- **Read Full Book opens the book.** Summaries link to Project Gutenberg HTML full texts in the in-app reader; "Explore author" opens a dedicated in-app results screen instead of jumping to Discover.
- **Summaries redesigned.** Vertical pager for books; horizontal pager inside each card for that book's sections (Summary / Deep dive / Key quote). The card fits the screen from cover to author row and "Read Full Book".
- **Z-Library login.** WebView now resizes for the keyboard (`imePadding`), handles new windows/popups, enables wide viewport + mixed content, polls cookies for modal/XHR logins, and clicks Cloudflare's "Ignore & Proceed" button when the flagged-domain interstitial appears.
- **Z-Library reader** handles popups/new windows and disables WebView safe browsing for the approved provider.
- **Schema v3:** `books.readUrl` with `MIGRATION_2_3`.

### 0.5.0 — single reader, Z-Library login, paginated pages
- **One default reader for every source.** `BookContentService` resolves a book to local content: Z-Library download, Internet Archive open file, Internet Archive lookup by title/author for Google Books and Open Library records, or Project Gutenberg EPUB/TXT for summaries. `BookDetail` shows "Download & Read" (or "Read" when local); web preview remains only as a fallback.
- **Text pagination.** EPUB/TXT/Gutenberg text is laid out into real pages with `TextMeasurer` (line-accurate breaks), shown in a horizontal pager with tap zones, seek slider, "Page X / Y" and minutes-left estimate. Chapters render as the centred "Chapter N" heading from the reference UI.
- **Reader chrome (from Claude's patch).** Compact header with cover, bookmark, contents and more; progress slider; bottom toolbar with Font / Theme / Spacing / Text size / Layout; justified serif body with first-line indent; chapter rules.
- **Z-Library login fixed.** The WebView now loads the direct login page `https://z-library.bz/login` (falling back through `z-library.ec/login`, `z-lib.gs/login`, `z-lib.fm/login` on main-frame error) instead of the homepage modal, and `z-library.bz` is first in the public-domain candidate list. Cloudflare's "Ignore & Proceed" is still clicked automatically; cookie polling and IME padding remain.
- **Summary "Read Full Book"** downloads the Project Gutenberg EPUB (TXT fallback) into app storage and opens it in the built-in reader.
- **New tests:** `BookContentServiceTest` (archive id extraction, Gutenberg ids).

### 0.5.1 — Z-Library login completion fix
- Root cause of "No healthy Z-Library reader domain was found": OkHttp's default `okhttp/4.12.0` User-Agent is rejected with HTTP 403 by Cloudflare on the reader hosts, so the HEAD probe failed even though the domain was healthy. `DomainProber` now sends the static mobile User-Agent on every probe (public and reader), and accepts 2xx/3xx for the reader HEAD.
- A missing reader host no longer blocks login: `ZlibLoginFinalizer` saves the session with an empty `readerDomain` and `ZlibProvider.readerUrl()` re-probes lazily when the online reader is opened.
- Tests: probes carry the mobile UA; reader probe accepts redirects and rejects 403.

### 0.5.2 — Z-Library profile HTTP 400 fix
- Root cause: some mirrors reject the `remix-userid` / `remix-userkey` headers on `/eapi/user/profile` with HTTP 400 and expect the session as cookies.
- `ZlibLoginFinalizer` now tries four auth shapes on the profile endpoint: headers, headers + cookie, cookie only, and query params. It also probes the EAPI host that served the login page first, and falls back to the login host if the probe fails.
- A failed profile no longer blocks login: the session is saved with `downloadsLimit = 0` / `downloadsUsed = 0` and quota is refreshed lazily by `ZlibProvider.quota()`.
- `ZlibProvider` sends both headers and cookies on every authenticated call and retries with cookie-only auth on 400/401/403.
- Tests: `ZlibLoginFinalizerTest` (header auth, cookie fallback, completion without reader host/profile, base URL extraction).

### 0.6.0 — optional personal domain, exact pagination, page controls
- **Personal domain is optional.** The login dialog now explains that Z-Library only emails a personal domain to some accounts, with **Skip** and **Save**. Skipped sessions save `personalDomain = ""`; `/file` downloads fall back to the healthy public host. The domain can be added or edited later in Profile → Z-Library → Personal domain.
- **Exact page continuation.** Pagination now measures each paragraph chunk with the exact style it renders with (first chunk keeps the indent, continuation chunks do not), subtracts the horizontal margins from the measured width, and the page column has no vertical padding. The last line of one page is the first line of the next — no cut lines, no skipped words.
- **No invented chapter labels.** Headings use the book's own section titles (e.g. "INTRODUCTION"), never "Chapter N" per spine item. Single-chapter/essay files show the title once.
- **Page controls under the page:** Previous / Next arrows, a tappable `Page X / Y` that opens a "Go to page" number dialog, a bookmark toggle for the current page, and a bookmarks sheet (jump or delete). Works for text, PDF and CBZ readers.
- **Schema v4:** `bookmarks` table with `MIGRATION_3_4` (per-book page bookmarks).
- Tests: finalizer skip/missing personal domain.

### 0.7.0 — search results, theme colours, catalogue summaries, better downloads
- **Discover search fixed.** Search results were being computed but never shown because the screen only rendered results in non-ForYou modes. Results now take priority whenever a search is active; genre tiles, curated collection and trending "See all" all land on results; Clear returns to the mode content.
- **Reader themes fixed.** All reader text (page body, headings, header, toolbar, progress, dialogs, bookmarks sheet) explicitly uses the active theme's text colour, and the reader provides `LocalContentColor`/`LocalTextStyle` from the palette; styles are rebuilt each composition so no stale colour survives a theme switch.
- **Summaries cover the whole catalogue.** The Summaries tab now also builds summary cards from every cached book with a description across Z-Library (when signed in), Google Books, Open Library, Internet Archive and Gutenberg. A background refresh queries popular topics; cards show the publisher's description, first-sentence headline, category (source) and cover. "Read Full Book" on those cards opens the book detail; seeded classics still download Gutenberg into the built-in reader.
- **Better downloads.** Internet Archive file picking now ignores decoy files (summary/introduction/preview/cover/metadata/etc.) and chooses the largest real EPUB/PDF/TXT/CBZ. When an open archive has no readable file, `BookContentService` tries the same title on Z-Library (when signed in) before falling back to the web preview.
- **EPUB assembled as the book is.** Navigation/TOC documents are skipped, the book's own headings are kept as headings (no invented labels), and all other paragraphs stay untouched. TXT keeps its own heading lines. Chapters map to pages for the contents sheet without inserting synthetic headings.

### 0.8.0 — z-lib.sk wrapper and anonymous reader
- **z-lib.sk is now the primary Z-Library host**: first in public-domain candidates, login entry (`https://z-lib.sk/login`), and reader candidates (`https://reader.z-lib.sk`).
- **Anonymous online reader.** `ZlibProvider.readerUrl(sha256)` no longer requires a session: it uses the stored reader host if known, otherwise probes, otherwise falls back to `https://reader.z-lib.sk/?source={sha256}`. The WebView handles the site's JS challenge.
- **New `ZlibSiteScreen` wrapper** around z-lib.sk: in-app WebView with our top bar, back handling, loading bar, mobile UA, JS/DOM storage, popup windows, safe-browsing off and Cloudflare "Ignore & Proceed" auto-click. Used for z-lib.sk home, search (`/s/{query}`), and book pages (`/book/{id}/{hash}`) — so the site's own organised reader runs inside Vellum without login.
- **Entry points:** Discover "Z-Library" card (home) and "Search z-lib.sk" row on every search; Profile "Browse z-lib.sk"; Book detail "Read online · no login" (reader URL when sha256 exists, otherwise the z-lib.sk book page). Login is now only needed for EAPI downloads/search.
- Tests: `ZlibSiteUrlsTest`.

### 0.9.0 — native Z-Library: no WebView anywhere

- **Removed every WebView from the Z-Library flow.** Deleted `ZlibWebLoginScreen`, `ZlibReaderScreen`, `ZlibSiteScreen`, `ZlibLoginFinalizer`, `ZlibCookieParser`, `ZlibSiteUrls` and their tests. No `WebView`, `WebViewClient`, `CookieManager`, `AndroidView` or `onPageFinished` remains in `data/provider/zlib/**` or `ui/screens/zlib/**`.
- **Native login.** `ZlibLoginScreen` is a pure Compose email/password form (email keyboard, password visibility toggle, inline errors, optional verification-code field for 2FA, optional personal-domain step). `ZlibAuthRepository` sends one form-encoded `POST /eapi/user/login` per user action, captures `remix_userid` / `remix_userkey` from the response (JSON or Set-Cookie headers), seeds quota from `/eapi/user/profile`, probes domains on login, and stores only the encrypted session — never the password.
- **Native search.** `ZlibSearchScreen` with 300 ms debounce, `POST /eapi/book/search` pagination (25 per page), native cards (cover, title, author, year, language, format, size) and native loading/empty/error/session-expired states.
- **Native book detail.** `ZlibBookDetailScreen` / `BookDetailRoute` route Z-Library books to a native detail screen with `GET /eapi/book/{id}/{hash}` metadata, a "X of Y downloads left today" quota indicator refreshed from profile, Download, Read (native reader, enabled only when downloaded), Save to Library and Like.
- **Native download.** `ZlibDownloadCoordinator` + `ZlibDownloadService` (foreground, `dataSync` type, low-importance progress notification, Retry action on failure). Quota is refreshed before every `/file` resolve; the single-use link is fetched on-device, streamed to app storage, imported into Room and never cached or sent to a backend. 404/403/410 re-resolves once.
- **Removed the online reader.** `ZlibProvider.readerUrl` is gone; the reader redirect path is never used. Downloaded books open in the Phase 3 native reader.
- **Error handling.** Wrong credentials, rate limit, captcha/challenge, network error, expired session, dead public domain (re-probe once), exhausted quota and expired file link each have explicit native states; no silent fallbacks and no automatic re-login.
- **Navigation/entry points.** Discover "Z-Library" card and search row, Profile "Search Z-Library" and the new `zlib_home?query=` / `zlib_login` routes all open the native screens. `BookDetailRoute` dispatches Z-Library books to the native detail screen; the generic detail screen no longer contains Z-Library or online-reader code.
- **Manifest.** Added `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_DATA_SYNC` permissions and the `ZlibDownloadService` declaration.
- **Tests.** New `ZlibAuthRepositoryTest` (form login, Set-Cookie fallback, personal domain from response/profile, invalid credentials, rate limit, challenge HTML/403, 2FA code field, network error, blank credentials, personal-domain step, domain helpers); `ZlibSessionTest` updated for `ZlibDomains`.
- Version 0.9.0.

### 0.10.0 — Vellum folder, unified reader, Z-Library as the primary provider

- **Fixed disappearing downloads.** `BookDao.upsert`/`upsertAll` now use Room `@Upsert` instead of `REPLACE` (which deleted the row and cascade-deleted `imported_files`, bookmarks, progress, likes and saves). Provider metadata/search refreshes merge `locallyImported`, `readUrl` and `createdAt` instead of overwriting them, and the Z-Library detail screen no longer replaces the Room-backed book with a fresh provider record. Downloaded books stay in Home, Library and the detail screen.
- **Persistent Vellum folder (`/storage/emulated/0/Vellum`).** New `VellumVault` mirrors the library and all activity to machine-readable JSON:
  - `library.json` — every downloaded, saved, liked, reading, bookmarked or shelved book with provider id (`source`, `sourceId`), metadata, local file reference (`localFile`), format/size/sha and `rawFile`.
  - `activity.json` — likes, saves, bookmarks, reading progress, reading history, collections, saved summaries, search history and reading stats.
  - `raw/<bookId>.json` — raw provider payloads (Z-Library EAPI book JSON) so a saved book can be fetched again by id.
  - Downloaded files land directly in the `Vellum/` root folder (Z-Library, Internet Archive and Gutenberg downloads), named after the book.
  - On fresh install or cleared app data, `VellumVault.restoreIfNeeded()` rebuilds Room from the folder; nothing is deleted unless the user taps **Profile → Remove all data** (which wipes the folder and every library table and signs out of Z-Library).
  - On launch without storage access, a native dialog asks to connect the folder: `MANAGE_EXTERNAL_STORAGE` (All files access) on Android 11+, `WRITE_EXTERNAL_STORAGE` + `requestLegacyExternalStorage` on Android 10. Dismissing ("Not now") keeps the app usable with internal storage.
- **Z-Library is the primary provider, not a separate section.** The dedicated Z-Library search screen/card was removed. Discover's main search includes Z-Library results first (above Google Books, Open Library and Internet Archive) when signed in; the provider registry order and Summaries feed queries do the same. Profile's "Search books" opens Discover. The native login screen and native Z-Library book detail/download flow remain.
- **One unified reader UI.** PDF/CBZ page reader now uses the same chrome as the text reader: header with cover/title/author, Save, Contents/More, page controls (Prev / Page X/Y / Next / Bookmark / Bookmarks), progress slider with percent and position, and the bottom Font / Theme / Spacing / Text size / Layout toolbar with the settings sheet.
- **Auto-hiding reader chrome.** Header, page controls, progress and toolbar hide after ~3.5 s of inactivity and toggle with a single tap on the page (both text and PDF/CBZ readers).
- **Separate Read and Download.** Book detail screens show **Read** (native reader when downloaded, otherwise the provider's reader when a preview URL exists) and a separate **Download** button. Non-downloaded provider previews open in `WebReaderScreen`, which now has working Save and Like buttons tied to the same book record.
- **Tab re-press.** Tapping the active bottom tab resets/refreshes it: Discover clears the search and returns to the main feed; Summaries refreshes the feed and scrolls to the top; Library resets the filter; Home and Profile scroll to the top.
- **Tests.** New `VaultCodecTest` (library JSON round-trip, optional fields, malformed input); version 0.10.0.

### 0.11.0 — appearances, reminder time, recent searches, read externally, summaries polish

- **Four appearances.** Profile → Appearance now offers **Light**, **Dark**, **Midnight** (default) and **System** (follows the device). `VellumColors` is now a dynamic palette applied by `VellumTheme`; gold-fill controls keep a dark on-gold colour in every appearance. The chosen appearance persists in `user_preferences` and is restored on launch.
- **Custom reading reminder time.** The daily reminder is no longer fixed at 20:00. Tap "Reading reminders" in Profile to pick any hour/minute (24-hour clock); the preference is stored (`reminder_hour` / `reminder_minute`) and `ReminderWorker` is rescheduled at that time when reminders are on.
- **Recent searches in Discover.** Recent searches now appear directly under the Discover search bar whenever the query is empty, in every mode, as tappable chips with a **Clear** action (and the old hidden block was removed).
- **Read externally without downloading.** Book details now show **Read externally** when the book is not downloaded (opens the in-app provider reader minted inside Vellum — no browser hand-off) and **Read** once downloaded (native reader by default). The download button is labelled **Download & read in-app** and opens the native reader automatically on completion.
  - Z-Library non-downloaded books: **Read externally** fetches the EAPI `/file` link into an app cache file and opens the native reader without adding the book to the library or the Vellum folder (uses one Z-Library quota download, shown in the UI). **Download & read in-app** keeps the permanent copy in `Vellum/` and the library.
  - Non-Z-Library providers: **Read externally** opens `WebReaderScreen`, which now supports page bookmarks (add/remove at the current scroll position, bookmarks sheet, jump-to-bookmark, delete) alongside Save and Like.
- **Summaries feed fixes.** Stable ordering by book id so background refreshes never reshuffle books already seen; fling limited to one book per swipe (`PagerSnapDistance.atMost(1)`) with stable keys; removed the nested vertical scroll inside cards so dragging anywhere switches books instead of fighting inner text. Summary section bodies are clipped with a tap-to-open full summary.
- Version 0.11.0.

### 0.12.0 — anonymous Z-Library first, reader zoom, stable reader layout

- **Z-Library works without login.** Search, book details and downloads now run anonymously against a healthy public host when there is no active session (or the stored session expired): `ZlibProvider` sends no remix headers, treats an expired session as anonymous, and an expired session is cleared and the request retried anonymously. Anonymous quota is tracked locally by `ZlibAnonymousQuota` (5 free downloads per UTC day, resets 00:00 UTC); signed-in users keep their profile quota. `/file` uses the personal domain only when signed in.
- **Z-Library is the default provider everywhere.** Discover search, Summaries feed queries and the provider registry always include Z-Library first (no login required). `BookContentService` now tries Z-Library **first** for Google Books, Open Library and Internet Archive books, falling back to the open archive only when Z-Library has no match or its download fails; Project Gutenberg keeps its Gutenberg source. Non-downloaded **Read externally** on generic book detail also tries Z-Library first (quick-read cache → native reader) and only then the provider's in-app reader.
- **Reader zoom.** Both readers gained pinch-to-zoom (two-finger gesture) and a `− 100% +` control with a live percentage meter in the chrome (tap the percentage to reset). Text reader zoom rescales font/line-height and re-paginates after the gesture settles; PDF/CBZ zoom scales the page (1×–4×) with pan while zoomed and disables page swipe until reset to 100%.
- **Reader layout no longer jumps when chrome hides.** The header and bottom controls are now overlays measured once; the page area keeps the same fixed padding whether the chrome is visible or auto-hidden, so pagination never reflows and the current line never jerks.
- **Tests.** New `ZlibProviderAnonymousTest` (anonymous search/details/quota, expired session treated as anonymous, no remix headers sent); version 0.12.0.

### 0.13.0 — anonymous Z-Library actually works (HTML fallback + native challenge solver)

- **Why 0.12.0 failed without login:** the EAPI (`/eapi/book/search`) rejects anonymous requests with `{"success":0,"error":"Access denied"}`; the website itself serves anonymous search/details/reader pages as server-rendered HTML behind a small browser check. 0.13.0 implements that native path.
- **New `ZlibWeb` (OkHttp + Jsoup, no WebView):**
  - Solves the z-lib.help SHA-1 proof-of-work challenge (`a0_0x2a54` → find `i` where SHA1(token+i)[n1..n1+1] == 0xB0 0x0B, set `c_token`/`c_time`) and the z-library.bz jhash challenge (`get_jhash(code)` → set `__jhash_`/`__jua_`), keeping cookies in memory and following redirects manually.
  - Scrapes `/s/{query}` `<z-bookcard>` results (id, hash, title, author, year, language, extension, size, cover, download token) into the same `zlib:{id}:{hash}` Book model.
  - Scrapes `/book/{hash}` for details (title, authors, description, publisher, ISBN, pages, year, language, cover), the "Read Online" reader link (`a.reader-link`) and the download link (`a.dlButton`).
- **Anonymous provider wiring:** when there is no active session, `ZlibProvider.search`/`details` use `ZlibWeb` (and fall back to it if EAPI fails with auth/protocol/network errors). `downloadRequest` resolves the anonymous `/dl` link with challenge cookies; `ZlibDownloadManager` sends those headers, refuses HTML "limit reached/login" pages as a clear failure instead of saving HTML as a book, and still works anonymously within the local 5/day allowance.
- **Read externally without login:** Z-Library books (and Z-Library matches found for other providers) now open Z-Library's online reader link inside Vellum's own in-app `WebReaderScreen` (minted reader with Save, Like and page bookmarks; no external browser). Downloaded books still open in the native reader by default.
- **Tests:** existing 53 unit tests kept; version 0.13.0.

### 0.14.0 — multiple free shadow libraries, long-press menus, official z-lib.sk

- **Multi-provider free sources on book details.** New `BookSourceRepository` resolves one selected book (title, author, ISBN when known) against every free provider and lists them by name with per-provider actions:
  - **Z-Library** (primary search), **LibGen** (`LibGenProvider`, libgen.li / libgen.is / libgen.rs / libgen.st HTML index, `/get.php?md5=` downloads), **Project Gutenberg** (`GutenbergSearch` over gutenberg.org), and **Internet Archive** (open files via `ArchiveDownloader`).
  - Each row shows `Read` + `Download`, or `Open` once that provider's copy is downloaded (`ImportedFileEntity.sourceUri = provider:<id>` / legacy zlib/archive/gutenberg URLs). Download saves into the Vellum folder and attaches to the current book record; Read without download uses Z-Library's online reader (in-app WebReader) or a cache-only quick read into the native reader. New `BookSourcesSection` composable is shown on both generic and Z-Library detail screens.
- **Delete + long-press (500 ms) menus.**
  - Library: every book row has a delete icon (with confirmation) and long-press opens a menu with Open, Favourite toggle, Bookmark toggle, Share and Delete from library & device. `LibraryRepository.deleteBook` now removes every downloaded file for the book.
  - Home: long-press the Continue Reading card opens a menu with **Remove from Continue Reading** (clears progress without deleting), **Mark as finished** (100% + finished stat) and **Remove from library**. Finished books no longer appear in Continue Reading.
- **Z-Library login screen** now shows: "Don't have a Z-Library account? Go to https://z-lib.sk and create a new account if you don't have one." (tappable link).
- **Official domain:** `https://z-library.bz` removed from all public/web candidate lists; `https://z-lib.sk` is first everywhere (EAPI probe, anonymous web search, reader candidates). Challenge message updated to z-lib.sk.
- **GlassCard** gained an optional `onLongClick` (combinedClickable) used by the new menus.
- Version 0.14.0.

### 0.14.1 — z-library.bz can no longer appear in reader / external read

- **Cause:** the reader page URL comes from Z-Library's HTML (`a.reader-link`) and legacy stored sessions/read URLs could still carry the clone domain `z-library.bz` (e.g. `reader.z-library.bz` or a session saved by an older version with `publicDomain = https://z-library.bz`), so "Read externally" could open a `z-library.bz` reader page.
- **Fix:** new `ZlibDomains.sanitizeOfficialUrl` / `sanitizeOfficialDomain` / `sanitizeSession` rewrite any `z-library.bz` / `zlib.bz` host to the official `z-lib.sk` host (`reader.z-library.bz` → `reader.z-lib.sk`).
  - `ZlibWeb.readerUrl` / `parseDetails` / `downloadTarget` sanitize every scraped reader, download and book URL before returning it.
  - `ZlibProvider.loadSession` and `ZlibSessionManager.refresh`/`save` migrate legacy sessions saved against the clone domain to `https://z-lib.sk` and persist the cleaned session.
  - `WebReaderScreen` sanitizes its URL before loading, so even legacy stored `readUrl` values can never load `z-library.bz`.
- Removed the remaining clone-domain comments from `ZlibWeb.kt`; new `ZlibDomainsTest` covers URL rewriting and session migration.
- Version 0.14.1.

### 0.15.0 — font picker (10 open-license fonts) and first-run Z-Library prompt

- **Profile → Preferences → Font.** New `VellumFont` picker with ten free, open-license sans/UI fonts bundled in `res/font` (variable TTFs registered with weight variation settings; Lato as static Light/Regular/Bold):
  - **Inter** (default, SIL OFL), **Roboto** (Apache 2.0), **Arimo · Arial-like** (Apache 2.0), **Open Sans** (SIL OFL), **Lato** (SIL OFL), **Nunito Sans** (SIL OFL), **Work Sans** (SIL OFL), **Source Sans 3** (SIL OFL), **Noto Sans** (SIL OFL), **IBM Plex Sans** (SIL OFL).
  - `VellumTheme` now takes `font: VellumFont`, applies it via `VellumFonts`, rebuilds `vellumTypography()` and re-keys the tree so every screen and component updates immediately. The reader engine keeps its own Serif/Sans toggle (`ReaderSerifFamily` / `ReaderSansFamily`). Choice persists in `user_preferences` (`app_font`).
- **First-run "Connect Z-Library" prompt.** After storage access is granted on a fresh install (and no Z-Library session exists yet), Vellum shows a simple dialog explaining that Z-Library powers search, book details, reading and downloads, with **Connect Z-Library** (opens native login) and **No thanks** (skip; search and the free daily allowance still work without an account). Shown once; skipped/marked done in `vellum_identity` prefs; auto-dismissed if a session already exists.
- Version 0.15.0.

### 1.0.38.1 — Public Release #38 (Version 1.0 · Commit 38 · Attempt 1)

First public signed release under the `<version number>.<commit>.<attempt>` scheme. Consolidates all Phase 0–3 work: native reader with zoom and auto-hiding stable chrome, Z-Library primary + anonymous fallback, LibGen/Gutenberg/Internet Archive multi-provider sources, Vellum folder persistence, delete/long-press menus, 10-font picker, first-run Z-Library prompt, signed release build and public changelog. Only Phases 0–3 are complete; Phase 4 and above are not started yet. Full notes: [CHANGELOG.md](CHANGELOG.md).

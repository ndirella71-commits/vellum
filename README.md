# Vellum — Premium Digital Book Reader

Vellum is an Android reading application built around a deep ink / midnight navy palette, champagne gold and warm ivory accents, Playfair Display headings and Manrope body copy.

**Phases 0–3 are implemented:** foundation + CI, the six reference screens with working interactions, the book ecosystem (Google Books, Open Library, Internet Archive, Z-Library), and the reading engine (EPUB, PDF, TXT, CBZ + Z-Library online reader).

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
| **Profile** | Reading stats, daily goal, reading reminders (WorkManager + notification permission), Z-Library connection (sign in via webview, quota badge, reconnect, sign out), optional Supabase account (sign in/up/out when configured), storage info, clear search history, about. |
| **Book detail** | Cover, metadata, availability chips, description, save/like, add to collection, open source link. For Z-Library: quota badge, zero-quota "Read online", device-side "Download to device", sign-in prompt when needed. For local books: "Read". |
| **Reader** | EPUB/TXT text reader with font size, line height, margins, serif/sans, four themes, paper textures (Linen/Grain/Vellum), page curvature, table of contents, bookmark, progress persistence, reading-time stats. PDF via platform PdfRenderer with page pager. CBZ image pages. CBR/MOBI import but report unsupported for in-app reading. |
| **Z-Library reader** | WebView at `{readerDomain}/?source={sha256}` — zero download quota. |
| **Z-Library login** | Webview-only cookie capture, domain probing, profile seeding, personal-domain prompt, encrypted session write. |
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

Only fixed values: EAPI paths, seed domain candidates, header names, cookie names, search form fields, response fields, auth failure markers, static user agents, timeouts (`8000 ms` probe, `20000 ms` request), search limits (`25` default, `100` max), login entry URL and the quota message. No token, cookie value, email or account id.

### Per-user session — `ZlibSession`

Fields: `appUserId`, `remixUserId`, `remixUserKey`, `email`, `personalDomain`, `publicDomain`, `readerDomain`, `downloadsLimit`, `downloadsUsed`, `capturedAt`, `lastQuotaRefreshAt`, `lastValidatedAt`, `expiresAt`. `toString()` is redacted.

### Encrypted store — `ZlibSessionStore`

`EncryptedZlibSessionStore` keeps one encrypted blob per `appUserId` in `zlib_session_store` SharedPreferences. Encryption is AES-256-GCM with a non-exportable Android Keystore key (`KeystoreCipher`). Excluded from cloud backup and device transfer. Never synced.

### Webview-only login — `ZlibWebLoginScreen`

1. Loads `https://z-library.ec/`.
2. Sets `CookieManager.setAcceptCookie(true)` and `setAcceptThirdPartyCookies(webView, true)` before load.
3. On every `onPageFinished`, reads `CookieManager.getCookie(url)` and parses it.
4. Login is complete only when **both** `remix_userid` and `remix_userkey` are present. Detection is by cookie, never by URL or title.
5. Finalize: probe public domain → probe reader domain → `GET /eapi/user/profile` to seed quota → prompt for `personalDomain` if missing → write encrypted session → close.
6. The app **never** calls `/eapi/user/login` and never performs a programmatic email/password login.

### Domain probing — `DomainProber`

- Public: `GET {candidate}/eapi/info/domains`; healthy = HTTP 200 and JSON containing `domains`. First healthy candidate wins.
- Reader: `HEAD {candidate}`; healthy = HTTP 200. First healthy candidate wins.
- Re-probe public domain on network/5xx failure; re-probe reader domain only when the reader redirect fails.
- Seed lists are candidates only; no live host is hardcoded.

### Quota — `QuotaPolicy` / `Quota`

- Before every `/file` call, `GET /eapi/user/profile` refreshes `downloads_limit` and `downloads_today`.
- If `downloads_today >= downloads_limit`, the download is refused with: `Daily Z-Library download limit reached. Resets at 00:00 UTC.`
- `QuotaBadge` renders `"7 of 10 left today"` (or "Daily limit reached").
- Quota is per-user; there is no shared pool or account aggregation.

### Session expiry

- Auth failure markers: `Please login` or `success:0`.
- On auth failure: no retry of the same call; `expiresAt` is set, download counters are cleared, and the UI prompts for webview re-login.
- Network/5xx failures re-probe the public domain and retry once; they never trigger re-login.

### Download path

1. Refresh quota via profile.
2. `GET {personalDomain}/eapi/book/{id}/{hash}/file` with the session's remix headers. `/file` always goes to `personalDomain`.
3. Parse `downloadLink` (or `file.downloadLink`).
4. `ZlibDownloadManager` fetches the link immediately from the same device, streams it to `filesDir/books/`, hashes it, and records only the path in Room. The link is never cached, persisted, or sent to a backend.
5. `downloadsUsed` is incremented in the session store.

### Reader path (zero quota)

`{readerDomain}/?source={sha256}` — opened in `ZlibReaderScreen` WebView. Uses no download quota.

### Provider mapping — `ZlibProvider`

- `source = "zlib"`, `sourceId = "{id}:{hash}"`, `license = "shadow"`.
- Maps `title`, `author` (split on `, ; & /`), `year`, `language`, `extension` → formats, `filesizeString` → size, `md5`, `sha256`.
- Availability: `metadata = true`, `preview = true`, `download = true`, `borrow = false`.
- Suspend API: `search(...)`, `details(id, hash)`, `quota()`, `downloadUrl(id, hash)`, `readerUrl(sha256)`.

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

## 13. Roadmap

| Phase | Scope |
|---|---|
| **0 (done)** | Foundation, design system, Room, providers, Supabase scaffolding, file import, Z-Library scaffolding, CI APK |
| **1 (done)** | Six reference screens with real navigation and interactions |
| **2 (done)** | Google Books, Open Library, Internet Archive connectors; search UI; Z-Library search/download/reader wiring |
| **3 (done)** | EPUB/PDF/TXT/CBZ reading engine, paper textures, page curvature, typography controls, Z-Library online reader WebView |
| 4 | Personalised, continuously expanding summary library |
| 5 | Accounts, sync, likes, bookmarks, collections, recommendations |
| 6 | Performance, animations, accessibility, testing, release APK |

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

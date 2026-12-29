# Vellum — Premium Digital Book Reader

Vellum is an Android reading application built around a deep ink / midnight navy palette, champagne gold and warm ivory accents, Playfair Display headings and Manrope body copy. Phase 0 establishes the foundation: architecture, design system, database, provider abstractions, Z-Library scaffolding, file import and a GitHub Actions APK pipeline.

> **Phase 0 scope.** The five tabs are carefully designed structural shells. They show real local data where it exists (imported books, counts) and honest placeholders where features arrive in later phases. No fabricated catalogue content.

---

## 1. Technology

| Layer | Choice |
|---|---|
| Language | Kotlin 2.0.21 |
| UI | Jetpack Compose (BOM 2024.12.01), Material 3 as a base with a fully custom theme |
| Build | Gradle 8.9, AGP 8.7.3, Kotlin DSL, version catalog |
| Database | Room 2.6.1 (KSP), exported schema, explicit migrations |
| Background | WorkManager 2.10.0 (only scheduled when Supabase is configured) |
| Navigation | Navigation Compose 2.8.5, state-preserving tab switching |
| Architecture | MVVM + repository pattern, manual DI (`AppContainer`) |
| Async | Coroutines + Flow |
| Network | OkHttp 4.12.0 (no provider SDKs) |
| Images | Coil 2.7.0 |
| Min / target SDK | 29 (Android 10) / 35 |

No experimental dependencies. No Hilt, no Supabase SDK, no Tink — the surface is small and stable.

---

## 2. Project structure

```
vellum/
├── .github/workflows/android.yml      # CI: test + assemble + upload APK
├── gradle/libs.versions.toml          # single source of dependency versions
├── app/
│   ├── build.gradle.kts
│   ├── schemas/                       # Room schema JSON (generated on build)
│   └── src/
│       ├── main/java/com/vellum/reader/
│       │   ├── VellumApplication.kt   # owns AppContainer
│       │   ├── MainActivity.kt        # edge-to-edge Compose host
│       │   ├── di/AppContainer.kt     # manual dependency graph
│       │   ├── core/
│       │   │   ├── result/            # AppResult / AppError
│       │   │   ├── storage/           # KeystoreCipher (AES-256-GCM)
│       │   │   └── util/              # TimeProvider
│       │   ├── domain/model/          # Book, Quota, Library, Import models
│       │   ├── data/
│       │   │   ├── local/             # Room database, entities, DAOs, converters
│       │   │   ├── provider/          # BookProvider + repositories + registry
│       │   │   │   └── zlib/          # Z-Library EAPI contract & provider
│       │   │   ├── repository/        # Library, Preferences, Stats, Summary, Interest
│       │   │   ├── sync/              # Auth/Sync abstractions, SyncWorker
│       │   │   │   └── supabase/      # Config + REST client (optional)
│       │   │   └── importfile/        # SAF importer + ReaderEngine abstraction
│       │   └── ui/
│       │       ├── theme/             # Color, Type, Shape, Theme
│       │       ├── components/        # GlassCard, GoldButton, BookCover, QuotaBadge…
│       │       ├── navigation/        # VellumDestination, bottom bar, NavHost
│       │       └── screens/           # home, discover, library, summaries, profile, zlib
│       └── test/                      # JVM unit tests (cookie, probe, quota, session)
```

### Architectural decisions

- **Single module for Phase 0.** Fast CI, one dependency graph. Feature modules can split out when the reading engine and summaries grow.
- **Manual DI.** `AppContainer` is the one place every wiring decision is visible. No annotation processing beyond Room.
- **Provider-independent catalogue.** `BookProvider` is the only contract above connectors. `ProviderRegistry` holds them; `BookSearchRepository`, `BookMetadataRepository`, `BookCoverRepository`, `BookAvailabilityRepository` and `BookImportRepository` sit above it. Adding Google Books / Open Library / Internet Archive later is one class + one `register()` call.
- **Availability is explicit.** Every `Book` carries `metadata`, `preview`, `borrow`, `download`, `locallyImported` flags so the UI never guesses what a record can do.
- **Offline-first.** Room is the local source of truth. Supabase is optional and disabled by default; the app compiles and runs with no account and no network.
- **Files are not rows.** Imported ebooks are copied into `filesDir/books/` and referenced by path; Room stores only metadata and provenance.
- **Migrations are explicit.** `VellumDatabase` exports its schema to `app/schemas/` (version 1 is committed at `app/schemas/com.vellum.reader.data.local.VellumDatabase/1.json`). Every future version bump adds a `Migration` to `VellumDatabase.MIGRATIONS`; there is no destructive fallback.

---

## 3. Visual identity

- **Palette** (`ui/theme/Color.kt`): Ink `#07080C`, Midnight `#0B0E17`, Navy `#101728`, Surface `#12141C`, Gold `#D9B36C`, GoldBright `#E8C98A`, Ivory `#F3EBDD`, Slate `#8A8F9C`.
- **Type** (`ui/theme/Type.kt`): bundled Playfair Display (variable) for display/headline/title, Manrope (variable) for body/labels. No downloadable fonts, no network dependency.
- **Surfaces** (`ui/components/GlassCard.kt`): matte vertical gradient, hairline champagne border, restrained corner glow in `VellumBackground`.
- **Components**: `GlassCard`, `GlassPill`, `GoldButton`, `GhostButton`, `IconCircleButton`, `SectionHeader`, `VellumChip`, `EmptyState`, `BookCover`, `QuotaBadge`, `StatRing`, `VellumTopBar`, `VellumBottomBar`.
- **Navigation**: five persistent destinations (Home, Discover, Library, Summaries, Profile). Tab switches use `popUpTo(start) { saveState = true }`, `launchSingleTop`, `restoreState = true`, so scroll position and UI state survive. No social popups; unread indicators are the planned notification pattern.

---

## 4. Database foundation

`VellumDatabase` (version 1) contains:

| Entity | Purpose |
|---|---|
| `BookEntity`, `AuthorEntity`, `BookAuthorCrossRef` | Catalogue records and authorship |
| `BookEditionEntity` | Format/edition variants |
| `ImportedFileEntity` | SAF provenance + local path (never bytes) |
| `ReadingProgressEntity`, `ReadingHistoryEntity` | Position and session history |
| `LikeEntity`, `SavedBookEntity`, `SavedSummaryEntity` | Personal signals |
| `CollectionEntity`, `CollectionBookCrossRef` | Named shelves |
| `UserPreferenceEntity` | Key/value preferences |
| `ReadingStatEntity` | Daily minutes/pages/finished |
| `SearchHistoryEntity`, `UserInterestEntity` | Discovery inputs |
| `PendingSyncEntity` | Offline outbox for future cloud sync |

Repositories: `LibraryRepository`, `PreferencesRepository`, `StatsRepository`, `SummaryRepository`, `InterestRepository`, plus the provider repositories.

---

## 5. Supabase scaffolding (optional)

- `SupabaseConfig` reads `BuildConfig.SUPABASE_URL` / `SUPABASE_ANON_KEY`, which come from Gradle properties `VELLUM_SUPABASE_URL` / `VELLUM_SUPABASE_ANON_KEY`. Both default to empty.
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

## 6. File import foundation

- `BookFileImporter` uses the Storage Access Framework URI, copies the stream into `filesDir/books/<uuid>.<ext>`, computes SHA-256 while copying, and records `ImportedFileEntity` with the original URI, name, MIME, format, size and hash.
- Supported formats: EPUB, PDF, TXT, CBZ, CBR, MOBI. Unknown types are rejected with a clear message.
- `ReaderEngine` / `ReaderSession` / `ReaderEngineRegistry` define the rendering abstraction. Phase 0 registers no engines; metadata falls back to the filename. Phase 3 registers EPUB/PDF/etc.
- The Library tab has a working **Import** button (SAF picker) and lists imported books from Room.

---

## 7. Z-Library integration contract

Z-Library is a first-class provider using its unofficial EAPI. The implementation follows the contract exactly.

### Device-side only

All EAPI calls originate on the device. `/file` links are IP-bound, so a backend cannot resolve them for the client. Each user has their own rate-limit budget and quota. Supabase never sees Z-Library credentials.

### Static constants — `ZlibConstants`

Contains only fixed values: EAPI paths, seed domain candidates, header names, cookie names, search form fields, response fields, auth failure markers, static user agents, timeouts (`8000 ms` probe, `20000 ms` request), search limits (`25` default, `100` max), login entry URL and the quota message. No token, cookie value, email or account id.

### Per-user session — `ZlibSession`

Fields: `appUserId`, `remixUserId`, `remixUserKey`, `email`, `personalDomain`, `publicDomain`, `readerDomain`, `downloadsLimit`, `downloadsUsed`, `capturedAt`, `lastQuotaRefreshAt`, `lastValidatedAt`, `expiresAt`. `toString()` is redacted so credentials never reach a log line.

### Encrypted store — `ZlibSessionStore`

`EncryptedZlibSessionStore` keeps one encrypted blob per `appUserId` in `zlib_session_store` SharedPreferences. Encryption is AES-256-GCM with a non-exportable Android Keystore key (`KeystoreCipher`). The store is excluded from cloud backup and device transfer. It is never synced.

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
- On auth failure: no retry of the same call; `expiresAt` is set, download counters are cleared, and the UI prompts for webview re-login. The webview flow rewrites the session.
- Network/5xx failures re-probe the public domain and retry once; they never trigger re-login.

### Download path

1. Refresh quota via profile.
2. `GET {personalDomain}/eapi/book/{id}/{hash}/file` with the session's remix headers. `/file` always goes to `personalDomain`.
3. Parse `downloadLink` (or `file.downloadLink`).
4. Return the link to the caller, who must fetch it immediately from the same device. It is never cached, persisted, or sent to a backend.
5. `downloadsUsed` is incremented in the session store.

### Reader path (zero quota)

`{readerDomain}/?source={sha256}` — opened in a WebView in Phase 2/3. Uses no download quota.

### Provider mapping — `ZlibProvider`

- `source = "zlib"`, `sourceId = "{id}:{hash}"`, `license = "shadow"`.
- Maps `title`, `author` (split on `, ; & /`), `year`, `language`, `extension` → formats, `filesizeString` → size, `md5`, `sha256`.
- Availability: `metadata = true`, `preview = true`, `download = true`, `borrow = false`.
- Suspend API: `search(...)`, `details(id, hash)`, `quota()`, `downloadUrl(id, hash)`, `readerUrl(sha256)`.

### Phase 0 boundary

The provider is implemented and unit-tested at the logic level, but **not surfaced** in Home / Discover / Library. Phase 2 wires it into `BookSearchRepository`, search UI, download and reader flows.

---

## 8. Build pipeline — GitHub Actions

Workflow: `.github/workflows/android.yml`

- Triggers: every push, every pull request, manual `workflow_dispatch`.
- JDK 17 (Temurin), Gradle 8.9 via wrapper, `gradle/actions/setup-gradle` caching, wrapper validation.
- Runs `./gradlew testDebugUnitTest` then `./gradlew assembleDebug`.
- Uploads `app/build/outputs/apk/debug/app-debug.apk` as artifact **`vellum-debug-apk`** (30-day retention) and test reports as **`test-reports`**.
- Fails the job if tests or compilation fail, or if the APK is missing.
- No Z-Library or Supabase secrets are needed for CI. Nothing device-side is configured in the workflow.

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

## 9. Performance notes (Redmi K20 / Android 10)

- Lazy lists everywhere; no full catalogue is ever loaded into memory.
- Repository-level caching in Room; provider results are paginated (`page`, `limit`).
- Coil handles cover memory/disk caching.
- No background services; WorkManager is scheduled only when Supabase is configured.
- `collectAsStateWithLifecycle` and `WhileSubscribed(5_000)` prevent off-screen collection.
- Single `OkHttpClient` shared across providers; per-call timeouts derived without rebuilding the pool.
- Compose state is hoisted and `remember`/`rememberSaveable` used to avoid needless recomposition.

---

## 10. Roadmap

| Phase | Scope |
|---|---|
| **0 (done)** | Foundation, design system, Room, providers, Supabase scaffolding, file import, Z-Library scaffolding, CI APK |
| 1 | Recreate the six reference screens with real navigation and interactions |
| 2 | Catalogue connectors (Google Books, Open Library, Internet Archive, public domain), search UI, wire Z-Library search/download/reader |
| 3 | Reading engine: EPUB/PDF rendering, paper textures, typography controls, Z-Library online reader WebView |
| 4 | Personalised summary library |
| 5 | Accounts, sync, likes, bookmarks, collections, recommendations |
| 6 | Performance, animations, accessibility, testing, release APK |

---

## 11. Unit tests

`app/src/test/java/com/vellum/reader/data/provider/zlib/`

- `ZlibCookieParserTest` — cookie header parsing, `=` in values, malformed segments, both-cookie login detection.
- `DomainProberTest` — first healthy public/reader candidate selection, rejection of 200 without `domains`, network failure skipping, timeout usage, trailing-slash normalisation.
- `QuotaPolicyTest` — allow/refuse boundaries, exact refusal message, remaining clamping, profile clamping.
- `ZlibSessionTest` — JSON round-trip, null expiry, corrupt input, redacted `toString`, domain normalisation.

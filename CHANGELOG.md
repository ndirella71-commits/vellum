# Vellum Changelog

Version scheme: `<version number>.<commit>.<attempt>` — e.g. **1.0.38.1** = Version 1.0, Commit 38, Attempt 1.

---

## 1.0.38.1 — Public Release #38

**Version number:** 1.0 · **Commit:** 38 · **Attempt:** 1
**Phases complete:** 0–3. **Phase 4 and up:** not started yet.

First public signed release under the new versioning scheme. Consolidates the full Phase 0–3 feature set.

### Reading engine
- Native EPUB, PDF, TXT and CBZ readers (CBR/MOBI import supported, in-app reading reports unsupported).
- Line-accurate text pagination with `TextMeasurer`; justified serif/sans body; first-line indent; real book headings only (no invented "Chapter N").
- Four reader themes (Ink / Paper / Sepia / Midnight), paper textures (Linen / Grain / Vellum), page curvature, typography controls.
- Page controls: Previous / Page X / Y jump dialog / Next / bookmark toggle / bookmarks sheet; bookmarks persisted in Room (schema v4).
- Unified reader chrome across text and PDF/CBZ readers; auto-hides after ~3.5 s and toggles with a single tap; page layout stays fixed when chrome hides (no reflow/jerk).
- Pinch-to-zoom and `− 100% +` zoom meter (tap percentage to reset); PDF/CBZ 1×–4× zoom with pan.

### Book ecosystem & free providers
- **Z-Library (primary)**: native Compose login/search/details/download via EAPI; one form-encoded `/eapi/user/login` per user action; encrypted per-user session (Keystore AES-256-GCM); optional personal domain; quota badge and 00:00 UTC reset message.
- **Anonymous Z-Library**: native HTML fallback (`ZlibWeb`, OkHttp + Jsoup, no WebView) with a native z-lib.help SHA-1 proof-of-work solver; search, details, Read Online and download links work without an account; local anonymous quota (5/day UTC).
- **Official domain**: `z-lib.sk` is first everywhere; clone domains (`z-library.bz` / `zlib.bz`) are rewritten to `z-lib.sk` for reader URLs, download links and legacy sessions.
- **LibGen** (`libgen.li` / `libgen.is` / `libgen.rs` / `libgen.st`), **Project Gutenberg**, **Internet Archive**, **Open Library**, **Google Books**.
- **Multi-provider Sources list** on book details: Z-Library, LibGen, Project Gutenberg, Internet Archive — each row offers **Read** + **Download**, or **Open** once that provider's copy is downloaded.
- Z-Library-first resolution for other catalogue books; alternatives only when Z-Library has no match or its download fails.
- Read without downloading: Z-Library online reader opens in Vellum's in-app `WebReaderScreen` (Save, Like, page bookmarks); LibGen/Gutenberg quick-read to cache into the native reader. Downloaded books always open in the native reader.
- Foreground download service with quiet progress notification and Retry action; files download into the Vellum folder.

### Vellum folder (persistent local storage)
- `/storage/emulated/0/Vellum` with `library.json` (books, provider ids, local file refs, raw-file links), `activity.json` (likes, saves, bookmarks, progress, history, collections, saved summaries, search history, stats), `raw/<bookId>.json` (raw provider payloads) and downloaded book files in the folder root.
- Restores Room on fresh install or after app data is cleared; nothing is deleted until **Profile → Remove all data**.
- First-run storage-access prompt (All-files access on Android 11+, legacy storage permission on Android 10).

### Screens & UX
- **Home**: greeting, Continue Reading (long-press: Remove from Continue Reading, Mark as finished, Remove from library), Your Library, Reading Streak, recommended summary.
- **Discover**: Z-Library-first search across providers, modes, curated collection, trending, genre grid, recent searches under the search bar with Clear, Load more.
- **Library**: filters, stats, collections, Recently Added list, delete icon per book (with confirmation) and long-press menu (Open, Favourite, Bookmark, Share, Delete from library & device).
- **Summaries**: vertical book pager + horizontal section pager, stable ordering, one-book-per-swipe fling, no nested vertical scroll, like/save/share, Explore author, Read Full Book.
- **Profile**: stats, daily goal, Appearance (Light / Dark / Midnight / System), **Font picker** (10 open-license fonts: Inter default, Roboto, Arimo · Arial-like, Open Sans, Lato, Nunito Sans, Work Sans, Source Sans 3, Noto Sans, IBM Plex Sans), custom **reading reminder time**, Z-Library card, Vellum folder info, Remove all data, About.
- **Tab re-press**: tapping the active tab resets/refreshes it (Discover clears search to main feed, Summaries refreshes, Library resets filter, Home/Profile scroll to top).
- **First-run Z-Library prompt** after storage access: explains that Vellum depends on Z-Library for almost all tasks; **Connect Z-Library** or **No thanks**.
- Z-Library login screen includes "Go to https://z-lib.sk and create a new account if you don't have one."

### Build, signing & CI
- Version variables in `gradle.properties` (`vellum.version.number=1.0`, `vellum.version.commit=38`, `vellum.version.attempt=1`) → `versionName 1.0.38.1`, `versionCode 1003801`, `BuildConfig.VELLUM_VERSION_*`.
- Signed release build via `keystore.properties` + `app/vellum-release.p12` (PKCS12, alias `vellum`); CI builds `assembleRelease` and uploads the signed `vellum-release-apk` artifact plus debug APK, test reports and Room schema.
- 55 unit tests passing.

---

### Earlier internal history (pre-1.0 scheme)
- **0.15.0** — 10-font app font picker; first-run Z-Library connect prompt.
- **0.14.1** — rewrite legacy `z-library.bz` reader/session/read URLs to `z-lib.sk`.
- **0.14.0** — multiple free shadow libraries (Z-Library, LibGen, Gutenberg, Internet Archive), delete + long-press menus, official `z-lib.sk`.
- **0.13.0** — anonymous Z-Library HTML search/details/reader with native challenge solver; minted in-app reader fallback.
- **0.12.0** — anonymous Z-Library first everywhere, reader zoom, stable reader layout.
- **0.11.0** — appearances, custom reminder time, recent searches, Read externally, summaries fixes.
- **0.10.0** — Vellum folder, unified reader, Z-Library as primary provider, tab re-select.
- **0.9.0** — native Z-Library flow (no WebView anywhere).
- **0.1.0–0.8.0** — Phases 0–3 foundation, screens, catalogue connectors, reading engine, pagination, bookmarks, summaries, reader themes, downloads.

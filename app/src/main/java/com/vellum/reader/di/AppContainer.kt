package com.vellum.reader.di

import android.content.Context
import androidx.room.Room
import com.vellum.reader.core.storage.KeystoreCipher
import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.importfile.BookFileImporter
import com.vellum.reader.data.importfile.reader.CbzReaderEngine
import com.vellum.reader.data.importfile.reader.EpubReaderEngine
import com.vellum.reader.data.importfile.reader.PdfReaderEngine
import com.vellum.reader.data.importfile.reader.ReaderEngineRegistry
import com.vellum.reader.data.importfile.reader.TxtReaderEngine
import com.vellum.reader.data.local.VellumDatabase
import com.vellum.reader.data.provider.ArchiveDownloader
import com.vellum.reader.data.provider.BookAvailabilityRepository
import com.vellum.reader.data.provider.BookContentService
import com.vellum.reader.data.provider.BookCoverRepository
import com.vellum.reader.data.provider.BookImportRepository
import com.vellum.reader.data.provider.BookMetadataRepository
import com.vellum.reader.data.provider.BookSearchRepository
import com.vellum.reader.data.provider.DefaultBookAvailabilityRepository
import com.vellum.reader.data.provider.DefaultBookCoverRepository
import com.vellum.reader.data.provider.DefaultBookMetadataRepository
import com.vellum.reader.data.provider.DefaultBookSearchRepository
import com.vellum.reader.data.provider.BookSourceRepository
import com.vellum.reader.data.provider.ExternalBookDownloader
import com.vellum.reader.data.provider.GoogleBooksProvider
import com.vellum.reader.data.provider.GutenbergDownloader
import com.vellum.reader.data.provider.GutenbergSearch
import com.vellum.reader.data.provider.LibGenProvider
import com.vellum.reader.data.provider.InternetArchiveProvider
import com.vellum.reader.data.provider.OpenLibraryProvider
import com.vellum.reader.data.provider.ProviderHttpClient
import com.vellum.reader.data.provider.ProviderRegistry
import com.vellum.reader.data.provider.zlib.DomainProber
import com.vellum.reader.data.provider.zlib.EncryptedZlibSessionStore
import com.vellum.reader.data.provider.zlib.HttpTransport
import com.vellum.reader.data.provider.zlib.OkHttpTransport
import com.vellum.reader.data.provider.zlib.ZlibAnonymousQuota
import com.vellum.reader.data.provider.zlib.ZlibDownloadManager
import com.vellum.reader.data.provider.zlib.ZlibAuthRepository
import com.vellum.reader.data.provider.zlib.ZlibDownloadCoordinator
import com.vellum.reader.data.provider.zlib.ZlibProvider
import com.vellum.reader.data.provider.zlib.ZlibSessionManager
import com.vellum.reader.data.provider.zlib.ZlibWeb
import com.vellum.reader.data.provider.zlib.ZlibSessionStore
import com.vellum.reader.data.repository.DefaultInterestRepository
import com.vellum.reader.data.repository.DefaultLibraryRepository
import com.vellum.reader.data.repository.DefaultPreferencesRepository
import com.vellum.reader.data.repository.DefaultReaderSettingsRepository
import com.vellum.reader.data.repository.DefaultStatsRepository
import com.vellum.reader.data.repository.DefaultSummaryRepository
import com.vellum.reader.data.repository.InterestRepository
import com.vellum.reader.data.repository.LibraryRepository
import com.vellum.reader.data.repository.PreferencesRepository
import com.vellum.reader.data.repository.ReaderSettingsRepository
import com.vellum.reader.data.repository.StatsRepository
import com.vellum.reader.data.repository.SummaryRepository
import com.vellum.reader.data.repository.SummarySeed
import com.vellum.reader.data.sync.AuthRepository
import com.vellum.reader.data.sync.DefaultSyncRepository
import com.vellum.reader.data.sync.SupabaseAuthRepository
import com.vellum.reader.data.sync.SyncRepository
import com.vellum.reader.data.sync.SyncScheduler
import com.vellum.reader.data.sync.supabase.HttpSupabaseClient
import com.vellum.reader.data.sync.supabase.NoopSupabaseClient
import com.vellum.reader.data.sync.supabase.SupabaseClient
import com.vellum.reader.data.sync.supabase.SupabaseConfig
import com.vellum.reader.data.vault.VellumVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.util.UUID

/**
 * Manual dependency graph. One place to see every wiring decision; no DI framework needed
 * for a single-module build.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val clock = TimeProvider.Default
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: VellumDatabase = Room.databaseBuilder(
        appContext,
        VellumDatabase::class.java,
        VellumDatabase.NAME,
    )
        .addMigrations(*VellumDatabase.MIGRATIONS)
        .build()

    /** Device-local identity until accounts arrive in Phase 5. */
    val localAppUserId: String = run {
        val prefs = appContext.getSharedPreferences("vellum_identity", Context.MODE_PRIVATE)
        prefs.getString("app_user_id", null)
            ?: UUID.randomUUID().toString().also { prefs.edit().putString("app_user_id", it).apply() }
    }

    /** Persistent machine-readable Vellum folder on shared storage (/sdcard/Vellum). */
    val vellumVault: VellumVault = VellumVault(appContext, database, clock)

    private val httpClient = OkHttpClient()
    private val transport: HttpTransport = OkHttpTransport(httpClient)
    private val prober = DomainProber(transport)
    private val cipher = KeystoreCipher()

    // Z-Library: device-side only, encrypted per-user session, never synced.
    val zlibSessionStore: ZlibSessionStore = EncryptedZlibSessionStore(appContext, cipher)
    val zlibSessionManager: ZlibSessionManager = ZlibSessionManager(zlibSessionStore) { localAppUserId }
    /** Local anonymous (no-login) Z-Library quota: 5 free downloads per UTC day. */
    val zlibAnonymousQuota: ZlibAnonymousQuota = ZlibAnonymousQuota(appContext, clock)
    /** Native anonymous web client (solves site challenges, scrapes HTML; no WebView). */
    val zlibWeb: ZlibWeb = ZlibWeb(httpClient)
    val zlibProvider: ZlibProvider = ZlibProvider(
        store = zlibSessionStore,
        transport = transport,
        prober = prober,
        appUserIdProvider = { localAppUserId },
        anonymousQuota = zlibAnonymousQuota,
        web = zlibWeb,
        clock = clock,
    )
    val zlibAuthRepository: ZlibAuthRepository = ZlibAuthRepository(
        prober = prober,
        transport = transport,
        sessionManager = zlibSessionManager,
        appUserIdProvider = { localAppUserId },
        clock = clock,
    )
    val zlibDownloadCoordinator: ZlibDownloadCoordinator = ZlibDownloadCoordinator(appContext)
    val zlibDownloadManager: ZlibDownloadManager = ZlibDownloadManager(
        context = appContext,
        provider = zlibProvider,
        store = zlibSessionStore,
        appUserIdProvider = { localAppUserId },
        bookDao = database.bookDao(),
        authorDao = database.authorDao(),
        importedFileDao = database.importedFileDao(),
        httpClient = httpClient,
        vault = vellumVault,
        anonymousQuota = zlibAnonymousQuota,
        clock = clock,
    )

    // Z-Library is the primary provider: its results come first, above Google Books/Open Library.
    private val providerHttp = ProviderHttpClient(httpClient)
    val googleBooksProvider = GoogleBooksProvider(providerHttp)
    val openLibraryProvider = OpenLibraryProvider(providerHttp)
    val internetArchiveProvider = InternetArchiveProvider(providerHttp)
    val providerRegistry: ProviderRegistry = ProviderRegistry(
        listOf(zlibProvider, googleBooksProvider, openLibraryProvider, internetArchiveProvider),
    )

    val bookSearchRepository: BookSearchRepository = DefaultBookSearchRepository(
        registry = providerRegistry,
        bookDao = database.bookDao(),
        authorDao = database.authorDao(),
        searchHistoryDao = database.searchHistoryDao(),
        vault = vellumVault,
        clock = clock,
    )
    val bookMetadataRepository: BookMetadataRepository = DefaultBookMetadataRepository(
        registry = providerRegistry,
        bookDao = database.bookDao(),
        authorDao = database.authorDao(),
        editionDao = database.editionDao(),
        vault = vellumVault,
        clock = clock,
    )
    val bookCoverRepository: BookCoverRepository = DefaultBookCoverRepository(providerRegistry)
    val bookAvailabilityRepository: BookAvailabilityRepository =
        DefaultBookAvailabilityRepository(database.importedFileDao())

    // Content resolution: everything readable lands in the single built-in reader.
    val archiveDownloader: ArchiveDownloader = ArchiveDownloader(
        context = appContext,
        client = httpClient,
        bookDao = database.bookDao(),
        importedFileDao = database.importedFileDao(),
        vault = vellumVault,
        clock = clock,
    )
    val gutenbergDownloader: GutenbergDownloader = GutenbergDownloader(
        context = appContext,
        client = httpClient,
        bookDao = database.bookDao(),
        importedFileDao = database.importedFileDao(),
        vault = vellumVault,
        clock = clock,
    )
    // Multi-provider free sources: LibGen + Project Gutenberg + Internet Archive + Z-Library.
    val libGenProvider: LibGenProvider = LibGenProvider(httpClient)
    val gutenbergSearch: GutenbergSearch = GutenbergSearch(httpClient)
    val externalBookDownloader: ExternalBookDownloader = ExternalBookDownloader(
        context = appContext,
        httpClient = httpClient,
        bookDao = database.bookDao(),
        authorDao = database.authorDao(),
        importedFileDao = database.importedFileDao(),
        vault = vellumVault,
        clock = clock,
    )
    val bookSourceRepository: BookSourceRepository = BookSourceRepository(
        context = appContext,
        zlibProvider = zlibProvider,
        zlibDownloadManager = zlibDownloadManager,
        zlibSessionStore = zlibSessionStore,
        appUserIdProvider = { localAppUserId },
        anonymousQuota = zlibAnonymousQuota,
        libGen = libGenProvider,
        gutenbergSearch = gutenbergSearch,
        archiveDownloader = archiveDownloader,
        externalDownloader = externalBookDownloader,
        importedFileDao = database.importedFileDao(),
    )
    val bookContentService: BookContentService = BookContentService(
        importedFileDao = database.importedFileDao(),
        bookDao = database.bookDao(),
        zlibDownloadManager = zlibDownloadManager,
        zlibProvider = zlibProvider,
        archiveDownloader = archiveDownloader,
        clock = clock,
    )

    // Reader engines: TXT, EPUB, PDF, CBZ. CBR/MOBI import but report unsupported for reading.
    val readerEngineRegistry: ReaderEngineRegistry = ReaderEngineRegistry(
        listOf(
            TxtReaderEngine(),
            EpubReaderEngine(File(appContext.filesDir, "covers")),
            PdfReaderEngine(),
            CbzReaderEngine(),
        ),
    )
    val bookImportRepository: BookImportRepository = BookFileImporter(
        context = appContext,
        bookDao = database.bookDao(),
        authorDao = database.authorDao(),
        importedFileDao = database.importedFileDao(),
        engineRegistry = readerEngineRegistry,
        clock = clock,
    )

    val libraryRepository: LibraryRepository = DefaultLibraryRepository(
        bookDao = database.bookDao(),
        authorDao = database.authorDao(),
        progressDao = database.progressDao(),
        historyDao = database.historyDao(),
        likeDao = database.likeDao(),
        savedBookDao = database.savedBookDao(),
        collectionDao = database.collectionDao(),
        importedFileDao = database.importedFileDao(),
        bookmarkDao = database.bookmarkDao(),
        clock = clock,
    )
    val preferencesRepository: PreferencesRepository = DefaultPreferencesRepository(database.preferenceDao())
    val readerSettingsRepository: ReaderSettingsRepository = DefaultReaderSettingsRepository(database.preferenceDao())
    val statsRepository: StatsRepository = DefaultStatsRepository(database.statDao(), clock)
    val summaryRepository: SummaryRepository = DefaultSummaryRepository(database.summaryDao())
    val interestRepository: InterestRepository = DefaultInterestRepository(database.interestDao())

    // Supabase: optional. Empty config → Noop client, zero network calls, zero background work.
    val supabaseConfig: SupabaseConfig = SupabaseConfig.fromBuildConfig()
    private val supabaseClient: SupabaseClient =
        if (supabaseConfig.isConfigured) HttpSupabaseClient(supabaseConfig, httpClient) else NoopSupabaseClient()
    val authRepository: AuthRepository = SupabaseAuthRepository(supabaseClient)
    val syncRepository: SyncRepository = DefaultSyncRepository(database.syncDao(), supabaseClient, clock)

    init {
        if (supabaseConfig.isConfigured) {
            SyncScheduler.schedule(appContext)
        }
        appScope.launch {
            zlibSessionManager.refresh()
            summaryRepository.seedIfEmpty(SummarySeed.summaries)
            if (vellumVault.hasAccess()) {
                vellumVault.onAccessGranted()
            }
        }
    }

    /** Called from the storage-access dialog when permission is granted. */
    fun onVaultAccessGranted() {
        appScope.launch {
            vellumVault.onAccessGranted()
            summaryRepository.seedIfEmpty(SummarySeed.summaries)
        }
    }
}

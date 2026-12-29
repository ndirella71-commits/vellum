package com.vellum.reader.di

import android.content.Context
import androidx.room.Room
import com.vellum.reader.core.storage.KeystoreCipher
import com.vellum.reader.core.util.TimeProvider
import com.vellum.reader.data.importfile.BookFileImporter
import com.vellum.reader.data.importfile.reader.ReaderEngineRegistry
import com.vellum.reader.data.local.VellumDatabase
import com.vellum.reader.data.provider.BookAvailabilityRepository
import com.vellum.reader.data.provider.BookCoverRepository
import com.vellum.reader.data.provider.BookImportRepository
import com.vellum.reader.data.provider.BookMetadataRepository
import com.vellum.reader.data.provider.BookSearchRepository
import com.vellum.reader.data.provider.DefaultBookAvailabilityRepository
import com.vellum.reader.data.provider.DefaultBookCoverRepository
import com.vellum.reader.data.provider.DefaultBookMetadataRepository
import com.vellum.reader.data.provider.DefaultBookSearchRepository
import com.vellum.reader.data.provider.ProviderRegistry
import com.vellum.reader.data.provider.zlib.DomainProber
import com.vellum.reader.data.provider.zlib.EncryptedZlibSessionStore
import com.vellum.reader.data.provider.zlib.HttpTransport
import com.vellum.reader.data.provider.zlib.OkHttpTransport
import com.vellum.reader.data.provider.zlib.ZlibLoginFinalizer
import com.vellum.reader.data.provider.zlib.ZlibProvider
import com.vellum.reader.data.provider.zlib.ZlibSessionStore
import com.vellum.reader.data.repository.DefaultInterestRepository
import com.vellum.reader.data.repository.DefaultLibraryRepository
import com.vellum.reader.data.repository.DefaultPreferencesRepository
import com.vellum.reader.data.repository.DefaultStatsRepository
import com.vellum.reader.data.repository.DefaultSummaryRepository
import com.vellum.reader.data.repository.InterestRepository
import com.vellum.reader.data.repository.LibraryRepository
import com.vellum.reader.data.repository.PreferencesRepository
import com.vellum.reader.data.repository.StatsRepository
import com.vellum.reader.data.repository.SummaryRepository
import com.vellum.reader.data.sync.AuthRepository
import com.vellum.reader.data.sync.DefaultSyncRepository
import com.vellum.reader.data.sync.SupabaseAuthRepository
import com.vellum.reader.data.sync.SyncRepository
import com.vellum.reader.data.sync.SyncScheduler
import com.vellum.reader.data.sync.supabase.HttpSupabaseClient
import com.vellum.reader.data.sync.supabase.NoopSupabaseClient
import com.vellum.reader.data.sync.supabase.SupabaseClient
import com.vellum.reader.data.sync.supabase.SupabaseConfig
import okhttp3.OkHttpClient
import java.util.UUID

/**
 * Manual dependency graph. One place to see every wiring decision; no DI framework needed
 * for a single-module Phase 0 build.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val clock = TimeProvider.Default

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

    private val httpClient = OkHttpClient()
    private val transport: HttpTransport = OkHttpTransport(httpClient)
    private val prober = DomainProber(transport)
    private val cipher = KeystoreCipher()

    // Z-Library: device-side only, encrypted per-user session, never synced.
    val zlibSessionStore: ZlibSessionStore = EncryptedZlibSessionStore(appContext, cipher)
    val zlibProvider: ZlibProvider = ZlibProvider(
        store = zlibSessionStore,
        transport = transport,
        prober = prober,
        appUserIdProvider = { localAppUserId },
        clock = clock,
    )
    val zlibLoginFinalizer: ZlibLoginFinalizer = ZlibLoginFinalizer(
        store = zlibSessionStore,
        prober = prober,
        transport = transport,
        clock = clock,
    )

    val providerRegistry: ProviderRegistry = ProviderRegistry(listOf(zlibProvider))

    val bookSearchRepository: BookSearchRepository = DefaultBookSearchRepository(
        registry = providerRegistry,
        bookDao = database.bookDao(),
        authorDao = database.authorDao(),
        searchHistoryDao = database.searchHistoryDao(),
        clock = clock,
    )
    val bookMetadataRepository: BookMetadataRepository = DefaultBookMetadataRepository(
        registry = providerRegistry,
        bookDao = database.bookDao(),
        authorDao = database.authorDao(),
        editionDao = database.editionDao(),
        clock = clock,
    )
    val bookCoverRepository: BookCoverRepository = DefaultBookCoverRepository(providerRegistry)
    val bookAvailabilityRepository: BookAvailabilityRepository =
        DefaultBookAvailabilityRepository(database.importedFileDao())

    val readerEngineRegistry: ReaderEngineRegistry = ReaderEngineRegistry()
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
        clock = clock,
    )
    val preferencesRepository: PreferencesRepository = DefaultPreferencesRepository(database.preferenceDao())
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
    }
}

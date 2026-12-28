package com.vellum.reader.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import com.vellum.reader.data.local.dao.AuthorDao
import com.vellum.reader.data.local.dao.BookDao
import com.vellum.reader.data.local.dao.CollectionDao
import com.vellum.reader.data.local.dao.EditionDao
import com.vellum.reader.data.local.dao.HistoryDao
import com.vellum.reader.data.local.dao.ImportedFileDao
import com.vellum.reader.data.local.dao.InterestDao
import com.vellum.reader.data.local.dao.LikeDao
import com.vellum.reader.data.local.dao.PreferenceDao
import com.vellum.reader.data.local.dao.ProgressDao
import com.vellum.reader.data.local.dao.SavedBookDao
import com.vellum.reader.data.local.dao.SearchHistoryDao
import com.vellum.reader.data.local.dao.StatDao
import com.vellum.reader.data.local.dao.SummaryDao
import com.vellum.reader.data.local.dao.SyncDao
import com.vellum.reader.data.local.entity.AuthorEntity
import com.vellum.reader.data.local.entity.BookAuthorCrossRef
import com.vellum.reader.data.local.entity.BookEditionEntity
import com.vellum.reader.data.local.entity.BookEntity
import com.vellum.reader.data.local.entity.CollectionBookCrossRef
import com.vellum.reader.data.local.entity.CollectionEntity
import com.vellum.reader.data.local.entity.ImportedFileEntity
import com.vellum.reader.data.local.entity.LikeEntity
import com.vellum.reader.data.local.entity.PendingSyncEntity
import com.vellum.reader.data.local.entity.ReadingHistoryEntity
import com.vellum.reader.data.local.entity.ReadingProgressEntity
import com.vellum.reader.data.local.entity.ReadingStatEntity
import com.vellum.reader.data.local.entity.SavedBookEntity
import com.vellum.reader.data.local.entity.SavedSummaryEntity
import com.vellum.reader.data.local.entity.SearchHistoryEntity
import com.vellum.reader.data.local.entity.UserInterestEntity
import com.vellum.reader.data.local.entity.UserPreferenceEntity

/**
 * Single local source of truth. Schema JSON is exported to app/schemas on every build;
 * every future schema change ships a Migration in [MIGRATIONS] — never destructive fallback.
 */
@Database(
    entities = [
        BookEntity::class,
        AuthorEntity::class,
        BookAuthorCrossRef::class,
        BookEditionEntity::class,
        ImportedFileEntity::class,
        ReadingProgressEntity::class,
        ReadingHistoryEntity::class,
        LikeEntity::class,
        SavedBookEntity::class,
        SavedSummaryEntity::class,
        CollectionEntity::class,
        CollectionBookCrossRef::class,
        UserPreferenceEntity::class,
        ReadingStatEntity::class,
        SearchHistoryEntity::class,
        UserInterestEntity::class,
        PendingSyncEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class VellumDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun authorDao(): AuthorDao
    abstract fun editionDao(): EditionDao
    abstract fun importedFileDao(): ImportedFileDao
    abstract fun progressDao(): ProgressDao
    abstract fun historyDao(): HistoryDao
    abstract fun likeDao(): LikeDao
    abstract fun savedBookDao(): SavedBookDao
    abstract fun collectionDao(): CollectionDao
    abstract fun summaryDao(): SummaryDao
    abstract fun preferenceDao(): PreferenceDao
    abstract fun statDao(): StatDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun interestDao(): InterestDao
    abstract fun syncDao(): SyncDao

    companion object {
        const val NAME = "vellum.db"

        /** Append migrations here as the schema evolves. */
        val MIGRATIONS: Array<Migration> = emptyArray()
    }
}

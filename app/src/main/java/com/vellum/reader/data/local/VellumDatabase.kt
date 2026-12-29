package com.vellum.reader.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.vellum.reader.data.local.dao.AuthorDao
import com.vellum.reader.data.local.dao.BookDao
import com.vellum.reader.data.local.dao.BookmarkDao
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
import com.vellum.reader.data.local.entity.BookmarkEntity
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
import com.vellum.reader.data.local.entity.SummaryEntity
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
        SummaryEntity::class,
        BookmarkEntity::class,
        CollectionEntity::class,
        CollectionBookCrossRef::class,
        UserPreferenceEntity::class,
        ReadingStatEntity::class,
        SearchHistoryEntity::class,
        UserInterestEntity::class,
        PendingSyncEntity::class,
    ],
    version = 4,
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
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun collectionDao(): CollectionDao
    abstract fun summaryDao(): SummaryDao
    abstract fun preferenceDao(): PreferenceDao
    abstract fun statDao(): StatDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun interestDao(): InterestDao
    abstract fun syncDao(): SyncDao

    companion object {
        const val NAME = "vellum.db"

        /** v2: summary library table, richer saved summaries, provider source URL on books. */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `summaries` (" +
                        "`id` TEXT NOT NULL, `bookTitle` TEXT NOT NULL, `author` TEXT, `category` TEXT, " +
                        "`headline` TEXT NOT NULL, `body` TEXT NOT NULL, `quote` TEXT NOT NULL, " +
                        "`readTimeMinutes` INTEGER, `coverUrl` TEXT, `orderIndex` INTEGER NOT NULL, " +
                        "`featured` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL("ALTER TABLE `saved_summaries` ADD COLUMN `headline` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `saved_summaries` ADD COLUMN `quote` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `saved_summaries` ADD COLUMN `coverUrl` TEXT")
                db.execSQL("ALTER TABLE `books` ADD COLUMN `sourceUrl` TEXT")
            }
        }

        /** v3: in-app reading URL for external catalogue records. */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `books` ADD COLUMN `readUrl` TEXT")
            }
        }

        /** v4: per-book page bookmarks. */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `bookmarks` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `bookId` TEXT NOT NULL, " +
                        "`pageIndex` INTEGER NOT NULL, `label` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`bookId`) REFERENCES `books`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_bookmarks_bookId` ON `bookmarks` (`bookId`)")
            }
        }

        /** Append migrations here as the schema evolves. */
        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
    }
}

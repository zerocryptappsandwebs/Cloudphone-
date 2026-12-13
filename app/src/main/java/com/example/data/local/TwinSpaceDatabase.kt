package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [CloneEntity::class, ImportedApkEntity::class],
  version = 2,
  exportSchema = false,
)
abstract class TwinSpaceDatabase : RoomDatabase() {
  abstract fun cloneDao(): CloneDao

  abstract fun importedApkDao(): ImportedApkDao

  companion object {
    @Volatile private var instance: TwinSpaceDatabase? = null

    private val MIGRATION_1_2 =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `imported_apks` (
              `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
              `appName` TEXT NOT NULL,
              `packageName` TEXT NOT NULL,
              `versionName` TEXT NOT NULL,
              `versionCode` INTEGER NOT NULL,
              `minSdk` INTEGER NOT NULL,
              `targetSdk` INTEGER NOT NULL,
              `filePath` TEXT NOT NULL,
              `fileSizeBytes` INTEGER NOT NULL,
              `sha256` TEXT NOT NULL,
              `dexCount` INTEGER NOT NULL,
              `abisCsv` TEXT NOT NULL,
              `permissionsCsv` TEXT NOT NULL,
              `activitiesCount` INTEGER NOT NULL,
              `bundledWebEntryPath` TEXT NOT NULL DEFAULT '',
              `importedAt` INTEGER NOT NULL
            )
            """.trimIndent()
          )
        }
      }

    fun getInstance(context: Context): TwinSpaceDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                TwinSpaceDatabase::class.java,
                "twinspace_vault.db",
              )
              .addMigrations(MIGRATION_1_2)
              .build()
              .also { instance = it }
        }
    }
  }
}

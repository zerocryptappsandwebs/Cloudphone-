package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ImportedApkDao {
  @Query("SELECT * FROM imported_apks ORDER BY importedAt DESC")
  fun observeImportedApks(): Flow<List<ImportedApkEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertImportedApk(apk: ImportedApkEntity): Long

  @Query("DELETE FROM imported_apks WHERE id = :id")
  suspend fun deleteById(id: Long)
}

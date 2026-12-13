package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CloneDao {
  @Query("SELECT * FROM clones ORDER BY lastLaunchedAt DESC, createdAt DESC")
  fun observeAllClones(): Flow<List<CloneEntity>>

  @Query("SELECT * FROM clones WHERE id = :id LIMIT 1")
  suspend fun getCloneById(id: Long): CloneEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertClone(clone: CloneEntity): Long

  @Update
  suspend fun updateClone(clone: CloneEntity)

  @Query(
    "UPDATE clones SET launchCount = launchCount + 1, lastLaunchedAt = :timestamp WHERE id = :id"
  )
  suspend fun recordLaunch(id: Long, timestamp: Long)

  @Query("DELETE FROM clones WHERE id = :id")
  suspend fun deleteCloneById(id: Long)
}

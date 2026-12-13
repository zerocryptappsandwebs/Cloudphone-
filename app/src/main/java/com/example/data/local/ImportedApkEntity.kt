package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "imported_apks")
data class ImportedApkEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val appName: String,
  val packageName: String,
  val versionName: String,
  val versionCode: Long,
  val minSdk: Int,
  val targetSdk: Int,
  val filePath: String,
  val fileSizeBytes: Long,
  val sha256: String,
  val dexCount: Int,
  val abisCsv: String,
  val permissionsCsv: String,
  val activitiesCount: Int,
  val bundledWebEntryPath: String = "",
  val importedAt: Long = System.currentTimeMillis(),
) {
  val abisList: List<String>
    get() = abisCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }

  val permissionsList: List<String>
    get() = permissionsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }

  val hasBundledWebApp: Boolean
    get() = bundledWebEntryPath.isNotBlank()
}

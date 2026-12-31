package com.sharencare.app.data.local.dao

import androidx.room.*
import com.sharencare.app.data.local.entities.AppPrivacyConfigEntity
import com.sharencare.app.data.local.entities.SessionHistoryEntity
import com.sharencare.app.data.local.entities.TrustedContactEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionHistoryDao {
    @Query("SELECT * FROM session_history ORDER BY startedAt DESC")
    fun getAllHistory(): Flow<List<SessionHistoryEntity>>

    @Query("SELECT * FROM session_history ORDER BY startedAt DESC LIMIT :limit")
    fun getRecentHistory(limit: Int = 20): Flow<List<SessionHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: SessionHistoryEntity)

    @Query("DELETE FROM session_history WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM session_history")
    suspend fun clearAll()
}

@Dao
interface TrustedContactDao {
    @Query("SELECT * FROM trusted_contacts ORDER BY nickname ASC")
    fun getAll(): Flow<List<TrustedContactEntity>>

    @Query("SELECT * FROM trusted_contacts WHERE deviceId = :deviceId")
    suspend fun getByDeviceId(deviceId: String): TrustedContactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(contact: TrustedContactEntity)

    @Query("UPDATE trusted_contacts SET lastConnected = :timestamp WHERE deviceId = :deviceId")
    suspend fun updateLastConnected(deviceId: String, timestamp: Long)

    @Query("DELETE FROM trusted_contacts WHERE deviceId = :deviceId")
    suspend fun delete(deviceId: String)
}

@Dao
interface AppPrivacyDao {
    @Query("SELECT * FROM app_privacy_config ORDER BY appName ASC")
    fun getAll(): Flow<List<AppPrivacyConfigEntity>>

    @Query("SELECT * FROM app_privacy_config WHERE packageName = :packageName")
    suspend fun getByPackage(packageName: String): AppPrivacyConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(config: AppPrivacyConfigEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(configs: List<AppPrivacyConfigEntity>)

    @Query("DELETE FROM app_privacy_config WHERE packageName = :packageName")
    suspend fun delete(packageName: String)

    @Query("DELETE FROM app_privacy_config")
    suspend fun clearAll()
}

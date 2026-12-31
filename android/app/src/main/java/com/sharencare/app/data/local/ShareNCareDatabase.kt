package com.sharencare.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.sharencare.app.data.local.dao.AppPrivacyDao
import com.sharencare.app.data.local.dao.SessionHistoryDao
import com.sharencare.app.data.local.dao.TrustedContactDao
import com.sharencare.app.data.local.entities.AppPrivacyConfigEntity
import com.sharencare.app.data.local.entities.SessionHistoryEntity
import com.sharencare.app.data.local.entities.TrustedContactEntity

@Database(
    entities = [
        SessionHistoryEntity::class,
        TrustedContactEntity::class,
        AppPrivacyConfigEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ShareNCareDatabase : RoomDatabase() {
    abstract fun sessionHistoryDao(): SessionHistoryDao
    abstract fun trustedContactDao(): TrustedContactDao
    abstract fun appPrivacyDao(): AppPrivacyDao
}

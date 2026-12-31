package com.sharencare.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sharencare.app.data.local.dao.AppPrivacyDao
import com.sharencare.app.data.local.entities.AppPrivacyConfigEntity
import com.sharencare.app.domain.model.PrivacyMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.privacyDataStore: DataStore<Preferences>
        by preferencesDataStore(name = "snc_privacy")

@Singleton
class PrivacyRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appPrivacyDao: AppPrivacyDao
) {
    private val KEY_PRIVACY_MODE = stringPreferencesKey("privacy_mode")

    val privacyMode: Flow<PrivacyMode> = context.privacyDataStore.data.map { prefs ->
        when (prefs[KEY_PRIVACY_MODE]) {
            "ALLOWLIST" -> PrivacyMode.ALLOWLIST
            "BLOCKLIST" -> PrivacyMode.BLOCKLIST
            else        -> PrivacyMode.STANDARD
        }
    }

    suspend fun setPrivacyMode(mode: PrivacyMode) {
        context.privacyDataStore.edit { prefs ->
            prefs[KEY_PRIVACY_MODE] = mode.name
        }
    }

    /** Returns true when the given package should be visible over the stream. */
    suspend fun isPackageViewAllowed(packageName: String, mode: PrivacyMode): Boolean {
        return when (mode) {
            PrivacyMode.STANDARD  -> true
            PrivacyMode.ALLOWLIST -> {
                val config = appPrivacyDao.getByPackage(packageName)
                config != null && config.viewAllowed
            }
            PrivacyMode.BLOCKLIST -> {
                val config = appPrivacyDao.getByPackage(packageName)
                config == null || config.viewAllowed   // allowed unless explicitly blocked
            }
        }
    }

    /** Returns true when the given package should allow remote control. */
    suspend fun isPackageControlAllowed(packageName: String, mode: PrivacyMode): Boolean {
        if (!isPackageViewAllowed(packageName, mode)) return false
        return when (mode) {
            PrivacyMode.STANDARD  -> true
            PrivacyMode.ALLOWLIST -> {
                val config = appPrivacyDao.getByPackage(packageName)
                config != null && config.controlAllowed
            }
            PrivacyMode.BLOCKLIST -> {
                val config = appPrivacyDao.getByPackage(packageName)
                config == null || config.controlAllowed
            }
        }
    }

    suspend fun setAppConfig(
        packageName: String,
        appName: String,
        viewAllowed: Boolean,
        controlAllowed: Boolean
    ) {
        appPrivacyDao.insertOrUpdate(
            AppPrivacyConfigEntity(
                packageName    = packageName,
                appName        = appName,
                viewAllowed    = viewAllowed,
                controlAllowed = controlAllowed,
                updatedAt      = System.currentTimeMillis()
            )
        )
    }
}

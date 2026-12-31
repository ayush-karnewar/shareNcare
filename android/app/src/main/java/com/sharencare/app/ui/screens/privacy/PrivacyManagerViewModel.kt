package com.sharencare.app.ui.screens.privacy

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.data.local.dao.AppPrivacyDao
import com.sharencare.app.data.local.entities.AppPrivacyConfigEntity
import com.sharencare.app.domain.model.AppInfo
import com.sharencare.app.domain.model.PrivacyMode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class PrivacyManagerUiState(
    val privacyMode: PrivacyMode = PrivacyMode.STANDARD,
    val allApps: List<AppInfo> = emptyList(),
    val filteredApps: List<AppInfo> = emptyList(),
    val searchQuery: String = "",
    val isLoading: Boolean = true
)

@HiltViewModel
class PrivacyManagerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appPrivacyDao: AppPrivacyDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(PrivacyManagerUiState())
    val uiState: StateFlow<PrivacyManagerUiState> = _uiState.asStateFlow()

    // Persist mode in DataStore; simplified here with a backing field
    private var currentMode = PrivacyMode.STANDARD

    init {
        loadApps()
    }

    private fun loadApps() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val installedApps = withContext(Dispatchers.IO) {
                getInstalledApps()
            }

            // Load saved privacy configs from Room
            val savedConfigs = appPrivacyDao.getAll().first()
                .associateBy { it.packageName }

            val appInfoList = installedApps.map { (pkg, name) ->
                val saved = savedConfigs[pkg]
                AppInfo(
                    packageName = pkg,
                    appName = name,
                    icon = try {
                        context.packageManager.getApplicationIcon(pkg)
                    } catch (e: Exception) { null },
                    viewAllowed = saved?.viewAllowed ?: true,
                    controlAllowed = saved?.controlAllowed ?: true
                )
            }.sortedBy { it.appName }

            _uiState.update {
                it.copy(
                    allApps = appInfoList,
                    filteredApps = appInfoList,
                    isLoading = false
                )
            }
        }
    }

    private fun getInstalledApps(): List<Pair<String, String>> {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())
        } else {
            @Suppress("DEPRECATION")
            null
        }

        val apps = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(flags!!)
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(PackageManager.GET_META_DATA)
            }
        } catch (e: Exception) {
            emptyList()
        }

        return apps
            .filter { appInfo ->
                // Filter out system apps that have no launcher intent (pure system processes)
                val hasLauncher = pm.getLaunchIntentForPackage(appInfo.packageName) != null
                hasLauncher && appInfo.packageName != context.packageName
            }
            .map { appInfo ->
                val label = try {
                    pm.getApplicationLabel(appInfo).toString()
                } catch (e: Exception) {
                    appInfo.packageName
                }
                appInfo.packageName to label
            }
    }

    fun setPrivacyMode(mode: PrivacyMode) {
        currentMode = mode
        _uiState.update { it.copy(privacyMode = mode) }
        // TODO: persist to DataStore
    }

    fun onSearchChanged(query: String) {
        _uiState.update { state ->
            val filtered = if (query.isBlank()) state.allApps
            else state.allApps.filter {
                it.appName.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
            }
            state.copy(searchQuery = query, filteredApps = filtered)
        }
    }

    fun toggleViewAllowed(packageName: String) {
        viewModelScope.launch {
            val current = _uiState.value.allApps.find { it.packageName == packageName } ?: return@launch
            val newView = !current.viewAllowed
            // If disabling view, also disable control
            val newControl = if (!newView) false else current.controlAllowed

            persistAppConfig(packageName, current.appName, newView, newControl)
            updateAppInState(packageName) { it.copy(viewAllowed = newView, controlAllowed = newControl) }
        }
    }

    fun toggleControlAllowed(packageName: String) {
        viewModelScope.launch {
            val current = _uiState.value.allApps.find { it.packageName == packageName } ?: return@launch
            if (!current.viewAllowed) return@launch  // Can't enable control if view is blocked
            val newControl = !current.controlAllowed

            persistAppConfig(packageName, current.appName, current.viewAllowed, newControl)
            updateAppInState(packageName) { it.copy(controlAllowed = newControl) }
        }
    }

    private suspend fun persistAppConfig(
        packageName: String,
        appName: String,
        viewAllowed: Boolean,
        controlAllowed: Boolean
    ) {
        appPrivacyDao.insertOrUpdate(
            AppPrivacyConfigEntity(
                packageName = packageName,
                appName = appName,
                viewAllowed = viewAllowed,
                controlAllowed = controlAllowed,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun updateAppInState(packageName: String, transform: (AppInfo) -> AppInfo) {
        _uiState.update { state ->
            val updated = state.allApps.map { if (it.packageName == packageName) transform(it) else it }
            val filtered = if (state.searchQuery.isBlank()) updated
            else updated.filter {
                it.appName.contains(state.searchQuery, ignoreCase = true) ||
                it.packageName.contains(state.searchQuery, ignoreCase = true)
            }
            state.copy(allApps = updated, filteredApps = filtered)
        }
    }
}

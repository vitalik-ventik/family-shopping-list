package com.familyshopping.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.familyshopping.app.audio.SoundEffectPlayer
import com.familyshopping.app.data.local.PreferencesManager
import com.familyshopping.app.data.model.ShoppingItem
import com.familyshopping.app.data.repository.ShoppingRepository
import com.familyshopping.app.notifications.NotificationScheduler
import com.familyshopping.app.notifications.ShoppingNotifier
import com.familyshopping.app.ui.AppStrings
import com.familyshopping.app.ui.screens.NotificationScheduleScreen
import com.familyshopping.app.ui.screens.SettingsScreen
import com.familyshopping.app.ui.screens.ShoppingListScreen
import com.familyshopping.app.ui.screens.WeekendTemplateScreen
import com.familyshopping.app.ui.theme.FamilyShoppingTheme
import com.familyshopping.app.update.AppUpdateInfo
import com.familyshopping.app.update.AppUpdater
import com.familyshopping.app.update.UpdateCheckResult
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var repository: ShoppingRepository
    private lateinit var prefs: PreferencesManager

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = ShoppingRepository(this)
        prefs = PreferencesManager(this)
        SoundEffectPlayer.preload(this)
        ShoppingNotifier.ensureNotificationChannels(this)
        ensureNotificationPermission()

        setContent {
            var themeMode by remember { mutableStateOf(prefs.getThemeMode()) }
            var colorSchemeId by remember { mutableStateOf(prefs.getColorSchemeId()) }
            var showAddedBy by remember { mutableStateOf(prefs.getShowAddedBy()) }
            var showTimestamps by remember { mutableStateOf(prefs.getShowTimestamps()) }
            var categoryBackgroundsEnabled by remember { mutableStateOf(prefs.getCategoryBackgroundsEnabled()) }
            var notificationsEnabled by remember { mutableStateOf(prefs.getNotificationsEnabled()) }
            var toggleSoundVolume by remember { mutableStateOf(prefs.getToggleSoundVolume()) }
            var sortByCategory by remember { mutableStateOf(prefs.getSortByCategory()) }
            var userName by remember { mutableStateOf(prefs.getUserName()) }
            var githubRepo by remember {
                mutableStateOf(prefs.getGithubRepo().ifBlank { AppUpdater.defaultGithubRepo() })
            }

            FamilyShoppingTheme(
                themeModeId = themeMode,
                colorSchemeId = colorSchemeId
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var currentScreen by remember { mutableStateOf("list") }
                    val items by repository.items.collectAsState()
                    val categories by repository.categories.collectAsState()
                    val templates by repository.templates.collectAsState()
                    val recentItems by repository.recentItems.collectAsState()
                    val isConnected by repository.isConnected.collectAsState()
                    val isRefreshing by repository.isRefreshing.collectAsState()
                    val syncError by repository.syncError.collectAsState()

                    var schedules by remember { mutableStateOf(prefs.getSchedules()) }
                    var config by remember { mutableStateOf(prefs.getFirebaseConfig()) }
                    var appLanguage by remember { mutableStateOf(prefs.getLanguage()) }
                    val scope = rememberCoroutineScope()

                    var startupUpdateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
                    var startupCurrentVersion by remember { mutableStateOf("") }
                    var startupDownloading by remember { mutableStateOf(false) }
                    var startupDownloadProgress by remember { mutableStateOf<Float?>(null) }
                    var startupDownloadedApk by remember { mutableStateOf<File?>(null) }
                    var startupUpdateNote by remember { mutableStateOf<String?>(null) }

                    LaunchedEffect(Unit) {
                        val repoToCheck = githubRepo.trim()
                        if (repoToCheck.isNotEmpty()) {
                            val result = AppUpdater.checkForUpdate(this@MainActivity, repoToCheck)
                            if (result is UpdateCheckResult.Available) {
                                startupCurrentVersion = result.currentVersionName
                                startupUpdateInfo = result.info
                            }
                        }
                    }

                    BackHandler(enabled = currentScreen != "list") {
                        currentScreen = "list"
                    }

                    when (currentScreen) {
                        "list" -> ShoppingListScreen(
                            items = items,
                            categories = categories,
                            recentItems = recentItems,
                            isConnected = isConnected,
                            isRefreshing = isRefreshing,
                            syncError = syncError,
                            lang = appLanguage,
                            showAddedBy = showAddedBy,
                            showTimestamps = showTimestamps,
                            categoryBackgroundsEnabled = categoryBackgroundsEnabled,
                            sortByCategory = sortByCategory,
                            onToggleSortByCategory = {
                                val next = !sortByCategory
                                sortByCategory = next
                                prefs.setSortByCategory(next)
                            },
                            onRefresh = { scope.launch { repository.refreshFromServer() } },
                            onChangeLanguage = { newLang ->
                                prefs.setLanguage(newLang)
                                appLanguage = newLang
                            },
                            onToggleItem = { item ->
                                if (!item.cancelled) {
                                    if (item.completed) {
                                        SoundEffectPlayer.playUnboughtSound(this@MainActivity, toggleSoundVolume)
                                    } else {
                                        SoundEffectPlayer.playBoughtSound(this@MainActivity, toggleSoundVolume)
                                    }
                                }
                                scope.launch { repository.toggleItem(item) }
                            },
                            onCancelItem = { item -> scope.launch { repository.cancelItem(item) } },
                            onRestoreItem = { item -> scope.launch { repository.restoreItem(item) } },
                            onAddItem = { title, catId, qty, unit, urgent, note ->
                                val newItem = ShoppingItem(
                                    id = "item_${System.currentTimeMillis()}",
                                    title = title,
                                    categoryId = catId,
                                    quantity = qty,
                                    unit = unit,
                                    note = note?.trim()?.takeIf { it.isNotEmpty() },
                                    urgent = urgent,
                                    addedBy = userName
                                )
                                scope.launch { repository.addItem(newItem) }
                            },
                            onDeleteItem = { id -> scope.launch { repository.deleteItem(id) } },
                            onClearCompleted = { scope.launch { repository.clearCompletedItems() } },
                            onClearCancelled = { scope.launch { repository.clearCancelledItems() } },
                            onOpenWeekendTemplate = { currentScreen = "templates" },
                            onOpenNotifications = { currentScreen = "notifications" },
                            onOpenSettings = { currentScreen = "settings" }
                        )

                        "templates" -> WeekendTemplateScreen(
                            templates = templates,
                            lang = appLanguage,
                            onApplyTemplate = { tmpl, merge ->
                                scope.launch {
                                    repository.applyWeekendTemplate(tmpl, merge)
                                    currentScreen = "list"
                                }
                            },
                            onBack = { currentScreen = "list" }
                        )

                        "notifications" -> NotificationScheduleScreen(
                            schedules = schedules,
                            categories = categories,
                            lang = appLanguage,
                            notificationsEnabled = notificationsEnabled,
                            onChangeNotificationsEnabled = { enabled ->
                                if (enabled) {
                                    ensureNotificationPermission()
                                }
                                notificationsEnabled = enabled
                                repository.updateNotificationPreference(enabled)
                            },
                            onToggleSchedule = { sched ->
                                ensureNotificationPermission()
                                val updated = sched.copy(active = !sched.active)
                                schedules = schedules.map { if (it.id == sched.id) updated else it }
                                prefs.saveSchedules(schedules)
                                NotificationScheduler.scheduleReminder(this@MainActivity, updated)
                            },
                            onSaveSchedule = { sched ->
                                ensureNotificationPermission()
                                schedules = schedules + sched
                                prefs.saveSchedules(schedules)
                                NotificationScheduler.scheduleReminder(this@MainActivity, sched)
                            },
                            onTestScheduleNow = { sched ->
                                ensureNotificationPermission()
                                NotificationScheduler.runImmediateCheck(this@MainActivity, sched)
                            },
                            onBack = { currentScreen = "list" }
                        )

                        "settings" -> SettingsScreen(
                            currentConfig = config,
                            currentLanguage = appLanguage,
                            currentThemeMode = themeMode,
                            currentColorSchemeId = colorSchemeId,
                            showAddedBy = showAddedBy,
                            showTimestamps = showTimestamps,
                            categoryBackgroundsEnabled = categoryBackgroundsEnabled,
                            notificationsEnabled = notificationsEnabled,
                            toggleSoundVolume = toggleSoundVolume,
                            currentUserName = userName,
                            categories = categories,
                            githubRepo = githubRepo,
                            onChangeLanguage = { newLang ->
                                prefs.setLanguage(newLang)
                                appLanguage = newLang
                            },
                            onChangeThemeMode = { newMode ->
                                prefs.setThemeMode(newMode)
                                themeMode = newMode
                            },
                            onChangeColorScheme = { newScheme ->
                                prefs.setColorSchemeId(newScheme)
                                colorSchemeId = newScheme
                            },
                            onChangeShowAddedBy = { enabled ->
                                prefs.setShowAddedBy(enabled)
                                showAddedBy = enabled
                            },
                            onChangeShowTimestamps = { enabled ->
                                prefs.setShowTimestamps(enabled)
                                showTimestamps = enabled
                            },
                            onChangeCategoryBackgrounds = { enabled ->
                                prefs.setCategoryBackgroundsEnabled(enabled)
                                categoryBackgroundsEnabled = enabled
                            },
                            onChangeNotificationsEnabled = { enabled ->
                                if (enabled) {
                                    ensureNotificationPermission()
                                }
                                notificationsEnabled = enabled
                                repository.updateNotificationPreference(enabled)
                            },
                            onChangeToggleSoundVolume = { vol ->
                                val clamped = vol.coerceIn(0f, 1f)
                                toggleSoundVolume = clamped
                                prefs.setToggleSoundVolume(clamped)
                            },
                            onChangeUserName = { name ->
                                val clean = name.trim().ifBlank { "Android" }
                                prefs.setUserName(clean)
                                userName = clean
                            },
                            onChangeGithubRepo = { repo ->
                                val clean = repo.trim()
                                prefs.setGithubRepo(clean)
                                githubRepo = clean
                            },
                            onAddCategory = { name, icon ->
                                scope.launch { repository.addCategory(name, icon) }
                            },
                            onUpdateCategory = { id, name, icon ->
                                scope.launch { repository.updateCategory(id, name, icon) }
                            },
                            onDeleteCategory = { id ->
                                scope.launch { repository.deleteCategory(id) }
                            },
                            onTestConfig = { testCfg -> repository.testConnection(testCfg) },
                            onSaveConfig = { newConfig ->
                                prefs.saveFirebaseConfig(newConfig)
                                config = newConfig
                                repository.initializeFirestore()
                            },
                            onBack = { currentScreen = "list" }
                        )
                    }

                    startupUpdateInfo?.let { info ->
                        AlertDialog(
                            onDismissRequest = {
                                if (!startupDownloading) {
                                    startupUpdateInfo = null
                                }
                            },
                            title = {
                                Text(
                                    text = AppStrings.updateAvailableTitle(appLanguage, info.versionName),
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = AppStrings.updateAvailableDesc(
                                            appLanguage,
                                            startupCurrentVersion,
                                            info.versionName
                                        ),
                                        fontSize = 13.sp
                                    )
                                    if (startupDownloading) {
                                        val pct = startupDownloadProgress?.let { (it * 100).toInt() }
                                        Text(
                                            text = AppStrings.downloadingUpdateStatus(appLanguage, pct),
                                            fontSize = 12.sp
                                        )
                                        if (startupDownloadProgress != null) {
                                            LinearProgressIndicator(
                                                progress = { startupDownloadProgress ?: 0f },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        } else {
                                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        }
                                    }
                                    startupUpdateNote?.let { note ->
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(text = note, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            },
                            confirmButton = {
                                Button(
                                    enabled = !startupDownloading,
                                    onClick = {
                                        val readyApk = startupDownloadedApk
                                        if (readyApk != null && readyApk.exists()) {
                                            if (AppUpdater.canInstallPackages(this@MainActivity)) {
                                                AppUpdater.installApk(this@MainActivity, readyApk)
                                                startupUpdateInfo = null
                                            } else {
                                                startupUpdateNote = AppStrings.installPermissionNeeded(appLanguage)
                                                AppUpdater.openInstallPermissionSettings(this@MainActivity)
                                            }
                                            return@Button
                                        }

                                        startupDownloading = true
                                        startupDownloadProgress = 0f
                                        startupUpdateNote = null
                                        scope.launch {
                                            AppUpdater.downloadUpdateApk(this@MainActivity, info.apkUrl) { p ->
                                                startupDownloadProgress = p
                                            }.onSuccess { apkFile ->
                                                startupDownloading = false
                                                startupDownloadedApk = apkFile
                                                if (AppUpdater.canInstallPackages(this@MainActivity)) {
                                                    AppUpdater.installApk(this@MainActivity, apkFile)
                                                    startupUpdateInfo = null
                                                } else {
                                                    startupUpdateNote = AppStrings.installPermissionNeeded(appLanguage)
                                                    AppUpdater.openInstallPermissionSettings(this@MainActivity)
                                                }
                                            }.onFailure { err ->
                                                startupDownloading = false
                                                startupUpdateNote = err.localizedMessage ?: "Download failed"
                                            }
                                        }
                                    }
                                ) {
                                    Text(
                                        if (startupDownloadedApk != null) {
                                            AppStrings.installNowBtn(appLanguage)
                                        } else {
                                            AppStrings.downloadInstallBtn(appLanguage)
                                        }
                                    )
                                }
                            },
                            dismissButton = {
                                if (!startupDownloading) {
                                    TextButton(onClick = { startupUpdateInfo = null }) {
                                        Text(AppStrings.laterBtn(appLanguage))
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

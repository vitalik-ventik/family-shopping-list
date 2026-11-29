package com.familyshopping.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.familyshopping.app.R
import com.familyshopping.app.audio.SoundEffectPlayer
import com.familyshopping.app.data.model.Category
import com.familyshopping.app.data.model.FirebaseConfig
import com.familyshopping.app.ui.AppStrings
import com.familyshopping.app.ui.theme.AppColorSchemeId
import com.familyshopping.app.ui.theme.LocalAppExtendedColors
import com.familyshopping.app.ui.theme.ThemeMode
import com.familyshopping.app.update.AppUpdateInfo
import com.familyshopping.app.update.AppUpdater
import com.familyshopping.app.update.UpdateCheckResult
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    currentConfig: FirebaseConfig,
    currentLanguage: String,
    currentThemeMode: String,
    currentColorSchemeId: String,
    showAddedBy: Boolean,
    showTimestamps: Boolean,
    categoryBackgroundsEnabled: Boolean,
    notificationsEnabled: Boolean,
    toggleSoundVolume: Float,
    currentUserName: String,
    categories: List<Category>,
    githubRepo: String,
    onChangeLanguage: (String) -> Unit,
    onChangeThemeMode: (String) -> Unit,
    onChangeColorScheme: (String) -> Unit,
    onChangeShowAddedBy: (Boolean) -> Unit,
    onChangeShowTimestamps: (Boolean) -> Unit,
    onChangeCategoryBackgrounds: (Boolean) -> Unit,
    onChangeNotificationsEnabled: (Boolean) -> Unit,
    onChangeToggleSoundVolume: (Float) -> Unit,
    onChangeUserName: (String) -> Unit,
    onChangeGithubRepo: (String) -> Unit,
    onAddCategory: (String, String) -> Unit,
    onUpdateCategory: (String, String, String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onTestConfig: suspend (FirebaseConfig) -> Result<String>,
    onSaveConfig: (FirebaseConfig) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val extended = LocalAppExtendedColors.current
    val (appVersion, appVersionCode) = remember(context) {
        AppUpdater.getCurrentVersion(context)
    }
    var apiKey by remember { mutableStateOf(currentConfig.apiKey) }
    var projectId by remember { mutableStateOf(currentConfig.projectId) }
    var appId by remember { mutableStateOf(currentConfig.appId) }
    var storageBucket by remember { mutableStateOf(currentConfig.storageBucket) }
    var messagingSenderId by remember { mutableStateOf(currentConfig.messagingSenderId) }
    var pushWorkerUrl by remember { mutableStateOf(currentConfig.pushWorkerUrl) }
    var groupId by remember { mutableStateOf(currentConfig.groupId) }
    var userNameInput by remember { mutableStateOf(currentUserName) }
    var githubRepoInput by remember { mutableStateOf(githubRepo) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }

    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf<Float?>(null) }
    var updateStatusMessage by remember { mutableStateOf<String?>(null) }
    var updateStatusError by remember { mutableStateOf(false) }
    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var downloadedApkFile by remember { mutableStateOf<File?>(null) }
    val scope = rememberCoroutineScope()

    fun buildConfig(): FirebaseConfig = FirebaseConfig(
        apiKey = apiKey.trim(),
        projectId = projectId.trim(),
        appId = appId.trim(),
        storageBucket = storageBucket.trim(),
        messagingSenderId = messagingSenderId.trim(),
        pushWorkerUrl = pushWorkerUrl.trim().trimEnd('/'),
        groupId = groupId.trim().ifBlank { "default-family" },
        isConfigured = apiKey.isNotBlank() && projectId.isNotBlank() && appId.isNotBlank()
    )

    fun saveAndConnect(cfg: FirebaseConfig, closeOnSuccess: Boolean) {
        onChangeUserName(userNameInput)
        val hasAnyKey = cfg.apiKey.isNotBlank() || cfg.projectId.isNotBlank() || cfg.appId.isNotBlank()
        if (hasAnyKey && !cfg.isConfigured) {
            isError = true
            statusMessage = AppStrings.partialKeysError(currentLanguage)
            return
        }
        if (!cfg.isConfigured) {
            onSaveConfig(cfg)
            isError = false
            if (closeOnSuccess) {
                onBack()
            } else {
                statusMessage = when (currentLanguage) {
                    "ru" -> "Сохранено (Локальный режим)"
                    "en" -> "Saved (Local Mode)"
                    else -> "Збережено (Локальний режим)"
                }
            }
            return
        }

        isSaving = true
        isError = false
        statusMessage = AppStrings.connectingStatus(currentLanguage)
        scope.launch {
            onTestConfig(cfg)
                .onSuccess { msg ->
                    onSaveConfig(cfg)
                    isSaving = false
                    isError = false
                    statusMessage = msg
                    if (closeOnSuccess) {
                        onBack()
                    }
                }
                .onFailure { err ->
                    isSaving = false
                    isError = true
                    statusMessage = err.message ?: "Connection failed"
                }
        }
    }

    fun applyRawPairingPayload(raw: String) {
        try {
            val trimmed = raw.trim()
            val jsonText = if (trimmed.contains("fc=")) {
                val token = Uri.parse(trimmed).getQueryParameter("fc")
                    ?: trimmed.substringAfter("fc=").substringBefore("&")
                val decodedBytes = Base64.decode(
                    token,
                    Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
                )
                String(decodedBytes, Charsets.UTF_8)
            } else {
                trimmed
            }

            val obj = JSONObject(jsonText)
            val scannedApiKey = obj.optString("apiKey", "").trim()
            val scannedProjectId = obj.optString("projectId", "").trim()
            val scannedAppId = obj.optString("appId", "").trim()
            val scannedBucket = obj.optString("storageBucket", "").trim()
            val scannedSenderId = obj.optString("messagingSenderId", "").trim()
            val scannedPushWorkerUrl = obj.optString("pushWorkerUrl", "").trim().trimEnd('/')
            val scannedGroupId = obj.optString("groupId", "my-family").trim().ifBlank { "my-family" }

            apiKey = scannedApiKey
            projectId = scannedProjectId
            appId = scannedAppId
            storageBucket = scannedBucket
            messagingSenderId = scannedSenderId
            pushWorkerUrl = scannedPushWorkerUrl
            groupId = scannedGroupId

            val newCfg = FirebaseConfig(
                apiKey = scannedApiKey,
                projectId = scannedProjectId,
                appId = scannedAppId,
                storageBucket = scannedBucket,
                messagingSenderId = scannedSenderId,
                pushWorkerUrl = scannedPushWorkerUrl,
                groupId = scannedGroupId,
                isConfigured = scannedApiKey.isNotBlank() && scannedProjectId.isNotBlank() && scannedAppId.isNotBlank()
            )
            if (newCfg.isConfigured) {
                saveAndConnect(newCfg, closeOnSuccess = true)
            } else {
                onSaveConfig(newCfg)
                isError = false
                statusMessage = "QR imported group \"$scannedGroupId\" (enter Firebase keys on PC first for cloud sync)"
            }
        } catch (e: Exception) {
            isError = true
            statusMessage = "Invalid QR pairing data: ${e.localizedMessage ?: "unknown format"}"
        }
    }

    val qrScannerLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val raw = result.contents
        if (!raw.isNullOrBlank()) {
            applyRawPairingPayload(raw)
        }
    }

    fun launchQrScanActivity() {
        val options = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setBeepEnabled(false)
            setBarcodeImageEnabled(false)
            setOrientationLocked(false)
            setPrompt(
                when (currentLanguage) {
                    "ru" -> "Наведите камеру на QR-код"
                    "en" -> "Point camera at the QR code"
                    else -> "Наведіть камеру на QR-код"
                }
            )
        }
        qrScannerLauncher.launch(options)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchQrScanActivity()
        } else {
            isError = true
            statusMessage = when (currentLanguage) {
                "ru" -> "Нужно разрешение на камеру для сканирования QR-кода"
                "en" -> "Camera permission is required to scan QR codes"
                else -> "Потрібен дозвіл на камеру для сканування QR-коду"
            }
        }
    }

    fun startQrScan() {
        val hasCameraPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasCameraPerm) {
            launchQrScanActivity()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.settingsTitle(currentLanguage), fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = {
                        onChangeUserName(userNameInput)
                        onChangeGithubRepo(githubRepoInput)
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Language Selector Card
            Card(
                colors = CardDefaults.cardColors(containerColor = extended.infoCardSurface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = AppStrings.languageLabel(currentLanguage),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = extended.titleText
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            "uk" to "Українська",
                            "ru" to "Русский",
                            "en" to "English"
                        ).forEach { (code, label) ->
                            FilterChip(
                                selected = currentLanguage == code,
                                onClick = { onChangeLanguage(code) },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }

            // Theme & Color Scheme Card
            Card(
                colors = CardDefaults.cardColors(containerColor = extended.infoCardSurface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = AppStrings.appearanceTitle(currentLanguage),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = extended.titleText
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            ThemeMode.SYSTEM.id to AppStrings.themeSystem(currentLanguage),
                            ThemeMode.LIGHT.id to AppStrings.themeLight(currentLanguage),
                            ThemeMode.DARK.id to AppStrings.themeDark(currentLanguage)
                        ).forEach { (modeId, label) ->
                            FilterChip(
                                selected = currentThemeMode == modeId,
                                onClick = { onChangeThemeMode(modeId) },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }

                    HorizontalDivider(color = extended.dividerColor)

                    Text(
                        text = AppStrings.colorSchemeTitle(currentLanguage),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = extended.titleText
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AppColorSchemeId.entries.forEach { scheme ->
                            val dotColor = if (extended.isDark) scheme.previewDark else scheme.previewLight
                            FilterChip(
                                selected = currentColorSchemeId == scheme.id,
                                onClick = { onChangeColorScheme(scheme.id) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                },
                                label = {
                                    Text(
                                        AppStrings.colorSchemeName(scheme.id, currentLanguage),
                                        fontSize = 12.sp
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // Card Display Options
            Card(
                colors = CardDefaults.cardColors(containerColor = extended.infoCardSurface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = AppStrings.listDisplayTitle(currentLanguage),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = extended.titleText
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = AppStrings.showAddedByLabel(currentLanguage),
                            fontSize = 13.sp,
                            color = extended.titleText,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        Switch(
                            checked = showAddedBy,
                            onCheckedChange = onChangeShowAddedBy
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = AppStrings.showTimestampsLabel(currentLanguage),
                            fontSize = 13.sp,
                            color = extended.titleText,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        Switch(
                            checked = showTimestamps,
                            onCheckedChange = onChangeShowTimestamps
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = AppStrings.categoryBackgroundsLabel(currentLanguage),
                            fontSize = 13.sp,
                            color = extended.titleText,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        Switch(
                            checked = categoryBackgroundsEnabled,
                            onCheckedChange = onChangeCategoryBackgrounds
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))
                    OutlinedTextField(
                        value = userNameInput,
                        onValueChange = {
                            userNameInput = it
                            onChangeUserName(it)
                        },
                        label = { Text(AppStrings.userNameLabel(currentLanguage)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Category Management Button
            OutlinedButton(
                onClick = { showCategoryDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(AppStrings.manageCategoriesBtn(currentLanguage))
            }

            // Notifications Toggle Card
            Card(
                colors = CardDefaults.cardColors(containerColor = extended.infoCardSurface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = AppStrings.notificationsSectionTitle(currentLanguage),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = extended.titleText
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        ) {
                            Text(
                                text = AppStrings.notificationsEnabledLabel(currentLanguage),
                                fontSize = 13.sp,
                                color = extended.titleText
                            )
                            Text(
                                text = AppStrings.notificationsEnabledDesc(currentLanguage),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                color = extended.mutedText
                            )
                        }
                        Switch(
                            checked = notificationsEnabled,
                            onCheckedChange = onChangeNotificationsEnabled
                        )
                    }
                }
            }

            // Toggle Sound Volume Card
            Card(
                colors = CardDefaults.cardColors(containerColor = extended.infoCardSurface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val safeVolume = toggleSoundVolume.coerceIn(0f, 1f)
                val latestVolume by rememberUpdatedState(safeVolume)
                val volumePercent = (safeVolume * 100f).roundToInt()
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = AppStrings.soundSectionTitle(currentLanguage),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = extended.titleText
                    )
                    Text(
                        text = AppStrings.boughtSoundVolumeLabel(currentLanguage, volumePercent),
                        fontSize = 13.sp,
                        color = extended.titleText
                    )
                    Slider(
                        value = safeVolume,
                        onValueChange = onChangeToggleSoundVolume,
                        valueRange = 0f..1f,
                        steps = 19,
                        onValueChangeFinished = {
                            SoundEffectPlayer.playBoughtSound(context, latestVolume)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = AppStrings.boughtSoundVolumeHint(currentLanguage),
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = extended.mutedText
                    )
                }
            }

            Button(
                onClick = { startQrScan() },
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = extended.accentSuccess,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(AppStrings.scanQrLabel(currentLanguage))
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = extended.infoCardSurface),
                shape = RoundedCornerShape(10.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = AppStrings.groupIsolationTitle(currentLanguage),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = extended.titleText
                    )
                    Text(
                        text = AppStrings.groupIsolationDesc(currentLanguage),
                        fontSize = 12.sp,
                        color = extended.mutedText
                    )
                }
            }

            OutlinedTextField(
                value = groupId,
                onValueChange = { groupId = it },
                label = { Text("Family / Group ID") },
                placeholder = { Text("e.g. smith-household") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = projectId,
                onValueChange = { projectId = it },
                label = { Text("Firebase Project ID") },
                placeholder = { Text("my-family-cart-12345") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API Key") },
                placeholder = { Text("AIzaSy...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = appId,
                onValueChange = { appId = it },
                label = { Text("App ID") },
                placeholder = { Text("1:123456789:web:abcdef") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = storageBucket,
                onValueChange = { storageBucket = it },
                label = { Text("Storage Bucket (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = messagingSenderId,
                onValueChange = { messagingSenderId = it },
                label = { Text(AppStrings.senderIdLabel(currentLanguage)) },
                placeholder = { Text("123456789012") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = pushWorkerUrl,
                onValueChange = { pushWorkerUrl = it },
                label = { Text(AppStrings.pushWorkerUrlLabel(currentLanguage)) },
                placeholder = { Text("https://familycart-push-worker.yourname.workers.dev") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            OutlinedButton(
                onClick = {
                    val cfg = buildConfig()
                    statusMessage = "Testing connection..."
                    isError = false
                    scope.launch {
                        onTestConfig(cfg)
                            .onSuccess { msg ->
                                statusMessage = msg
                                isError = false
                            }
                            .onFailure { err ->
                                statusMessage = err.message ?: "Connection failed"
                                isError = true
                            }
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(AppStrings.testConnectionBtn(currentLanguage))
            }

            Button(
                onClick = { saveAndConnect(buildConfig(), closeOnSuccess = true) },
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Default.Check, contentDescription = null)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(AppStrings.saveBtn(currentLanguage))
            }

            statusMessage?.let { msg ->
                Text(
                    text = msg,
                    color = if (isError) extended.accentError else extended.accentSuccess,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                )
            }

            // GitHub App Self-Update Card
            Card(
                colors = CardDefaults.cardColors(containerColor = extended.infoCardSurface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = AppStrings.appUpdateSectionTitle(currentLanguage),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = extended.titleText
                    )
                    Text(
                        text = AppStrings.currentVersionLabel(currentLanguage, appVersion, appVersionCode),
                        fontSize = 12.sp,
                        color = extended.mutedText
                    )
                    OutlinedTextField(
                        value = githubRepoInput,
                        onValueChange = {
                            githubRepoInput = it
                            onChangeGithubRepo(it)
                        },
                        label = { Text(AppStrings.githubRepoLabel(currentLanguage)) },
                        placeholder = { Text("username/familycart") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedButton(
                        onClick = {
                            onChangeGithubRepo(githubRepoInput)
                            isCheckingUpdate = true
                            updateStatusError = false
                            updateStatusMessage = AppStrings.checkingUpdatesStatus(currentLanguage)
                            availableUpdate = null
                            downloadedApkFile = null
                            scope.launch {
                                when (val res = AppUpdater.checkForUpdate(context, githubRepoInput)) {
                                    is UpdateCheckResult.UpToDate -> {
                                        isCheckingUpdate = false
                                        updateStatusError = false
                                        updateStatusMessage = AppStrings.upToDateStatus(currentLanguage, res.currentVersionName)
                                    }
                                    is UpdateCheckResult.Available -> {
                                        isCheckingUpdate = false
                                        updateStatusError = false
                                        availableUpdate = res.info
                                        updateStatusMessage = AppStrings.updateAvailableTitle(currentLanguage, res.info.versionName)
                                    }
                                    is UpdateCheckResult.Error -> {
                                        isCheckingUpdate = false
                                        updateStatusError = true
                                        updateStatusMessage = res.message
                                    }
                                }
                            }
                        },
                        enabled = !isCheckingUpdate && !isDownloadingUpdate,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(AppStrings.checkUpdatesBtn(currentLanguage))
                    }

                    if (isDownloadingUpdate) {
                        val pct = downloadProgress?.let { (it * 100).toInt() }
                        Text(
                            text = AppStrings.downloadingUpdateStatus(currentLanguage, pct),
                            fontSize = 12.sp,
                            color = extended.mutedText
                        )
                        if (downloadProgress != null) {
                            LinearProgressIndicator(
                                progress = { downloadProgress ?: 0f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }

                    availableUpdate?.let { info ->
                        if (!isDownloadingUpdate) {
                            Button(
                                onClick = {
                                    val cachedApk = downloadedApkFile
                                    if (cachedApk != null && cachedApk.exists()) {
                                        if (AppUpdater.canInstallPackages(context)) {
                                            AppUpdater.installApk(context, cachedApk)
                                        } else {
                                            updateStatusError = false
                                            updateStatusMessage = AppStrings.installPermissionNeeded(currentLanguage)
                                            AppUpdater.openInstallPermissionSettings(context)
                                        }
                                        return@Button
                                    }

                                    isDownloadingUpdate = true
                                    downloadProgress = 0f
                                    updateStatusError = false
                                    scope.launch {
                                        AppUpdater.downloadUpdateApk(context, info.apkUrl) { p ->
                                            downloadProgress = p
                                        }.onSuccess { apkFile ->
                                            isDownloadingUpdate = false
                                            downloadedApkFile = apkFile
                                            if (AppUpdater.canInstallPackages(context)) {
                                                AppUpdater.installApk(context, apkFile)
                                                    .onFailure { err ->
                                                        updateStatusError = true
                                                        updateStatusMessage = err.localizedMessage ?: "Install failed"
                                                    }
                                            } else {
                                                updateStatusError = false
                                                updateStatusMessage = AppStrings.installPermissionNeeded(currentLanguage)
                                                AppUpdater.openInstallPermissionSettings(context)
                                            }
                                        }.onFailure { err ->
                                            isDownloadingUpdate = false
                                            updateStatusError = true
                                            updateStatusMessage = err.localizedMessage ?: "Download failed"
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = extended.accentSuccess,
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (downloadedApkFile != null) {
                                        AppStrings.installNowBtn(currentLanguage)
                                    } else {
                                        AppStrings.downloadInstallBtn(currentLanguage)
                                    }
                                )
                            }
                        }
                    }

                    updateStatusMessage?.let { msg ->
                        Text(
                            text = msg,
                            fontSize = 12.sp,
                            color = if (updateStatusError) extended.accentError else extended.accentSuccess,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "${stringResource(R.string.app_name)} · v$appVersion",
                fontSize = 12.sp,
                color = extended.subtleText
            )
        }
    }

    if (showCategoryDialog) {
        CategoryManagerDialog(
            categories = categories,
            lang = currentLanguage,
            onAddCategory = onAddCategory,
            onUpdateCategory = onUpdateCategory,
            onDeleteCategory = onDeleteCategory,
            onDismiss = { showCategoryDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryManagerDialog(
    categories: List<Category>,
    lang: String,
    onAddCategory: (String, String) -> Unit,
    onUpdateCategory: (String, String, String) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val extended = LocalAppExtendedColors.current
    val emojiOptions = remember {
        listOf("🛒", "🥬", "🥛", "🥖", "🥩", "🍝", "❄️", "🍿", "🥤", "🧴", "🧼", "🐾", "👶", "💊", "👟", "🎁", "📦")
    }
    var newName by remember { mutableStateOf("") }
    var newIcon by remember { mutableStateOf("🛒") }
    var editingId by remember { mutableStateOf<String?>(null) }
    var editingName by remember { mutableStateOf("") }
    var editingIcon by remember { mutableStateOf("🛒") }
    var activeEmojiTarget by remember { mutableStateOf<String?>(null) } // "__new__" or categoryId

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = AppStrings.manageCategoriesBtn(lang),
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = extended.infoCardSurface,
                        border = BorderStroke(1.dp, extended.dividerColor),
                        modifier = Modifier
                            .size(42.dp)
                            .clickable {
                                activeEmojiTarget = if (activeEmojiTarget == "__new__") null else "__new__"
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(newIcon, fontSize = 20.sp)
                        }
                    }
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = { Text(AppStrings.addCategoryPlaceholder(lang), fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val clean = newName.trim()
                            if (clean.isNotEmpty()) {
                                onAddCategory(clean, newIcon)
                                newName = ""
                                newIcon = "🛒"
                                activeEmojiTarget = null
                            }
                        }
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "Add",
                            tint = extended.accentSuccess
                        )
                    }
                }

                if (activeEmojiTarget != null) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(extended.infoCardSurface, RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        emojiOptions.forEach { emoji ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (
                                    (activeEmojiTarget == "__new__" && newIcon == emoji) ||
                                    (activeEmojiTarget == editingId && editingIcon == emoji)
                                ) {
                                    extended.accentSuccess.copy(alpha = 0.2f)
                                } else {
                                    Color.Transparent
                                },
                                modifier = Modifier
                                    .size(32.dp)
                                    .clickable {
                                        if (activeEmojiTarget == "__new__") {
                                            newIcon = emoji
                                        } else {
                                            editingIcon = emoji
                                        }
                                        activeEmojiTarget = null
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(emoji, fontSize = 18.sp)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = extended.dividerColor)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(categories, key = { it.id }) { cat ->
                        val isEditing = editingId == cat.id
                        val displayName = AppStrings.categoryName(cat, lang)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = extended.infoCardSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isEditing) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = extended.cardSurface,
                                        border = BorderStroke(1.dp, extended.dividerColor),
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clickable {
                                                activeEmojiTarget = if (activeEmojiTarget == cat.id) null else cat.id
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(editingIcon, fontSize = 18.sp)
                                        }
                                    }
                                    OutlinedTextField(
                                        value = editingName,
                                        onValueChange = { editingName = it },
                                        label = { Text(AppStrings.categoryNameLabel(lang), fontSize = 11.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            val clean = editingName.trim()
                                            if (clean.isNotEmpty()) {
                                                onUpdateCategory(cat.id, clean, editingIcon)
                                            }
                                            editingId = null
                                            activeEmojiTarget = null
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = "Save",
                                            tint = extended.accentSuccess,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            editingId = null
                                            activeEmojiTarget = null
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Cancel",
                                            tint = extended.subtleText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(cat.icon, fontSize = 18.sp)
                                    Text(
                                        text = displayName,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = extended.titleText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            editingId = cat.id
                                            editingName = displayName
                                            editingIcon = cat.icon
                                            activeEmojiTarget = null
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = AppStrings.editCategoryTitle(lang),
                                            tint = extended.mutedText,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    if (categories.size > 1) {
                                        IconButton(
                                            onClick = { onDeleteCategory(cat.id) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Delete,
                                                contentDescription = "Delete",
                                                tint = extended.subtleText,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("OK")
            }
        }
    )
}

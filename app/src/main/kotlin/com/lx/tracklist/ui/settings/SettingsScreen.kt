package com.lx.tracklist.ui.settings

import android.Manifest
import com.lx.tracklist.ui.theme.isTabletLayout
import com.lx.tracklist.ui.theme.lxCardBorderWidth
import com.lx.tracklist.ui.theme.lxCardShape
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lx.tracklist.ui.components.ColorSwatch

import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.lx.tracklist.data.remote.AppUpdateChecker
import com.lx.tracklist.data.remote.AppUpdateStatus
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Remove
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextAlign
import com.lx.tracklist.data.backup.AutoBackupInterval
import com.lx.tracklist.data.backup.AutoBackupRules
import com.lx.tracklist.ui.components.LXChip
import com.lx.tracklist.util.formatCount
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import coil.compose.AsyncImage
import com.lx.tracklist.R
import com.lx.tracklist.data.local.StorageFileInfo
import com.lx.tracklist.data.local.StorageHelper
import com.lx.tracklist.data.model.CustomCategory
import com.lx.tracklist.data.model.MediaEntry
import com.lx.tracklist.data.model.MediaStatus
import com.lx.tracklist.data.model.MediaType
import com.lx.tracklist.data.model.SubCategory
import com.lx.tracklist.data.model.TrackingUnit
import com.lx.tracklist.data.model.UserProfile
import com.lx.tracklist.data.model.effectiveMediaType
import com.lx.tracklist.data.model.effectiveMediaTypeFor
import com.lx.tracklist.data.model.summarySubtitle
import com.lx.tracklist.data.model.validateCustomCategoryName
import com.lx.tracklist.data.remote.BatteryMode
import com.lx.tracklist.data.remote.BookSyncProgress
import com.lx.tracklist.data.remote.GameApiConfig
import com.lx.tracklist.data.remote.GameSyncProgress
import com.lx.tracklist.data.remote.JikanSyncProgress
import com.lx.tracklist.data.remote.MusicSyncProgress
import com.lx.tracklist.data.remote.SoftwareSyncProgress
import com.lx.tracklist.data.remote.SyncJob
import com.lx.tracklist.data.remote.SyncJobReadiness
import com.lx.tracklist.data.remote.TachiyomiResolveProgress
import com.lx.tracklist.data.remote.TmdbConfig
import com.lx.tracklist.data.remote.TmdbSyncProgress
import com.lx.tracklist.data.remote.mal.MalSyncProgress
import com.lx.tracklist.data.repository.ConflictStrategy
import com.lx.tracklist.ui.components.LXBadge
import com.lx.tracklist.ui.components.LXConfirmDialog
import com.lx.tracklist.ui.components.LXDialog
import com.lx.tracklist.ui.components.PasskeyVerificationDialog
import com.lx.tracklist.ui.components.SyncJobAction
import com.lx.tracklist.ui.components.SyncJobActionStyle
import com.lx.tracklist.ui.components.SyncJobCard
import com.lx.tracklist.ui.components.UserAvatarButton
import com.lx.tracklist.ui.components.getCategoryIcon
import com.lx.tracklist.ui.settings.ExportDestination
import com.lx.tracklist.ui.theme.LXAccent
import com.lx.tracklist.ui.theme.LXBackgroundBlack
import com.lx.tracklist.ui.theme.LXBorder
import com.lx.tracklist.ui.theme.LXErrorRed
import com.lx.tracklist.ui.theme.LXInfoBlue
import com.lx.tracklist.ui.theme.LXOnAccent
import com.lx.tracklist.ui.theme.LXPrimaryGreen
import com.lx.tracklist.ui.theme.LXWarningAmber
import com.lx.tracklist.util.formatReleaseNotesLines
import com.lx.tracklist.util.plural
import com.lx.tracklist.ui.theme.LXProgressTrack
import com.lx.tracklist.ui.theme.LXScoreGold
import com.lx.tracklist.ui.theme.LXSurfaceBlack
import com.lx.tracklist.ui.theme.LXSurfaceElevated
import com.lx.tracklist.ui.theme.LXTextPrimary
import com.lx.tracklist.ui.theme.LXTextSecondary
import com.lx.tracklist.ui.theme.LocalLXColors
import com.lx.tracklist.ui.theme.parseHexColor

enum class SettingsSubMenu(val title: String) {
    THEMES("Themes & Styling"),
    CATEGORIES("Custom Categories"),
    PROFILE_ORDER("Profile Order"),
    EXTERNAL_TRACKING("External Tracking"),
    SYNC_JOBS("External Sync Jobs"),
    STORAGE("Backup & Restore"),
    CONFLICTS("Conflict Resolution"),
    EXPORT_GUIDES("Export Guides & Help"),
    STARTUP_VIEW("Default Startup View"),
    PREFERENCES("Gestures & Navigation"),
    SECURITY("Security & Passkey"),
    ABOUT("About LX Track List")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onUserAvatarClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val jikanSyncState by viewModel.jikanSyncState.collectAsState()
    val tmdbSyncState by viewModel.tmdbSyncState.collectAsState()
    val bookSyncState by viewModel.bookSyncState.collectAsState()
    val gameSyncState by viewModel.gameSyncState.collectAsState()
    val musicSyncState by viewModel.musicSyncState.collectAsState()
    val softwareSyncState by viewModel.softwareSyncState.collectAsState()
    val malSyncState by viewModel.malSyncState.collectAsState()
    val tachiyomiResolveState by viewModel.tachiyomiResolveState.collectAsState()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isTablet = isTabletLayout()

    var activeSubMenu by rememberSaveable { mutableStateOf<SettingsSubMenu?>(null) }

    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var categoryToEdit by remember { mutableStateOf<CustomCategory?>(null) }
    var categoryToDelete by remember { mutableStateOf<CustomCategory?>(null) }
    var newCategoryName by remember { mutableStateOf("") }
    var newCategoryMediaType by remember { mutableStateOf<MediaType?>(MediaType.MANGA) }
    var newCategoryIsWatch by remember { mutableStateOf(false) }
    var newCategoryTrackingUnit by remember { mutableStateOf(TrackingUnit.CHAPTERS) }
    val colorOptions = listOf("#A7EF60", "#4DA8DA", "#BB86FC", "#FF7597", "#FFD700", "#00E5FF", "#FF8A65")
    var selectedColor by remember { mutableStateOf(colorOptions.first()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.checkStorageStatus(context)
        viewModel.refreshMalStatus(context)
    }

    val snackbarHostState = remember { SnackbarHostState() }

    // Surface every status message at the Scaffold level (visible across phone sub-pages & tablets)
    LaunchedEffect(state.statusMessage, state.isErrorMessage) {
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Long
            )
            viewModel.clearStatusMessage()
        }
    }

    // Clear notification when leaving the Settings screen so it does not persist across tabs
    DisposableEffect(Unit) {
        onDispose {
            viewModel.clearStatusMessage()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val ensureNotificationPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { viewModel.importFromUri(context, it) }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { viewModel.exportPendingToCustomUri(context, it) }
    }

    // Add Custom Category Dialog
    if (showAddCategoryDialog) {
        var categoryNameError by remember(showAddCategoryDialog) { mutableStateOf<String?>(null) }
        val selectedType = newCategoryMediaType ?: MediaType.MANGA
        val resetNewCategoryForm = {
            newCategoryName = ""
            newCategoryMediaType = MediaType.MANGA
            newCategoryIsWatch = false
            newCategoryTrackingUnit = TrackingUnit.CHAPTERS
            selectedColor = colorOptions.first()
            categoryNameError = null
        }

        LXDialog(
            onDismissRequest = {
                showAddCategoryDialog = false
                resetNewCategoryForm()
            },
            title = {
                Text("New Custom Category", color = LXTextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Category Name", style = MaterialTheme.typography.labelMedium, color = LXTextSecondary)
                    OutlinedTextField(
                        value = newCategoryName,
                        onValueChange = {
                            newCategoryName = it
                            categoryNameError = null
                        },
                        placeholder = { Text("e.g. Donghua, Web Novels, Documentaries...", color = LXTextSecondary) },
                        isError = categoryNameError != null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = LXPrimaryGreen,
                            unfocusedBorderColor = LXBorder,
                            errorBorderColor = LXErrorRed,
                            focusedTextColor = LXTextPrimary,
                            unfocusedTextColor = LXTextPrimary,
                            cursorColor = LXPrimaryGreen
                        )
                    )
                    if (categoryNameError != null) {
                        Text(
                            text = categoryNameError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = LXErrorRed
                        )
                    }

                    CustomCategoryConfigFields(
                        selectedMediaType = selectedType,
                        onMediaTypeSelected = { type ->
                            newCategoryMediaType = type
                            newCategoryIsWatch = type.isWatchType
                            newCategoryTrackingUnit = defaultTrackingUnitForBaseType(type, newCategoryTrackingUnit)
                        },
                        selectedTrackingUnit = newCategoryTrackingUnit,
                        onTrackingUnitSelected = { newCategoryTrackingUnit = it },
                        selectedColorHex = selectedColor,
                        onColorHexSelected = { selectedColor = it },
                        colorOptions = colorOptions
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val error = validateCustomCategoryName(
                            newCategoryName,
                            state.customCategories.map { it.name }
                        )
                        if (error != null) {
                            categoryNameError = error
                        } else {
                            viewModel.addCustomCategory(
                                name = newCategoryName,
                                isWatchType = selectedType.isWatchType,
                                trackingUnit = newCategoryTrackingUnit,
                                colorHex = selectedColor,
                                mediaType = selectedType
                            )
                            resetNewCategoryForm()
                            showAddCategoryDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LXPrimaryGreen, contentColor = LXBackgroundBlack),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Create Category", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddCategoryDialog = false
                    resetNewCategoryForm()
                }) {
                    Text("Cancel", color = LXTextSecondary)
                }
            }
        )
    }

    // Edit Custom Category Dialog
    categoryToEdit?.let { cat ->
        var editMediaType by remember(cat.id, cat.name) { mutableStateOf(cat.effectiveMediaType()) }
        var editTrackingUnit by remember(cat.id, cat.name) {
            mutableStateOf(defaultTrackingUnitForBaseType(cat.effectiveMediaType(), cat.trackingUnit))
        }
        var editColorHex by remember(cat.id, cat.name) { mutableStateOf(cat.colorHex) }

        LXDialog(
            onDismissRequest = { categoryToEdit = null },
            title = {
                Text("Edit \"${cat.name}\"", color = LXTextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Note: Changing the base type updates how this category behaves and appears; existing entries keep their own media type.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LXScoreGold
                    )

                    CustomCategoryConfigFields(
                        selectedMediaType = editMediaType,
                        onMediaTypeSelected = { type ->
                            editMediaType = type
                            editTrackingUnit = defaultTrackingUnitForBaseType(type, editTrackingUnit)
                        },
                        selectedTrackingUnit = editTrackingUnit,
                        onTrackingUnitSelected = { editTrackingUnit = it },
                        selectedColorHex = editColorHex,
                        onColorHexSelected = { editColorHex = it },
                        colorOptions = colorOptions
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateCustomCategory(
                            category = cat,
                            mediaType = editMediaType,
                            trackingUnit = editTrackingUnit,
                            colorHex = editColorHex
                        )
                        categoryToEdit = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LXPrimaryGreen, contentColor = LXBackgroundBlack),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Save Changes", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { categoryToEdit = null }) {
                    Text("Cancel", color = LXTextSecondary)
                }
            }
        )
    }

    // Delete Custom Category Confirmation Dialog
    categoryToDelete?.let { cat ->
        var entryCount by remember(cat.id, cat.name) { mutableStateOf(0) }
        var deleteEntriesToo by remember(cat.id, cat.name) { mutableStateOf(false) }

        LaunchedEffect(cat.id, cat.name) {
            entryCount = viewModel.countEntriesInCustomCategory(cat)
        }

        val baseTypeLabel = cat.effectiveMediaType().displayName
        val countLabel = if (entryCount == 1) "1 entry uses this category." else "$entryCount entries use this category."

        LXDialog(
            onDismissRequest = { categoryToDelete = null },
            title = { Text("Delete \"${cat.name}\"?", color = LXTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LXTextSecondary
                    )
                    if (entryCount > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { deleteEntriesToo = false }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = !deleteEntriesToo,
                                onClick = { deleteEntriesToo = false },
                                colors = RadioButtonDefaults.colors(selectedColor = LXPrimaryGreen)
                            )
                            Text(
                                text = "Move entries to $baseTypeLabel",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LXTextPrimary
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { deleteEntriesToo = true }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = deleteEntriesToo,
                                onClick = { deleteEntriesToo = true },
                                colors = RadioButtonDefaults.colors(selectedColor = LXErrorRed)
                            )
                            Text(
                                text = "Delete entries too",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (deleteEntriesToo) LXErrorRed else LXTextPrimary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCustomCategory(cat, deleteEntries = deleteEntriesToo && entryCount > 0)
                        categoryToDelete = null
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LXErrorRed, contentColor = com.lx.tracklist.ui.theme.contrastTextOn(LXErrorRed))
                ) {
                    Text(
                        text = if (deleteEntriesToo && entryCount > 0) "Delete All" else "Delete",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { categoryToDelete = null }) {
                    Text("Cancel", color = LXTextSecondary)
                }
            }
        )
    }

    // Analyzing File Progress Dialog
    if (state.isPreparingImport) {
        LXDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = {
                Text(
                    text = "Analyzing File...",
                    color = LXTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(
                        color = LXPrimaryGreen,
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp
                    )
                    Text(
                        text = "Reading entries and detecting categories...",
                        color = LXTextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        )
    }

    // Passkey prompt for an encrypted backup; the import preview opens once it decrypts.
    state.encryptedImportPrompt?.let { prompt ->
        val ownerName = prompt.profileName?.takeIf { it.isNotBlank() }
        PasskeyVerificationDialog(
            profileName = prompt.fileName,
            expectedPasskey = "",
            title = "Encrypted Backup",
            subtitle = if (ownerName != null) {
                "Enter the passkey \"$ownerName\" had when this backup was made"
            } else {
                "Enter the passkey this backup was encrypted with"
            },
            onPinEntered = { viewModel.submitEncryptedImportPasskey(it) },
            externalError = prompt.error,
            isVerifying = prompt.isDecrypting,
            onSuccess = {},
            onDismiss = { if (!prompt.isDecrypting) viewModel.cancelEncryptedImport() }
        )
    }

    // Import Preview and Confirmation Dialog
    val preview = state.importPreview
    if (preview != null) {
        LXDialog(
            onDismissRequest = {
                if (!preview.isImporting) {
                    viewModel.cancelImportPreview()
                }
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.FileDownload,
                        contentDescription = null,
                        tint = LXPrimaryGreen,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Confirm Import",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                        Text(
                            text = preview.sourceName,
                            style = MaterialTheme.typography.labelMedium,
                            color = LXTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Summary card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
                        border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
                        shape = lxCardShape()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Total in file: ${preview.totalCount} items",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LXTextSecondary
                                )
                                Text(
                                    text = "${preview.selectedCount} selected to import",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (preview.selectedCount > 0) LXPrimaryGreen else LXErrorRed
                                )
                            }

                            if (preview.jellyfin == null) {
                                TextButton(
                                    onClick = {
                                        if (preview.selectedCategoryKeys.size == preview.categoryGroups.size) {
                                            viewModel.deselectAllCategories()
                                        } else {
                                            viewModel.selectAllCategories()
                                        }
                                    },
                                    enabled = !preview.isImporting
                                ) {
                                    Text(
                                        text = if (preview.selectedCategoryKeys.size == preview.categoryGroups.size) "Deselect All" else "Select All",
                                        color = LXPrimaryGreen,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }

                    // Tachiyomi Favorites Toggle Option
                    if (preview.isTachiyomiSource) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
                            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
                            shape = lxCardShape()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !preview.isImporting) {
                                        viewModel.setImportFavorites(!preview.importFavorites)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (preview.importFavorites) LXErrorRed.copy(alpha = 0.15f)
                                                else LXSurfaceElevated
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (preview.importFavorites) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                            contentDescription = null,
                                            tint = if (preview.importFavorites) LXErrorRed else LXTextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Column {
                                        Text(
                                            text = "Import as Favorites",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = LXTextPrimary
                                        )
                                        Text(
                                            text = if (preview.importFavorites)
                                                "Entries will be starred as favorites"
                                            else
                                                "Import as normal items (not favorites)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (preview.importFavorites) LXPrimaryGreen else LXTextSecondary
                                        )
                                    }
                                }

                                Switch(
                                    checked = preview.importFavorites,
                                    onCheckedChange = { viewModel.setImportFavorites(it) },
                                    enabled = !preview.isImporting,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = LXBackgroundBlack,
                                        checkedTrackColor = LXPrimaryGreen,
                                        uncheckedThumbColor = LXTextSecondary,
                                        uncheckedTrackColor = LXSurfaceElevated
                                    )
                                )
                            }
                        }
                    }

                    val jellyfinPreview = preview.jellyfin
                    if (jellyfinPreview != null) {
                        // Jellyfin backup: one Jellyfin user + library checklist instead of the category list.
                        JellyfinImportSection(
                            jellyfin = jellyfinPreview,
                            isEnabled = !preview.isImporting,
                            onSelectUser = { viewModel.selectJellyfinUser(it) },
                            onToggleLibrary = { viewModel.toggleJellyfinLibrary(it) },
                            onSetAllLibraries = { viewModel.setAllJellyfinLibrariesSelected(it) },
                            onKeepSubCategoriesChange = { viewModel.setKeepJellyfinLibrariesAsSubCategories(it) }
                        )
                    } else {
                        Text(
                            text = "Choose types / categories to import:",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = LXTextSecondary
                        )

                        // Categories list
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            preview.categoryGroups.forEach { group ->
                                val isChecked = preview.selectedCategoryKeys.contains(group.key)
                                CategoryGroupCard(
                                    group = group,
                                    isSelected = isChecked,
                                    isEnabled = !preview.isImporting,
                                    onToggle = { viewModel.toggleCategorySelection(group.key) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        ensureNotificationPermission()
                        viewModel.confirmImport()
                    },
                    enabled = preview.selectedCount > 0 && !preview.isImporting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LXPrimaryGreen,
                        contentColor = LXBackgroundBlack,
                        disabledContainerColor = LXSurfaceElevated,
                        disabledContentColor = LXTextSecondary
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    if (preview.isImporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = LXBackgroundBlack,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Importing...", fontWeight = FontWeight.Bold)
                    } else {
                        Text(
                            text = "Import (${preview.selectedCount})",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.cancelImportPreview() },
                    enabled = !preview.isImporting
                ) {
                    Text("Cancel", color = LXTextSecondary)
                }
            }
        )
    }

    // Preparing Export Progress Dialog
    if (state.isPreparingExport) {
        LXDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = {
                Text(
                    text = "Preparing Export...",
                    color = LXTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(
                        color = LXPrimaryGreen,
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp
                    )
                    Text(
                        text = "Loading library entries and categories...",
                        color = LXTextSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        )
    }

    // Duplicate Merge Preview and Confirmation Dialog
    val duplicatePreview = state.duplicateMergePreview
    if (duplicatePreview != null) {
        val pairCount = duplicatePreview.size
        LXDialog(
            onDismissRequest = { viewModel.dismissDuplicatePreview() },
            title = {
                Text(
                    text = "Confirm Duplicate Merge",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${plural(pairCount, "pair")} will be merged. Duplicate entries will be combined into the primary entry and removed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LXTextSecondary
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(duplicatePreview) { pair ->
                            val primaryYear = pair.primary.airedStartDate?.let { MediaEntry.extractYearFromMillis(it) }
                            val primaryMeta = buildList {
                                add(pair.primary.mediaType.singularName)
                                primaryYear?.let { add(it) }
                                pair.primary.externalSource?.takeIf { it.isNotBlank() }?.let { add(it) }
                            }.joinToString(" · ")
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(LXSurfaceBlack)
                                    .border(1.dp, LXBorder, RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Keep: ${pair.primary.title}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = LXTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Merge: ${pair.duplicate.title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LXTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (primaryMeta.isNotBlank()) {
                                    Text(
                                        text = primaryMeta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LXTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.mergeDuplicates() },
                    enabled = !state.isMergingDuplicates,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LXAccent,
                        contentColor = LXOnAccent
                    )
                ) {
                    Text(
                        text = if (state.isMergingDuplicates) "Merging..." else "Merge $pairCount",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissDuplicatePreview() },
                    enabled = !state.isMergingDuplicates
                ) {
                    Text("Cancel", color = LXTextSecondary)
                }
            }
        )
    }

    // Export Preview and Confirmation Dialog
    val exportPreview = state.exportPreview
    if (exportPreview != null) {
        LXDialog(
            onDismissRequest = {
                if (!exportPreview.isExporting) {
                    viewModel.cancelExportPreview()
                }
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.FileDownload,
                        contentDescription = null,
                        tint = LXPrimaryGreen,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Custom Export Options",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                        Text(
                            text = "Choose destination, categories & subcategories to export",
                            style = MaterialTheme.typography.labelMedium,
                            color = LXTextSecondary
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!state.activeUser.passKey.isNullOrBlank()) {
                        EncryptedBackupNote(profileName = state.activeUser.name)
                    }

                    // Export destination selection
                    Text(
                        text = "Export Destination:",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = LXTextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = exportPreview.destination == ExportDestination.HOME_OUTPUT_FOLDER,
                            onClick = { viewModel.setExportDestination(ExportDestination.HOME_OUTPUT_FOLDER) },
                            enabled = state.hasStoragePermission && !exportPreview.isExporting,
                            label = { Text("Home /output", style = MaterialTheme.typography.bodySmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LXPrimaryGreen,
                                selectedLabelColor = LXBackgroundBlack,
                                containerColor = LXSurfaceElevated,
                                labelColor = LXTextSecondary
                            )
                        )

                        FilterChip(
                            selected = exportPreview.destination == ExportDestination.CUSTOM_FILE,
                            onClick = { viewModel.setExportDestination(ExportDestination.CUSTOM_FILE) },
                            enabled = !exportPreview.isExporting,
                            label = { Text("Custom File (Export File\u2026)", style = MaterialTheme.typography.bodySmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LXPrimaryGreen,
                                selectedLabelColor = LXBackgroundBlack,
                                containerColor = LXSurfaceElevated,
                                labelColor = LXTextSecondary
                            )
                        )
                    }

                    // Summary Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
                        border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
                        shape = lxCardShape()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Total in library: ${exportPreview.totalCount} items",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LXTextSecondary
                                )
                                Text(
                                    text = "${exportPreview.selectedCount} selected to export",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (exportPreview.selectedCount > 0) LXPrimaryGreen else LXErrorRed
                                )
                            }

                            TextButton(
                                onClick = {
                                    if (exportPreview.isAllSelected) {
                                        viewModel.deselectAllExportCategories()
                                    } else {
                                        viewModel.selectAllExportCategories()
                                    }
                                },
                                enabled = !exportPreview.isExporting
                            ) {
                                Text(
                                    text = if (exportPreview.isAllSelected) "Deselect All" else "Select All",
                                    color = LXPrimaryGreen,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }

                    Text(
                        text = "Categories & Subcategories to export:",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = LXTextSecondary
                    )

                    // Categories & Subcategories checklist
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        exportPreview.sections.forEach { section ->
                            if (!section.hasSubCategories && section.items.size == 1) {
                                val group = section.items.first()
                                CategoryGroupCard(
                                    group = group,
                                    isSelected = exportPreview.isKeySelected(group.key),
                                    isEnabled = !exportPreview.isExporting,
                                    onToggle = { viewModel.toggleExportCategorySelection(group.key) }
                                )
                            } else {
                                ExportCategorySectionCard(
                                    section = section,
                                    subCategories = exportPreview.subCategories,
                                    isKeySelected = exportPreview::isKeySelected,
                                    isEnabled = !exportPreview.isExporting,
                                    onToggleSection = { viewModel.toggleExportCategoryKeys(section.allKeys) },
                                    onToggleItem = { key -> viewModel.toggleExportCategorySelection(key) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (exportPreview.destination == ExportDestination.HOME_OUTPUT_FOLDER) {
                            viewModel.confirmExportToHomeOutput(context)
                        } else {
                            viewModel.startCustomExport {
                                exportLauncher.launch(
                                    StorageHelper.buildManualExportFileName(
                                        profileName = state.activeUser.name,
                                        stamp = StorageHelper.manualExportStamp(),
                                        encrypted = !state.activeUser.passKey.isNullOrBlank()
                                    )
                                )
                            }
                        }
                    },
                    enabled = exportPreview.selectedCount > 0 && !exportPreview.isExporting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LXPrimaryGreen,
                        contentColor = LXBackgroundBlack,
                        disabledContainerColor = LXSurfaceElevated,
                        disabledContentColor = LXTextSecondary
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    if (exportPreview.isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = LXBackgroundBlack,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Exporting...", fontWeight = FontWeight.Bold)
                    } else {
                        val actionLabel = if (exportPreview.destination == ExportDestination.HOME_OUTPUT_FOLDER) "Export" else "Export File\u2026"
                        Text(
                            text = "$actionLabel (${exportPreview.selectedCount})",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.cancelExportPreview() },
                    enabled = !exportPreview.isExporting
                ) {
                    Text("Cancel", color = LXTextSecondary)
                }
            }
        )
    }

    BackHandler(enabled = !isTablet && activeSubMenu != null) {
        activeSubMenu = null
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = LXBackgroundBlack,
        contentWindowInsets = if (isTablet) ScaffoldDefaults.contentWindowInsets else WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { snackbarData ->
                StatusMessageBanner(
                    message = snackbarData.visuals.message,
                    isError = state.isErrorMessage,
                    onDismiss = {
                        snackbarData.dismiss()
                        viewModel.clearStatusMessage()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (!isTablet && activeSubMenu != null) activeSubMenu!!.title else "Settings & Storage",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                },
                navigationIcon = {
                    if (!isTablet && activeSubMenu != null) {
                        IconButton(onClick = { activeSubMenu = null }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = LXPrimaryGreen
                            )
                        }
                    } else {
                        UserAvatarButton(
                            activeUser = state.activeUser,
                            onClick = onUserAvatarClick
                        )
                    }
                },
                actions = {
                    if (!isTablet && activeSubMenu == SettingsSubMenu.CATEGORIES) {
                        IconButton(onClick = { showAddCategoryDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Add Category", tint = LXPrimaryGreen)
                        }
                    } else if (!isTablet && activeSubMenu == SettingsSubMenu.STORAGE) {
                        IconButton(onClick = {
                            viewModel.clearStatusMessage()
                            viewModel.checkStorageStatus(context)
                        }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = LXPrimaryGreen)
                        }
                    } else if (activeSubMenu == null || isTablet) {
                        IconButton(onClick = {
                            viewModel.clearStatusMessage()
                            viewModel.checkStorageStatus(context)
                        }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = LXPrimaryGreen)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LXBackgroundBlack)
            )
        }
    ) { paddingValues ->
        if (isTablet) {
            // Adaptive Two-Pane Layout for Tablets
            val currentSelection = activeSubMenu ?: SettingsSubMenu.CATEGORIES
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Left Master Pane: Settings Navigation Menu
                val masterPaneWidth = when {
                    configuration.screenWidthDp >= 1100 -> 340.dp
                    configuration.screenWidthDp >= 900 -> 300.dp
                    configuration.screenWidthDp >= 750 -> 270.dp
                    else -> 260.dp
                }
                Card(
                    modifier = Modifier
                        .width(masterPaneWidth)
                        .fillMaxHeight(),
                    colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
                    border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
                    shape = lxCardShape()
                ) {
                    SettingsMainMenu(
                        state = state,
                        jikanSyncState = jikanSyncState,
                        tmdbSyncState = tmdbSyncState,
                        bookSyncState = bookSyncState,
                        gameSyncState = gameSyncState,
                        musicSyncState = musicSyncState,
                        softwareSyncState = softwareSyncState,
                        tachiyomiResolveState = tachiyomiResolveState,
                        malSyncState = malSyncState,
                        selectedSubMenu = currentSelection,
                        onSelectSubMenu = { activeSubMenu = it }
                    )
                }

                // Right Detail Pane: Active Sub-Menu Content
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    when (currentSelection) {
                        SettingsSubMenu.THEMES -> ThemesContent(activeProfile = state.activeUser)
                        SettingsSubMenu.CATEGORIES -> CustomCategoriesContent(
                            customCategories = state.customCategories,
                            onAddCategoryClick = { showAddCategoryDialog = true },
                            onEditCategoryClick = { categoryToEdit = it },
                            onDeleteCategoryClick = { categoryToDelete = it }
                        )
                        SettingsSubMenu.PROFILE_ORDER -> ProfileOrderContent(
                            profiles = state.allUsers,
                            activeUserId = state.activeUser.id,
                            onReorder = { viewModel.reorderProfiles(it) },
                            onResetOrder = { viewModel.resetProfileOrder() }
                        )
                        SettingsSubMenu.EXTERNAL_TRACKING -> ExternalTrackingContent(
                            activeProfileName = state.activeUser.name,
                            activeProfileAvatarColorHex = state.activeUser.avatarColorHex,
                            malSyncState = malSyncState,
                            isMalConnected = state.isMalConnected,
                            isMalConnecting = state.isMalConnecting,
                            malUsername = state.malUsername,
                            malPictureUrl = state.malPictureUrl,
                            isMalAutoSyncEnabled = state.isMalAutoSyncEnabled,
                            malLastSyncFormatted = state.malLastSyncFormatted,
                            isMalConfigured = state.isMalConfigured,
                            onStartMalAuth = { viewModel.startMalAuth(context) },
                            onDisconnectMal = { viewModel.disconnectMal(context) },
                            onSetMalAutoSync = { enabled -> viewModel.setMalAutoSync(enabled, context) },
                            onStartMalPull = {
                                ensureNotificationPermission()
                                viewModel.startMalPull(context)
                            },
                            onCancelMalPull = { viewModel.cancelMalPull() }
                        )
                        SettingsSubMenu.SYNC_JOBS -> SyncJobsContent(
                            jikanSyncState = jikanSyncState,
                            tmdbSyncState = tmdbSyncState,
                            bookSyncState = bookSyncState,
                            gameSyncState = gameSyncState,
                            musicSyncState = musicSyncState,
                            softwareSyncState = softwareSyncState,
                            tachiyomiResolveState = tachiyomiResolveState,
                            refetchEntryCounts = state.refetchEntryCounts,
                            dataFolderPath = StorageHelper.getDisplayDataFolderPath(context, state.homeFolderPath),
                            onStartJikanSync = { force, replaceCustom ->
                                ensureNotificationPermission()
                                viewModel.startJikanSync(context, force, replaceCustom)
                            },
                            onCancelJikanSync = { viewModel.cancelJikanSync(context) },
                            onStartTmdbSync = { force, replaceCustom ->
                                ensureNotificationPermission()
                                viewModel.startTmdbSync(context, force, replaceCustom)
                            },
                            onCancelTmdbSync = { viewModel.cancelTmdbSync(context) },
                            onStartBookSync = { force, replaceCustom ->
                                ensureNotificationPermission()
                                viewModel.startBookSync(context, force, replaceCustom)
                            },
                            onCancelBookSync = { viewModel.cancelBookSync(context) },
                            onStartGameSync = { force, replaceCustom ->
                                ensureNotificationPermission()
                                viewModel.startGameSync(context, force, replaceCustom)
                            },
                            onCancelGameSync = { viewModel.cancelGameSync(context) },
                            onStartMusicSync = { force, replaceCustom ->
                                ensureNotificationPermission()
                                viewModel.startMusicSync(context, force, replaceCustom)
                            },
                            onCancelMusicSync = { viewModel.cancelMusicSync(context) },
                            onStartSoftwareSync = { force, replaceCustom ->
                                ensureNotificationPermission()
                                viewModel.startSoftwareSync(context, force, replaceCustom)
                            },
                            onCancelSoftwareSync = { viewModel.cancelSoftwareSync(context) },
                            onStartTachiyomiResolution = {
                                ensureNotificationPermission()
                                viewModel.startTachiyomiResolution(context)
                            },
                            onCancelTachiyomiResolution = { viewModel.cancelTachiyomiResolution(context) }
                        )
                        SettingsSubMenu.STORAGE -> BackupStorageContent(
                            state = state,
                            onCheckStorageStatus = { viewModel.checkStorageStatus(context) },
                            onRequestStoragePermission = { viewModel.requestStoragePermission(context) },
                            onExportToHomeOutput = { viewModel.prepareExport(ExportDestination.HOME_OUTPUT_FOLDER) },
                            onImportAllLocalFiles = {
                                ensureNotificationPermission()
                                viewModel.importAllLocalFiles(context)
                            },
                            onImportLocalFile = {
                                ensureNotificationPermission()
                                viewModel.importLocalFile(context, it)
                            },
                            onPickFile = {
                                ensureNotificationPermission()
                                importLauncher.launch("*/*")
                            },
                            onSaveAs = { viewModel.prepareExport(ExportDestination.CUSTOM_FILE) },
                            onSetTachiyomiImportAsFavorites = { viewModel.setTachiyomiImportAsFavorites(it) },
                            onReindexCovers = { viewModel.reindexCoverImages(context) },
                            onClearCoverCache = { viewModel.clearCoverCache(context) },
                            onClearUnlinkedCoverCache = { viewModel.clearUnlinkedCoverCache(context) },
                            onChangeStoragePath = { viewModel.setCustomStoragePath(context, it) },
                            onSetAutoBackupEnabled = { enabled ->
                                if (enabled) ensureNotificationPermission()
                                viewModel.setAutoBackupEnabled(context, enabled)
                            },
                            onSetAutoBackupInterval = { viewModel.setAutoBackupInterval(context, it) },
                            onSetAutoBackupMaxCount = { viewModel.setAutoBackupMaxCount(context, it) },
                            onChangeAutoBackupFolder = { viewModel.setAutoBackupFolder(context, it) },
                            onNavigateToExportGuides = { activeSubMenu = SettingsSubMenu.EXPORT_GUIDES }
                        )
                        SettingsSubMenu.CONFLICTS -> ConflictResolutionContent(
                            selectedStrategy = state.selectedConflictStrategy,
                            onSelectStrategy = { viewModel.setConflictStrategy(it) },
                            onMergeDuplicates = { viewModel.scanDuplicates() },
                            isScanningDuplicates = state.isScanningDuplicates || state.isMergingDuplicates
                        )
                        SettingsSubMenu.EXPORT_GUIDES -> ExportGuidesContent(
                            onNavigateToStorage = { activeSubMenu = SettingsSubMenu.STORAGE }
                        )
                        SettingsSubMenu.STARTUP_VIEW -> StartupViewContent(
                            state = state,
                            onUpdateStartupDefaults = { profileId, mediaType, customCat, subCat, status ->
                                viewModel.updateStartupDefaults(profileId, mediaType, customCat, subCat, status)
                            },
                            onResetStartupDefaults = { viewModel.resetStartupDefaults(it) }
                        )
                        SettingsSubMenu.PREFERENCES -> PreferencesContent(
                            isSwipeToSwitchTabsEnabled = state.isSwipeToSwitchTabsEnabled,
                            onSetSwipeToSwitchTabsEnabled = { viewModel.setSwipeToSwitchTabsEnabled(it) },
                            onNavigateToStartupView = { activeSubMenu = SettingsSubMenu.STARTUP_VIEW }
                        )
                        SettingsSubMenu.SECURITY -> SecurityContent(
                            activeUser = state.activeUser,
                            onUpdatePassKey = { viewModel.updatePassKey(it) }
                        )
                        SettingsSubMenu.ABOUT -> AboutContent(
                            state = state,
                            onCheckForUpdates = { viewModel.checkForUpdates() },
                            onDownloadUpdate = { viewModel.downloadAndInstallUpdate(it) },
                            onCancelDownload = { viewModel.cancelUpdateDownload() },
                            onInstallDownloadedUpdate = { viewModel.installDownloadedUpdate(it) }
                        )
                    }
                }
            }
        } else {
            // Phone Single-Pane Layout with Sub-menus
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.TopCenter
            ) {
                when (val subMenu = activeSubMenu) {
                    null -> {
                        SettingsMainMenu(
                            state = state,
                            jikanSyncState = jikanSyncState,
                            tmdbSyncState = tmdbSyncState,
                            bookSyncState = bookSyncState,
                            gameSyncState = gameSyncState,
                            musicSyncState = musicSyncState,
                            softwareSyncState = softwareSyncState,
                            tachiyomiResolveState = tachiyomiResolveState,
                            malSyncState = malSyncState,
                            selectedSubMenu = null,
                            onSelectSubMenu = { activeSubMenu = it },
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                    SettingsSubMenu.THEMES -> {
                        ThemesContent(
                            activeProfile = state.activeUser,
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                    SettingsSubMenu.CATEGORIES -> {
                        CustomCategoriesContent(
                            customCategories = state.customCategories,
                            onAddCategoryClick = { showAddCategoryDialog = true },
                            onEditCategoryClick = { categoryToEdit = it },
                            onDeleteCategoryClick = { categoryToDelete = it },
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                    SettingsSubMenu.PROFILE_ORDER -> {
                        ProfileOrderContent(
                            profiles = state.allUsers,
                            activeUserId = state.activeUser.id,
                            onReorder = { viewModel.reorderProfiles(it) },
                            onResetOrder = { viewModel.resetProfileOrder() },
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                    SettingsSubMenu.EXTERNAL_TRACKING -> {
                        ExternalTrackingContent(
                            activeProfileName = state.activeUser.name,
                            activeProfileAvatarColorHex = state.activeUser.avatarColorHex,
                            malSyncState = malSyncState,
                            isMalConnected = state.isMalConnected,
                            isMalConnecting = state.isMalConnecting,
                            malUsername = state.malUsername,
                            malPictureUrl = state.malPictureUrl,
                            isMalAutoSyncEnabled = state.isMalAutoSyncEnabled,
                            malLastSyncFormatted = state.malLastSyncFormatted,
                            isMalConfigured = state.isMalConfigured,
                            onStartMalAuth = { viewModel.startMalAuth(context) },
                            onDisconnectMal = { viewModel.disconnectMal(context) },
                            onSetMalAutoSync = { enabled -> viewModel.setMalAutoSync(enabled, context) },
                            onStartMalPull = {
                                ensureNotificationPermission()
                                viewModel.startMalPull(context)
                            },
                            onCancelMalPull = { viewModel.cancelMalPull() },
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                    SettingsSubMenu.SYNC_JOBS -> {
                        SyncJobsContent(
                            jikanSyncState = jikanSyncState,
                            tmdbSyncState = tmdbSyncState,
                            bookSyncState = bookSyncState,
                            gameSyncState = gameSyncState,
                            musicSyncState = musicSyncState,
                            softwareSyncState = softwareSyncState,
                            tachiyomiResolveState = tachiyomiResolveState,
                            refetchEntryCounts = state.refetchEntryCounts,
                            dataFolderPath = StorageHelper.getDisplayDataFolderPath(context, state.homeFolderPath),
                            onStartJikanSync = { force, replaceCustom ->
                                ensureNotificationPermission()
                                viewModel.startJikanSync(context, force, replaceCustom)
                            },
                            onCancelJikanSync = { viewModel.cancelJikanSync(context) },
                            onStartTmdbSync = { force, replaceCustom ->
                                ensureNotificationPermission()
                                viewModel.startTmdbSync(context, force, replaceCustom)
                            },
                            onCancelTmdbSync = { viewModel.cancelTmdbSync(context) },
                            onStartBookSync = { force, replaceCustom ->
                                ensureNotificationPermission()
                                viewModel.startBookSync(context, force, replaceCustom)
                            },
                            onCancelBookSync = { viewModel.cancelBookSync(context) },
                            onStartGameSync = { force, replaceCustom ->
                                ensureNotificationPermission()
                                viewModel.startGameSync(context, force, replaceCustom)
                            },
                            onCancelGameSync = { viewModel.cancelGameSync(context) },
                            onStartMusicSync = { force, replaceCustom ->
                                ensureNotificationPermission()
                                viewModel.startMusicSync(context, force, replaceCustom)
                            },
                            onCancelMusicSync = { viewModel.cancelMusicSync(context) },
                            onStartSoftwareSync = { force, replaceCustom ->
                                ensureNotificationPermission()
                                viewModel.startSoftwareSync(context, force, replaceCustom)
                            },
                            onCancelSoftwareSync = { viewModel.cancelSoftwareSync(context) },
                            onStartTachiyomiResolution = {
                                ensureNotificationPermission()
                                viewModel.startTachiyomiResolution(context)
                            },
                            onCancelTachiyomiResolution = { viewModel.cancelTachiyomiResolution(context) },
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                    SettingsSubMenu.STORAGE -> {
                        BackupStorageContent(
                            state = state,
                            onCheckStorageStatus = { viewModel.checkStorageStatus(context) },
                            onRequestStoragePermission = { viewModel.requestStoragePermission(context) },
                            onExportToHomeOutput = { viewModel.prepareExport(ExportDestination.HOME_OUTPUT_FOLDER) },
                            onImportAllLocalFiles = {
                                ensureNotificationPermission()
                                viewModel.importAllLocalFiles(context)
                            },
                            onImportLocalFile = {
                                ensureNotificationPermission()
                                viewModel.importLocalFile(context, it)
                            },
                            onPickFile = {
                                ensureNotificationPermission()
                                importLauncher.launch("*/*")
                            },
                            onSaveAs = { viewModel.prepareExport(ExportDestination.CUSTOM_FILE) },
                            onSetTachiyomiImportAsFavorites = { viewModel.setTachiyomiImportAsFavorites(it) },
                            onReindexCovers = { viewModel.reindexCoverImages(context) },
                            onClearCoverCache = { viewModel.clearCoverCache(context) },
                            onClearUnlinkedCoverCache = { viewModel.clearUnlinkedCoverCache(context) },
                            onChangeStoragePath = { viewModel.setCustomStoragePath(context, it) },
                            onSetAutoBackupEnabled = { enabled ->
                                if (enabled) ensureNotificationPermission()
                                viewModel.setAutoBackupEnabled(context, enabled)
                            },
                            onSetAutoBackupInterval = { viewModel.setAutoBackupInterval(context, it) },
                            onSetAutoBackupMaxCount = { viewModel.setAutoBackupMaxCount(context, it) },
                            onChangeAutoBackupFolder = { viewModel.setAutoBackupFolder(context, it) },
                            onNavigateToExportGuides = { activeSubMenu = SettingsSubMenu.EXPORT_GUIDES },
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                    SettingsSubMenu.CONFLICTS -> {
                        ConflictResolutionContent(
                            selectedStrategy = state.selectedConflictStrategy,
                            onSelectStrategy = { viewModel.setConflictStrategy(it) },
                            onMergeDuplicates = { viewModel.scanDuplicates() },
                            isScanningDuplicates = state.isScanningDuplicates || state.isMergingDuplicates,
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                    SettingsSubMenu.EXPORT_GUIDES -> {
                        ExportGuidesContent(
                            onNavigateToStorage = { activeSubMenu = SettingsSubMenu.STORAGE },
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                    SettingsSubMenu.STARTUP_VIEW -> {
                        StartupViewContent(
                            state = state,
                            onUpdateStartupDefaults = { profileId, mediaType, customCat, subCat, status ->
                                viewModel.updateStartupDefaults(profileId, mediaType, customCat, subCat, status)
                            },
                            onResetStartupDefaults = { viewModel.resetStartupDefaults(it) },
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                    SettingsSubMenu.PREFERENCES -> {
                        PreferencesContent(
                            isSwipeToSwitchTabsEnabled = state.isSwipeToSwitchTabsEnabled,
                            onSetSwipeToSwitchTabsEnabled = { viewModel.setSwipeToSwitchTabsEnabled(it) },
                            onNavigateToStartupView = { activeSubMenu = SettingsSubMenu.STARTUP_VIEW },
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                    SettingsSubMenu.SECURITY -> {
                        SecurityContent(
                            activeUser = state.activeUser,
                            onUpdatePassKey = { viewModel.updatePassKey(it) },
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                    SettingsSubMenu.ABOUT -> {
                        AboutContent(
                            state = state,
                            onCheckForUpdates = { viewModel.checkForUpdates() },
                            onDownloadUpdate = { viewModel.downloadAndInstallUpdate(it) },
                            onCancelDownload = { viewModel.cancelUpdateDownload() },
                            onInstallDownloadedUpdate = { viewModel.installDownloadedUpdate(it) },
                            modifier = Modifier.widthIn(max = 840.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryGroupCard(
    group: ImportCategoryGroup,
    isSelected: Boolean,
    isEnabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) LXPrimaryGreen.copy(alpha = 0.12f) else LXSurfaceElevated)
            .border(
                width = 1.dp,
                color = if (isSelected) LXPrimaryGreen.copy(alpha = 0.6f) else LXBorder,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(enabled = isEnabled, onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggle() },
                enabled = isEnabled,
                colors = CheckboxDefaults.colors(
                    checkedColor = LXPrimaryGreen,
                    checkmarkColor = LXBackgroundBlack,
                    uncheckedColor = LXTextSecondary
                )
            )

            Spacer(modifier = Modifier.width(6.dp))

            Icon(
                imageVector = categoryIconForGroup(group.isCustomCategory, group.mediaType),
                contentDescription = null,
                tint = if (isSelected) LXPrimaryGreen else LXTextSecondary,
                modifier = Modifier.size(18.dp)
            )

            Spacer(modifier = Modifier.width(8.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = group.displayName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = LXTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val hasMetadata = group.isSubCategory || group.isCustomCategory || !group.parentCategoryName.isNullOrBlank()
                if (hasMetadata) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (group.isSubCategory) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(LXPrimaryGreen.copy(alpha = 0.2f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "SUBCATEGORY",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = LXPrimaryGreen,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        } else if (group.isCustomCategory) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(LXPrimaryGreen.copy(alpha = 0.2f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "CUSTOM CATEGORY",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = LXPrimaryGreen,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        if (!group.parentCategoryName.isNullOrBlank()) {
                            Text(
                                text = "in ${group.parentCategoryName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = LXTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(LXSurfaceBlack)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = "${group.count} ${if (group.count == 1) "item" else "items"}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = LXTextSecondary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

private fun categoryIconForGroup(isCustomCategory: Boolean, mediaType: MediaType?) =
    if (isCustomCategory || mediaType == null) Icons.Default.Bookmark else getCategoryIcon(mediaType)

@Composable
private fun ExportCategorySectionCard(
    section: ExportCategorySection,
    subCategories: List<SubCategory>,
    isKeySelected: (String) -> Boolean,
    isEnabled: Boolean,
    onToggleSection: () -> Unit,
    onToggleItem: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember(section.parentKey) { mutableStateOf(true) }
    val selectedItemCount = section.items.count { isKeySelected(it.key) }
    val toggleState = when (selectedItemCount) {
        0 -> ToggleableState.Off
        section.items.size -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
    val selectedEntryCount = section.items.filter { isKeySelected(it.key) }.sumOf { it.count }
    val isAnySelected = selectedItemCount > 0
    val categoryLookupKey = section.customCategoryName ?: section.mediaType?.name ?: section.displayName

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isAnySelected) LXPrimaryGreen.copy(alpha = 0.08f) else LXSurfaceElevated)
            .border(
                width = 1.dp,
                color = if (isAnySelected) LXPrimaryGreen.copy(alpha = 0.55f) else LXBorder,
                shape = RoundedCornerShape(8.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = isEnabled) { expanded = !expanded }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                TriStateCheckbox(
                    state = toggleState,
                    onClick = onToggleSection,
                    enabled = isEnabled,
                    colors = CheckboxDefaults.colors(
                        checkedColor = LXPrimaryGreen,
                        checkmarkColor = LXBackgroundBlack,
                        uncheckedColor = LXTextSecondary
                    )
                )

                Spacer(modifier = Modifier.width(6.dp))

                Icon(
                    imageVector = categoryIconForGroup(section.isCustomCategory, section.mediaType),
                    contentDescription = null,
                    tint = if (isAnySelected) LXPrimaryGreen else LXTextSecondary,
                    modifier = Modifier.size(18.dp)
                )

                Spacer(modifier = Modifier.width(8.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = section.displayName,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = LXTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$selectedItemCount/${section.items.size} groups selected",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isAnySelected) LXPrimaryGreen else LXTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(LXSurfaceBlack)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    val countText = if (selectedEntryCount == section.totalCount) {
                        "${section.totalCount} ${if (section.totalCount == 1) "item" else "items"}"
                    } else {
                        "$selectedEntryCount/${section.totalCount} items"
                    }
                    Text(
                        text = countText,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = LXTextSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse subcategories" else "Expand subcategories",
                    tint = LXTextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (expanded) {
            HorizontalDivider(color = LXBorder.copy(alpha = 0.6f), thickness = 1.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 10.dp, top = 6.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                section.items.forEach { item ->
                    val itemSelected = isKeySelected(item.key)
                    val subColorHex = if (item.isSubCategory) {
                        subCategories.firstOrNull { sub ->
                            sub.categoryKey.trim().equals(categoryLookupKey, ignoreCase = true) &&
                                sub.name.trim().equals(item.subCategoryName ?: item.displayName, ignoreCase = true)
                        }?.colorHex
                    } else null
                    val accentColor = subColorHex?.let { parseHexColor(it) } ?: LXPrimaryGreen

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (itemSelected) accentColor.copy(alpha = 0.12f) else LXSurfaceBlack.copy(alpha = 0.6f))
                            .border(
                                width = 1.dp,
                                color = if (itemSelected) accentColor.copy(alpha = 0.45f) else LXBorder.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable(enabled = isEnabled) { onToggleItem(item.key) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Checkbox(
                                checked = itemSelected,
                                onCheckedChange = { onToggleItem(item.key) },
                                enabled = isEnabled,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = LXPrimaryGreen,
                                    checkmarkColor = LXBackgroundBlack,
                                    uncheckedColor = LXTextSecondary
                                )
                            )

                            Spacer(modifier = Modifier.width(6.dp))

                            if (item.isSubCategory) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (item.isSubCategory) item.displayName else "No Subcategory",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = if (item.isSubCategory) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (item.isSubCategory) LXTextPrimary else LXTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Text(
                            text = "${item.count} ${if (item.count == 1) "item" else "items"}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = LXTextSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsMainMenu(
    state: SettingsUiState,
    jikanSyncState: JikanSyncProgress,
    tmdbSyncState: TmdbSyncProgress,
    bookSyncState: BookSyncProgress,
    gameSyncState: GameSyncProgress,
    musicSyncState: MusicSyncProgress,
    softwareSyncState: SoftwareSyncProgress = SoftwareSyncProgress(),
    tachiyomiResolveState: TachiyomiResolveProgress,
    malSyncState: MalSyncProgress,
    selectedSubMenu: SettingsSubMenu?,
    onSelectSubMenu: (SettingsSubMenu) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section: Sync & External Services
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Sync & External Services")

            // 1. External Tracking (MyAnimeList live sync)
            val malBadgeState = SyncJobReadiness.malBadge(
                isRunning = malSyncState.isRunning,
                isConfigured = state.isMalConfigured,
                isConnected = state.isMalConnected
            )
            val malBadge = malBadgeState.label
            val malSub = SyncJobReadiness.formatMalMenuSubtitle(
                isConnected = state.isMalConnected,
                username = state.malUsername,
                isAutoPushEnabled = state.isMalAutoSyncEnabled
            )
            SettingsMenuItem(
                icon = Icons.AutoMirrored.Filled.OpenInNew,
                iconBackgroundColor = LXPrimaryGreen.copy(alpha = 0.15f),
                iconTintColor = LXPrimaryGreen,
                title = "External Tracking",
                subtitle = malSub,
                badgeText = malBadge,
                badgeColor = if (malSyncState.isRunning || state.isMalConnected) LXPrimaryGreen else LXTextSecondary,
                isSelected = selectedSubMenu == SettingsSubMenu.EXTERNAL_TRACKING,
                onClick = { onSelectSubMenu(SettingsSubMenu.EXTERNAL_TRACKING) }
            )

            // 2. External Sync Jobs (Jikan, TMDB, Books, Games, Music, Resolve IDs & MAL pull)
            val syncSummary = SyncJobReadiness.mainMenuSummary(
                isJikanRunning = jikanSyncState.isRunning,
                isTmdbRunning = tmdbSyncState.isRunning,
                isBookRunning = bookSyncState.isRunning,
                isGameRunning = gameSyncState.isRunning,
                isMusicRunning = musicSyncState.isRunning,
                isResolveIdsRunning = tachiyomiResolveState.isRunning,
                isMalPullRunning = malSyncState.isRunning,
                isSoftwareRunning = softwareSyncState.isRunning
            )
            SettingsMenuItem(
                icon = Icons.Default.Sync,
                iconBackgroundColor = LXInfoBlue.copy(alpha = 0.15f),
                iconTintColor = LXInfoBlue,
                title = "External Sync Jobs",
                subtitle = "Automated metadata, poster & episode sync with online databases",
                badgeText = syncSummary.badgeText,
                badgeColor = if (syncSummary.isActive) LXPrimaryGreen else LXInfoBlue,
                isSelected = selectedSubMenu == SettingsSubMenu.SYNC_JOBS,
                onClick = { onSelectSubMenu(SettingsSubMenu.SYNC_JOBS) }
            )
        }

        // Section: Personalization & Themes
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Personalization & Appearance")
            val activePreset = com.lx.tracklist.ui.theme.ThemeManager.currentPreset
            val activeCustom = com.lx.tracklist.ui.theme.ThemeManager.currentCustomTheme
            val hasCustomBg = com.lx.tracklist.ui.theme.ThemeManager.customBackgroundUri != null
            val themeBadge = resolveThemeSummaryBadge(
                hasCustomBg = hasCustomBg,
                isCustomTheme = activeCustom != null
            )
            val subtitleText = when {
                activeCustom != null -> "${activeCustom.name} • Custom User Theme${if (activeCustom.backgroundUri != null) " with wallpaper" else ""}"
                hasCustomBg -> "${activePreset.displayName} • Custom Wallpaper active"
                else -> "${activePreset.displayName} • ${activePreset.description}"
            }
            SettingsMenuItem(
                icon = Icons.Default.Palette,
                iconBackgroundColor = LXPrimaryGreen.copy(alpha = 0.15f),
                iconTintColor = LXPrimaryGreen,
                title = "Themes & Styling",
                subtitle = subtitleText,
                badgeText = themeBadge,
                badgeColor = LXPrimaryGreen,
                isSelected = selectedSubMenu == SettingsSubMenu.THEMES,
                onClick = { onSelectSubMenu(SettingsSubMenu.THEMES) }
            )
        }

        // Section: Content & Organization
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Content & Organization")
            SettingsMenuItem(
                icon = Icons.Default.Bookmark,
                iconBackgroundColor = LXPrimaryGreen.copy(alpha = 0.15f),
                iconTintColor = LXPrimaryGreen,
                title = "Custom Categories",
                subtitle = if (state.customCategories.isEmpty()) "No custom categories created"
                else "${state.customCategories.size} custom categories created",
                badgeText = if (state.customCategories.isNotEmpty()) "${state.customCategories.size}" else null,
                badgeColor = LXPrimaryGreen,
                isSelected = selectedSubMenu == SettingsSubMenu.CATEGORIES,
                onClick = { onSelectSubMenu(SettingsSubMenu.CATEGORIES) }
            )
            SettingsMenuItem(
                icon = Icons.Default.SwapVert,
                iconBackgroundColor = LXPrimaryGreen.copy(alpha = 0.15f),
                iconTintColor = LXPrimaryGreen,
                title = "Profile Order",
                subtitle = profileOrderSubtitle(state.allUsers),
                isSelected = selectedSubMenu == SettingsSubMenu.PROFILE_ORDER,
                onClick = { onSelectSubMenu(SettingsSubMenu.PROFILE_ORDER) }
            )
        }

        // Section: Data & Storage
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Data & Storage")
            SettingsMenuItem(
                icon = Icons.Default.Folder,
                iconBackgroundColor = com.lx.tracklist.ui.theme.LXInfoBlue.copy(alpha = 0.15f),
                iconTintColor = com.lx.tracklist.ui.theme.LXInfoBlue,
                title = "Backup & Restore",
                subtitle = if (state.hasStoragePermission) "Connected • ${state.inputFiles.size} input files • ${state.coverCacheSizeFormatted} covers"
                else "Storage access required • ${state.coverCacheSizeFormatted} covers",
                badgeText = if (state.hasStoragePermission) "READY" else "ACCESS NEEDED",
                badgeColor = if (state.hasStoragePermission) LXPrimaryGreen else LXScoreGold,
                isSelected = selectedSubMenu == SettingsSubMenu.STORAGE,
                onClick = { onSelectSubMenu(SettingsSubMenu.STORAGE) }
            )
            SettingsMenuItem(
                icon = Icons.Default.Sync,
                iconBackgroundColor = LXScoreGold.copy(alpha = 0.15f),
                iconTintColor = LXScoreGold,
                title = "Conflict Resolution",
                subtitle = when (state.selectedConflictStrategy) {
                    ConflictStrategy.SKIP -> "Skip: Keep existing entries"
                    ConflictStrategy.OVERWRITE -> "Overwrite: Replace with imported"
                    ConflictStrategy.MERGE -> "Merge: Smartly merge entries"
                },
                badgeText = state.selectedConflictStrategy.name,
                badgeColor = LXScoreGold,
                isSelected = selectedSubMenu == SettingsSubMenu.CONFLICTS,
                onClick = { onSelectSubMenu(SettingsSubMenu.CONFLICTS) }
            )
            SettingsMenuItem(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                iconBackgroundColor = LXPrimaryGreen.copy(alpha = 0.15f),
                iconTintColor = LXPrimaryGreen,
                title = "Export Guides & Help",
                subtitle = "How to export from MyAnimeList, AniList & Tachiyomi",
                badgeText = "GUIDES",
                badgeColor = LXPrimaryGreen,
                isSelected = selectedSubMenu == SettingsSubMenu.EXPORT_GUIDES,
                onClick = { onSelectSubMenu(SettingsSubMenu.EXPORT_GUIDES) }
            )
        }

        // Section: Preferences
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("Preferences")

            val targetUser = state.activeUser
            val defaultCatName = targetUser.defaultCustomCategory ?: (targetUser.defaultMediaType ?: MediaType.ANIME).displayName
            val defaultTabName = targetUser.defaultSubCategory ?: (targetUser.defaultStatus?.getDisplayLabel(targetUser.defaultMediaType ?: MediaType.ANIME) ?: "All")

            SettingsMenuItem(
                icon = Icons.Default.RocketLaunch,
                iconBackgroundColor = com.lx.tracklist.ui.theme.LXWarningAmber.copy(alpha = 0.15f),
                iconTintColor = com.lx.tracklist.ui.theme.LXWarningAmber,
                title = "Default Startup View",
                subtitle = "${targetUser.name}: $defaultCatName • $defaultTabName",
                badgeText = "PER PROFILE",
                badgeColor = com.lx.tracklist.ui.theme.LXWarningAmber,
                isSelected = selectedSubMenu == SettingsSubMenu.STARTUP_VIEW,
                onClick = { onSelectSubMenu(SettingsSubMenu.STARTUP_VIEW) }
            )

            SettingsMenuItem(
                icon = Icons.Default.TouchApp,
                iconBackgroundColor = com.lx.tracklist.ui.theme.LXAccent.copy(alpha = 0.15f),
                iconTintColor = com.lx.tracklist.ui.theme.LXAccent,
                title = "Gestures & Navigation",
                subtitle = if (state.isSwipeToSwitchTabsEnabled) "Swipe between tabs enabled"
                else "Swipe between tabs disabled",
                badgeText = if (state.isSwipeToSwitchTabsEnabled) "ON" else "OFF",
                badgeColor = if (state.isSwipeToSwitchTabsEnabled) LXPrimaryGreen else LXTextSecondary,
                isSelected = selectedSubMenu == SettingsSubMenu.PREFERENCES,
                onClick = { onSelectSubMenu(SettingsSubMenu.PREFERENCES) }
            )

            SettingsMenuItem(
                icon = Icons.Default.Lock,
                iconBackgroundColor = LXPrimaryGreen.copy(alpha = 0.15f),
                iconTintColor = LXPrimaryGreen,
                title = "Security & Passkey",
                subtitle = if (state.activeUser.passKey != null) "Passkey protection active for \"${state.activeUser.name}\""
                else "Lock this profile with a 4-digit passkey",
                badgeText = if (state.activeUser.passKey != null) "PROTECTED" else "OFF",
                badgeColor = if (state.activeUser.passKey != null) LXPrimaryGreen else LXTextSecondary,
                isSelected = selectedSubMenu == SettingsSubMenu.SECURITY,
                onClick = { onSelectSubMenu(SettingsSubMenu.SECURITY) }
            )
        }

        // Section: System & About
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsSectionHeader("System & About")
            val isUpdateAvailable = state.updateStatus is AppUpdateStatus.UpdateAvailable
            val updateVersion = (state.updateStatus as? AppUpdateStatus.UpdateAvailable)?.updateInfo?.latestVersion
            SettingsMenuItem(
                icon = Icons.Default.Info,
                iconBackgroundColor = if (isUpdateAvailable) LXPrimaryGreen.copy(alpha = 0.15f) else com.lx.tracklist.ui.theme.LXInfoBlue.copy(alpha = 0.15f),
                iconTintColor = if (isUpdateAvailable) LXPrimaryGreen else com.lx.tracklist.ui.theme.LXInfoBlue,
                title = "About LX Track List",
                subtitle = if (isUpdateAvailable && updateVersion != null)
                    "Update available ($updateVersion) • Tap to view"
                else
                    "Version ${com.lx.tracklist.BuildConfig.VERSION_NAME} • Device & storage details",
                badgeText = if (isUpdateAvailable) "UPDATE" else "v${com.lx.tracklist.BuildConfig.VERSION_NAME}",
                badgeColor = if (isUpdateAvailable) LXPrimaryGreen else com.lx.tracklist.ui.theme.LXInfoBlue,
                isSelected = selectedSubMenu == SettingsSubMenu.ABOUT,
                onClick = { onSelectSubMenu(SettingsSubMenu.ABOUT) }
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        ),
        color = LXPrimaryGreen,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp)
    )
}

@Composable
private fun SettingsMenuItem(
    icon: ImageVector,
    iconBackgroundColor: Color,
    iconTintColor: Color,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    badgeColor: Color = LXPrimaryGreen,
    isSelected: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) LXPrimaryGreen.copy(alpha = 0.12f) else LXSurfaceBlack)
            .border(
                width = 1.dp,
                color = if (isSelected) LXPrimaryGreen else LXBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBackgroundColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTintColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LXTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = LXTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (badgeText != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeColor.copy(alpha = 0.15f))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = badgeText,
                        color = badgeColor,
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = 12.sp,
                            letterSpacing = 0.3.sp
                        )
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                tint = if (isSelected) LXPrimaryGreen else LXTextSecondary.copy(alpha = 0.6f),
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
private fun StatusMessageBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = LXSurfaceElevated,
        shape = RoundedCornerShape(10.dp),
        shadowElevation = 6.dp
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isError) LXErrorRed.copy(alpha = 0.15f) else LXPrimaryGreen.copy(alpha = 0.15f)
            ),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (isError) LXErrorRed else LXPrimaryGreen
            ),
            shape = lxCardShape()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = if (isError) LXErrorRed else LXPrimaryGreen
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = message,
                        color = LXTextPrimary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss",
                        tint = LXTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

private fun defaultTrackingUnitForBaseType(
    mediaType: MediaType,
    currentUnit: TrackingUnit
): TrackingUnit {
    return when {
        mediaType.isReadType -> TrackingUnit.sanitizeForMediaType(currentUnit, mediaType)
        mediaType == MediaType.SOFTWARE -> TrackingUnit.CUSTOM
        mediaType == MediaType.GAME || mediaType == MediaType.MUSIC -> TrackingUnit.PERCENTAGE
        else -> TrackingUnit.CHAPTERS
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomCategoryConfigFields(
    selectedMediaType: MediaType,
    onMediaTypeSelected: (MediaType) -> Unit,
    selectedTrackingUnit: TrackingUnit,
    onTrackingUnitSelected: (TrackingUnit) -> Unit,
    selectedColorHex: String,
    onColorHexSelected: (String) -> Unit,
    colorOptions: List<String>
) {
    Text("Base Category Type", style = MaterialTheme.typography.labelMedium, color = LXTextSecondary)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        MediaType.entries.forEach { type ->
            val isSelected = selectedMediaType == type
            Surface(
                onClick = { onMediaTypeSelected(type) },
                shape = RoundedCornerShape(8.dp),
                color = if (isSelected) LXPrimaryGreen else LXSurfaceElevated,
                border = BorderStroke(1.dp, if (isSelected) LXPrimaryGreen else LXBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = getCategoryIcon(type),
                        contentDescription = null,
                        tint = if (isSelected) LXBackgroundBlack else LXTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = type.displayName,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) LXBackgroundBlack else LXTextPrimary
                    )
                }
            }
        }
    }

    if (selectedMediaType.isReadType) {
        Text("Reading Tracking Unit", style = MaterialTheme.typography.labelMedium, color = LXTextSecondary)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TrackingUnit.READING_UNITS.chunked(2).forEach { rowUnits ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowUnits.forEach { unit ->
                        val isSelected = selectedTrackingUnit == unit
                        Surface(
                            onClick = { onTrackingUnitSelected(unit) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) LXPrimaryGreen else LXSurfaceElevated,
                            border = BorderStroke(1.dp, if (isSelected) LXPrimaryGreen else LXBorder)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = unit.displayName,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) LXBackgroundBlack else LXTextPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    Text("Badge Color", style = MaterialTheme.typography.labelMedium, color = LXTextSecondary)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        colorOptions.forEach { hex ->
            val color = parseHexColor(hex)
            val isChosen = selectedColorHex.equals(hex, ignoreCase = true)
            ColorSwatch(color = color, selected = isChosen, onClick = { onColorHexSelected(hex) })
        }
    }
}

@Composable
private fun CustomCategoriesContent(
    customCategories: List<CustomCategory>,
    onAddCategoryClick: () -> Unit,
    onEditCategoryClick: (CustomCategory) -> Unit = {},
    onDeleteCategoryClick: (CustomCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.Bookmark, contentDescription = null, tint = LXPrimaryGreen)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Custom Categories (${customCategories.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                    }

                    Button(
                        onClick = onAddCategoryClick,
                        modifier = Modifier.height(32.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LXPrimaryGreen.copy(alpha = 0.15f),
                            contentColor = LXPrimaryGreen
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Add",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                    }
                }

                Text(
                    text = "Add personalized categories outside default ones (e.g. Donghua, Web Novels, Documentaries, Soundtracks) and track them with their own base type and units.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )

                if (customCategories.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(LXSurfaceElevated)
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bookmark,
                                contentDescription = null,
                                tint = LXTextSecondary.copy(alpha = 0.5f),
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "No custom categories created yet.",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LXTextPrimary
                            )
                            Text(
                                text = "Create custom categories to organize and track media with custom units.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LXTextSecondary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(
                                onClick = onAddCategoryClick,
                                modifier = Modifier.height(36.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LXPrimaryGreen.copy(alpha = 0.15f),
                                    contentColor = LXPrimaryGreen
                                ),
                                border = androidx.compose.foundation.BorderStroke(1.dp, LXPrimaryGreen.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Category", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        customCategories.forEach { cat ->
                            val catColor = parseHexColor(cat.colorHex)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(LXSurfaceElevated)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(catColor.copy(alpha = 0.2f))
                                            .border(1.dp, catColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = getCategoryIcon(cat.effectiveMediaType()),
                                            contentDescription = null,
                                            tint = catColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Column {
                                        Text(
                                            text = cat.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = LXTextPrimary
                                        )
                                        Text(
                                            text = cat.summarySubtitle(),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = LXTextSecondary
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { onEditCategoryClick(cat) }) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit Category",
                                            tint = LXTextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onDeleteCategoryClick(cat) }) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete Category",
                                            tint = LXTextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun BackupStorageContent(
    state: SettingsUiState,
    onCheckStorageStatus: () -> Unit,
    onRequestStoragePermission: () -> Unit,
    onExportToHomeOutput: () -> Unit,
    onImportAllLocalFiles: () -> Unit,
    onImportLocalFile: (StorageFileInfo) -> Unit,
    onPickFile: () -> Unit,
    onSaveAs: () -> Unit,
    onSetTachiyomiImportAsFavorites: (Boolean) -> Unit,
    onReindexCovers: () -> Unit,
    onClearCoverCache: () -> Unit,
    onClearUnlinkedCoverCache: () -> Unit,
    onChangeStoragePath: (String?) -> Unit,
    onSetAutoBackupEnabled: (Boolean) -> Unit,
    onSetAutoBackupInterval: (AutoBackupInterval) -> Unit,
    onSetAutoBackupMaxCount: (Int) -> Unit,
    onChangeAutoBackupFolder: (String?) -> Unit,
    onNavigateToExportGuides: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showReindexConfirmDialog by remember { mutableStateOf(false) }
    var showClearCacheConfirmDialog by remember { mutableStateOf(false) }
    var showChangeStorageDialog by remember { mutableStateOf(false) }
    var showAutoBackupFolderDialog by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Dedicated Home Folder Storage Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = LXPrimaryGreen)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Home Storage Folder",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (state.hasStoragePermission) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(LXPrimaryGreen.copy(alpha = 0.15f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "CONNECTED",
                                color = LXPrimaryGreen,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(LXSurfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Root: ",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = LXPrimaryGreen
                            )
                            Text(
                                text = state.homeFolderPath.ifBlank { "/storage/emulated/0/LXTrackList" },
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = LXTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { showChangeStorageDialog = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Change Storage Location",
                                tint = LXPrimaryGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                if (!state.hasStoragePermission) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = LXSurfaceElevated),
                        shape = lxCardShape()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Security, contentDescription = null, tint = LXScoreGold, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Storage Access Required", color = LXScoreGold, style = MaterialTheme.typography.titleSmall)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Grant access so LX Track List can read from the input folder and export directly to output.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LXTextSecondary
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onRequestStoragePermission,
                                colors = ButtonDefaults.buttonColors(containerColor = LXScoreGold, contentColor = LXBackgroundBlack),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text("Grant Storage Access", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    // Direct Export Button
                    Button(
                        onClick = onExportToHomeOutput,
                        enabled = !state.isExporting && !state.isPreparingExport,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 44.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LXPrimaryGreen, contentColor = LXBackgroundBlack),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        if (state.isExporting) {
                            CircularProgressIndicator(color = LXBackgroundBlack, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Exporting to output folder...", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                        } else {
                            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Export to Output Folder",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    HorizontalDivider(color = LXBorder, thickness = 1.dp)

                    // Files in input folder
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Files in /input folder (${state.inputFiles.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary,
                            modifier = Modifier.weight(1f)
                        )

                        if (state.inputFiles.isNotEmpty()) {
                            TextButton(
                                onClick = onImportAllLocalFiles,
                                enabled = !state.isImporting && !state.isPreparingImport
                            ) {
                                Text("Import All", color = LXPrimaryGreen, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    if (state.inputFiles.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(LXSurfaceElevated)
                                .padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No files found in ${state.homeFolderPath}/input\nCopy your MAL XML/GZ, Tachiyomi (.tachibk), CSV, or JSON files there to import instantly.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LXTextSecondary,
                                lineHeight = 18.sp
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.inputFiles.forEach { fileInfo ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(LXSurfaceElevated)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = fileInfo.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = LXTextPrimary
                                        )
                                        Text(
                                            text = "${fileInfo.fileType} • ${fileInfo.sizeFormatted} • ${fileInfo.lastModifiedFormatted}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = LXTextSecondary
                                        )
                                    }

                                    Button(
                                        onClick = { onImportLocalFile(fileInfo) },
                                        enabled = !state.isImporting && !state.isPreparingImport,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = LXPrimaryGreen.copy(alpha = 0.2f),
                                            contentColor = LXPrimaryGreen
                                        ),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Text("Import", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AutoBackupCard(
            state = state,
            onSetEnabled = onSetAutoBackupEnabled,
            onSetInterval = onSetAutoBackupInterval,
            onSetMaxCount = onSetAutoBackupMaxCount,
            onEditFolder = { showAutoBackupFolderDialog = true }
        )

        // Help on Exporting from Sources Banner
        if (onNavigateToExportGuides != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onNavigateToExportGuides() },
                colors = CardDefaults.cardColors(containerColor = LXPrimaryGreen.copy(alpha = 0.08f)),
                border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXPrimaryGreen.copy(alpha = 0.35f)),
                shape = lxCardShape()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(LXPrimaryGreen.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = null,
                            tint = LXPrimaryGreen,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "How to Export from Other Apps",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = LXPrimaryGreen
                        )
                        Text(
                            text = "Guides for MyAnimeList, AniList, Tachiyomi & CSV.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LXTextSecondary
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                        contentDescription = "View Guides",
                        tint = LXPrimaryGreen,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Standard File Picker Options
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Manual File Import & Export",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )

                Text(
                    text = "Select backup files anywhere on your device or cloud storage to import or export.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onPickFile,
                        enabled = !state.isImporting && !state.isPreparingImport,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 44.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LXTextPrimary),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LXBorder),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = ImportGuideCopy.PICK_FILE_BUTTON_LABEL,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onSaveAs,
                        enabled = !state.isExporting && !state.isPreparingExport,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 44.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LXTextPrimary),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LXBorder),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Export File\u2026",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Tachiyomi Import Options
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.FavoriteBorder,
                        contentDescription = null,
                        tint = LXPrimaryGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Tachiyomi Import Options",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                }

                Text(
                    text = "Tachiyomi and Mihon mark all library items as favorites by default. Choose how you want them imported into LX Track List.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(LXSurfaceElevated)
                        .clickable { onSetTachiyomiImportAsFavorites(!state.isTachiyomiImportAsFavorites) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Import as Favorites by Default",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = LXTextPrimary
                        )
                        Text(
                            text = if (state.isTachiyomiImportAsFavorites)
                                "Tachiyomi entries will be starred as favorites"
                            else
                                "Tachiyomi entries will be imported as normal library items",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.isTachiyomiImportAsFavorites) LXPrimaryGreen else LXTextSecondary
                        )
                    }

                    Switch(
                        checked = state.isTachiyomiImportAsFavorites,
                        onCheckedChange = onSetTachiyomiImportAsFavorites,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = LXBackgroundBlack,
                            checkedTrackColor = LXPrimaryGreen,
                            uncheckedThumbColor = LXTextSecondary,
                            uncheckedTrackColor = LXSurfaceElevated
                        )
                    )
                }
            }
        }

        // Cover Image Cache & Offline Storage Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Image,
                        contentDescription = null,
                        tint = LXPrimaryGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Cover Image Cache",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                }

                Text(
                    text = "Images with working URLs are stored in persistent local cache so they remain available offline and won't be cleared by the OS. Use 'Reindex Images' to refresh the cache and re-download fresh covers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )

                // Cache Stats Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(LXSurfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Local Cache Size",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LXTextSecondary
                        )
                        Text(
                            text = state.coverCacheSizeFormatted,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXPrimaryGreen
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Cached Covers",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LXTextSecondary
                        )
                        Text(
                            text = "${state.coverCacheCount} files",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                    }
                }

                if (state.isReindexingCovers) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.reindexStatusText ?: "Reindexing covers...",
                                style = MaterialTheme.typography.bodySmall,
                                color = LXPrimaryGreen,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${(state.reindexProgress * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = LXTextSecondary
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(LXSurfaceElevated)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(state.reindexProgress.coerceIn(0f, 1f))
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(LXPrimaryGreen)
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { showReindexConfirmDialog = true },
                            enabled = !state.isReindexingCovers && !state.isImporting && !state.isExporting,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LXPrimaryGreen,
                                contentColor = LXBackgroundBlack
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Reindex Images",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { showClearCacheConfirmDialog = true },
                            enabled = !state.isReindexingCovers && !state.isClearingCoverCache && state.coverCacheCount > 0,
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = LXErrorRed),
                            border = androidx.compose.foundation.BorderStroke(1.dp, LXErrorRed.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = LXErrorRed)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clear", color = LXErrorRed, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                        }
                    }
                }
            }
        }

        var showClearEntireCacheConfirmDialog by remember { mutableStateOf(false) }

        if (showReindexConfirmDialog) {
            LXConfirmDialog(
                title = "Reindex Cover Images?",
                message = "This will clear your local cover image cache and re-download fresh images for all entries with valid URLs.\n\nEntries whose URLs are broken or unreachable will simply remain uncached until re-checked.",
                confirmText = "Reindex Now",
                onConfirm = {
                    showReindexConfirmDialog = false
                    onReindexCovers()
                },
                onDismiss = { showReindexConfirmDialog = false }
            )
        }

        if (showClearCacheConfirmDialog) {
            val colors = LocalLXColors.current
            LXDialog(
                onDismissRequest = { showClearCacheConfirmDialog = false },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = colors.error)
                        Text("Clear Cover Cache?", color = LXTextPrimary, fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "Choose which cached cover images you want to clear from local storage:",
                            color = LXTextSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )

                        // Option 1: Clear Unlinked Only (Recommended)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showClearCacheConfirmDialog = false
                                    onClearUnlinkedCoverCache()
                                },
                            shape = lxCardShape(),
                            colors = CardDefaults.cardColors(containerColor = LXSurfaceElevated),
                            border = BorderStroke(lxCardBorderWidth(), LXPrimaryGreen.copy(alpha = 0.6f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(LXPrimaryGreen.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = null,
                                            tint = LXPrimaryGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = "Clear Unlinked Only",
                                        color = LXPrimaryGreen,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(color = LXPrimaryGreen, fontWeight = FontWeight.SemiBold)) {
                                            append("Recommended: ")
                                        }
                                        append("Preserves all covers of actively tracked entries in your library. Only removes unlinked search thumbnails and orphan files.")
                                    },
                                    color = LXTextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        // Option 2: Clear Entire Cache
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showClearCacheConfirmDialog = false
                                    showClearEntireCacheConfirmDialog = true
                                },
                            shape = lxCardShape(),
                            colors = CardDefaults.cardColors(containerColor = LXSurfaceElevated),
                            border = BorderStroke(lxCardBorderWidth(), LXBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(LXErrorRed.copy(alpha = 0.12f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = null,
                                            tint = LXErrorRed,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = "Clear Entire Image Cache",
                                        color = LXErrorRed,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                Text(
                                    text = "Deletes all cached images. Actively tracked covers will re-download when viewed online.",
                                    color = LXTextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showClearCacheConfirmDialog = false }) {
                        Text("Cancel", color = LXTextSecondary)
                    }
                }
            )
        }

        if (showClearEntireCacheConfirmDialog) {
            val fileWord = if (state.coverCacheCount == 1) "file" else "files"
            LXConfirmDialog(
                title = "Clear Entire Image Cache?",
                message = "Deletes ${state.coverCacheSizeFormatted} (${state.coverCacheCount} $fileWord) of cached covers. Actively tracked covers will re-download when viewed online.",
                confirmText = "Clear Cache",
                destructive = true,
                onConfirm = {
                    showClearEntireCacheConfirmDialog = false
                    onClearCoverCache()
                },
                onDismiss = { showClearEntireCacheConfirmDialog = false }
            )
        }

        if (showChangeStorageDialog) {
            ChangeStorageLocationDialog(
                currentPath = state.homeFolderPath.ifBlank { StorageHelper.getDefaultBaseDir().absolutePath },
                onDismiss = { showChangeStorageDialog = false },
                onConfirm = { newPath ->
                    onChangeStoragePath(newPath)
                    showChangeStorageDialog = false
                }
            )
        }

        if (showAutoBackupFolderDialog) {
            val defaultFolder = state.defaultAutoBackupFolderPath
            ChangeStorageLocationDialog(
                currentPath = state.autoBackupFolderPath,
                defaultPath = defaultFolder,
                title = "Auto Backup Folder",
                description = "Choose where automatic backups are saved. Defaults to $defaultFolder (inside the Root Storage Folder).",
                fieldLabel = "Auto Backup Folder Path",
                onDismiss = { showAutoBackupFolderDialog = false },
                onConfirm = { newPath ->
                    onChangeAutoBackupFolder(newPath)
                    showAutoBackupFolderDialog = false
                }
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun ExternalTrackingContent(
    activeProfileName: String,
    activeProfileAvatarColorHex: String,
    malSyncState: com.lx.tracklist.data.remote.mal.MalSyncProgress,
    isMalConnected: Boolean,
    isMalConnecting: Boolean = false,
    malUsername: String?,
    malPictureUrl: String?,
    isMalAutoSyncEnabled: Boolean,
    malLastSyncFormatted: String?,
    isMalConfigured: Boolean,
    onStartMalAuth: () -> Unit,
    onDisconnectMal: () -> Unit,
    onSetMalAutoSync: (Boolean) -> Unit,
    onStartMalPull: () -> Unit,
    onCancelMalPull: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Active Profile Isolation Scope Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceElevated),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            try {
                                Color(android.graphics.Color.parseColor(activeProfileAvatarColorHex))
                            } catch (_: Exception) {
                                LXPrimaryGreen
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = activeProfileName.take(1).uppercase(java.util.Locale.getDefault()),
                        color = LXBackgroundBlack,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = activeProfileName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(LXPrimaryGreen.copy(alpha = 0.15f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "ACTIVE PROFILE",
                                color = LXPrimaryGreen,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                    Text(
                        text = "External tracking is strictly isolated to this profile. Each profile can connect a different MAL account.",
                        style = MaterialTheme.typography.labelMedium,
                        color = LXTextSecondary
                    )
                }
            }
        }

        // Overview Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = LXPrimaryGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "External Tracking Services",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                }
                Text(
                    text = "Connect third-party tracking services to automatically synchronize your viewing & reading progression across online platforms in real-time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )
            }
        }

        // MyAnimeList Live Account Sync Card
        val colors = LocalLXColors.current
        SyncJobCard(
            title = SyncJob.MAL_ACCOUNT.displayName,
            description = "Live 2-way sync with your personal MyAnimeList account. Episode and chapter progress is automatically pushed to your MAL profile in real-time as you track them.",
            icon = Icons.Default.Sync,
            state = SyncJobReadiness.malUiState(
                progress = malSyncState,
                isConfigured = isMalConfigured,
                isConnected = isMalConnected
            ),
            primaryActions = when {
                !isMalConfigured -> emptyList()
                !isMalConnected -> listOf(
                    SyncJobAction(
                        label = if (isMalConnecting) "Connecting..." else "Connect MAL for $activeProfileName",
                        onClick = onStartMalAuth,
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        enabled = !isMalConnecting,
                        isLoading = isMalConnecting
                    )
                )
                else -> listOf(
                    SyncJobAction(
                        label = "Pull from MAL",
                        onClick = onStartMalPull,
                        icon = Icons.Default.FileDownload,
                        weight = 1f
                    ),
                    SyncJobAction(
                        label = "Disconnect",
                        onClick = onDisconnectMal,
                        style = SyncJobActionStyle.DESTRUCTIVE,
                        weight = 0.75f
                    )
                )
            },
            onCancel = onCancelMalPull
        ) {
            if (isMalConfigured && !isMalConnected) {
                Text(
                    text = "Tip: To link a different MAL account, make sure you sign in to that account on myanimelist.net in your browser (or log out first).",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary.copy(alpha = 0.8f)
                )
            } else if (isMalConfigured && isMalConnected) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceElevated)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!malPictureUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = malPictureUrl,
                            contentDescription = null,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.primary.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = colors.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = malUsername?.let { "@$it" } ?: "Connected Account",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        val syncNote = SyncJobReadiness.formatMalCardSyncNote(
                            lastSyncFormatted = malLastSyncFormatted,
                            isAutoPushEnabled = isMalAutoSyncEnabled
                        )
                        Text(
                            text = "Linked to profile \"$activeProfileName\"$syncNote",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Auto-push progress updates",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Pushes +1 episode/chapter and status changes to MAL automatically",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                    }
                    Switch(
                        checked = isMalAutoSyncEnabled,
                        onCheckedChange = onSetMalAutoSync,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = if (colors.isLight) Color.White else colors.background,
                            checkedTrackColor = colors.primary,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.border
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun SyncJobsContent(
    jikanSyncState: JikanSyncProgress,
    tmdbSyncState: TmdbSyncProgress,
    bookSyncState: BookSyncProgress,
    gameSyncState: GameSyncProgress,
    musicSyncState: MusicSyncProgress,
    softwareSyncState: SoftwareSyncProgress = SoftwareSyncProgress(),
    tachiyomiResolveState: TachiyomiResolveProgress,
    refetchEntryCounts: Map<SyncJob, Int> = emptyMap(),
    dataFolderPath: String = StorageHelper.getDisplayDataFolderPath(),
    onStartJikanSync: (Boolean, Boolean) -> Unit,
    onCancelJikanSync: () -> Unit,
    onStartTmdbSync: (Boolean, Boolean) -> Unit,
    onCancelTmdbSync: () -> Unit,
    onStartBookSync: (Boolean, Boolean) -> Unit,
    onCancelBookSync: () -> Unit,
    onStartGameSync: (Boolean, Boolean) -> Unit,
    onCancelGameSync: () -> Unit,
    onStartMusicSync: (Boolean, Boolean) -> Unit,
    onCancelMusicSync: () -> Unit,
    onStartSoftwareSync: (Boolean, Boolean) -> Unit = { _, _ -> },
    onCancelSoftwareSync: () -> Unit = {},
    onStartTachiyomiResolution: () -> Unit,
    onCancelTachiyomiResolution: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Overview Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = null,
                        tint = LXPrimaryGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = SyncJobReadiness.SYNC_OVERVIEW_TITLE,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                }
                Text(
                    text = SyncJobReadiness.SYNC_OVERVIEW_DESCRIPTION,
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )
                Text(
                    text = "Each run's log is saved in ${StorageHelper.formatDisplaySyncLogsFolderPath(dataFolderPath)}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )
            }
        }

        // Background Execution & Battery Optimization Card
        val context = LocalContext.current
        var apiKeysRevision by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
        val lifecycleOwner = LocalLifecycleOwner.current
        val powerManager = remember(context) { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
        val activityManager = remember(context) { context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager }

        fun readBatteryMode(): BatteryMode {
            val ignoring = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
            } else {
                true
            }
            val restricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                activityManager?.isBackgroundRestricted == true
            } else {
                false
            }
            return SyncJobReadiness.resolveBatteryMode(ignoring, restricted)
        }

        var batteryMode by remember { mutableStateOf(readBatteryMode()) }
        val isIgnoringBatteryOptimizations = batteryMode == BatteryMode.UNRESTRICTED
        val isAnySyncActive = jikanSyncState.isRunning ||
            tmdbSyncState.isRunning ||
            bookSyncState.isRunning ||
            gameSyncState.isRunning ||
            musicSyncState.isRunning ||
            softwareSyncState.isRunning ||
            tachiyomiResolveState.isRunning

        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    batteryMode = readBatteryMode()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = BorderStroke(
                1.dp,
                when (batteryMode) {
                    BatteryMode.UNRESTRICTED -> LXBorder
                    BatteryMode.OPTIMIZED -> LXScoreGold.copy(alpha = 0.5f)
                    BatteryMode.RESTRICTED -> LXErrorRed.copy(alpha = 0.6f)
                }
            ),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val batteryAccent = when (batteryMode) {
                    BatteryMode.UNRESTRICTED -> LXPrimaryGreen
                    BatteryMode.OPTIMIZED -> LXScoreGold
                    BatteryMode.RESTRICTED -> LXErrorRed
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            tint = batteryAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Background Sync & Battery",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    LXBadge(
                        text = batteryMode.badgeLabel,
                        color = batteryAccent
                    )
                }

                Text(
                    text = SyncJobReadiness.formatBatteryCardCopy(batteryMode, isAnySyncActive),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isIgnoringBatteryOptimizations) LXTextSecondary else LXTextPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isIgnoringBatteryOptimizations && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        Button(
                            onClick = {
                                try {
                                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    try {
                                        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        context.startActivity(fallback)
                                    } catch (e2: Exception) {
                                        val appSettings = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.fromParts("package", context.packageName, null)
                                        }
                                        context.startActivity(appSettings)
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LXScoreGold,
                                contentColor = LXBackgroundBlack
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Disable Optimization",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            try {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                Toast.makeText(context, "Could not open App Settings", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isIgnoringBatteryOptimizations) LXPrimaryGreen else LXScoreGold
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isIgnoringBatteryOptimizations) LXPrimaryGreen.copy(alpha = 0.5f) else LXScoreGold.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = if (isIgnoringBatteryOptimizations || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) Modifier.fillMaxWidth() else Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "App Battery Settings",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        val colors = LocalLXColors.current
        val isTmdbReady = remember(apiKeysRevision) { TmdbConfig.isConfigured(context) }
        val isIgdbReady = remember(apiKeysRevision) { GameApiConfig.isIgdbConfigured(context) }
        val isRawgReady = remember(apiKeysRevision) { GameApiConfig.isRawgConfigured(context) }
        val isGamesReady = isIgdbReady || isRawgReady
        var pendingRefetchJob by remember { mutableStateOf<SyncJob?>(null) }
        var replaceCustomCovers by remember { mutableStateOf(false) }

        pendingRefetchJob?.let { job ->
            val targetCount = refetchEntryCounts[job] ?: 0
            LXConfirmDialog(
                title = "Re-fetch All?",
                message = "Replaces covers, descriptions and tags for $targetCount entries.",
                confirmText = "Re-fetch All",
                onConfirm = {
                    val replaceCustom = replaceCustomCovers
                    pendingRefetchJob = null
                    when (job) {
                        SyncJob.JIKAN -> onStartJikanSync(true, replaceCustom)
                        SyncJob.TMDB -> onStartTmdbSync(true, replaceCustom)
                        SyncJob.BOOKS -> onStartBookSync(true, replaceCustom)
                        SyncJob.GAMES -> onStartGameSync(true, replaceCustom)
                        SyncJob.MUSIC -> onStartMusicSync(true, replaceCustom)
                        SyncJob.SOFTWARE -> onStartSoftwareSync(true, replaceCustom)
                        else -> Unit
                    }
                },
                onDismiss = { pendingRefetchJob = null },
                extraContent = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { replaceCustomCovers = !replaceCustomCovers }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = replaceCustomCovers,
                            onCheckedChange = { replaceCustomCovers = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = colors.primary,
                                uncheckedColor = colors.textSecondary,
                                checkmarkColor = colors.onAccent
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Also replace custom covers",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            )
        }

        SyncJobCard(
            title = SyncJob.JIKAN.displayName,
            description = "Fetches official posters, runtimes, broadcast dates, total episodes/chapters, alternate titles, tags, and synopses from MyAnimeList, AniList, MangaDex, and Kitsu.",
            icon = Icons.Default.LiveTv,
            state = SyncJobReadiness.jikanUiState(jikanSyncState),
            primaryActions = listOf(
                SyncJobAction(
                    label = "Fetch Missing",
                    onClick = { onStartJikanSync(false, false) },
                    icon = Icons.Default.Sync
                ),
                SyncJobAction(
                    label = "Re-fetch All",
                    onClick = {
                        replaceCustomCovers = false
                        pendingRefetchJob = SyncJob.JIKAN
                    },
                    icon = Icons.Default.Refresh,
                    style = SyncJobActionStyle.SECONDARY
                )
            ),
            onCancel = onCancelJikanSync
        )

        SyncJobCard(
            title = SyncJob.TMDB.displayName,
            description = "Fetches official posters, runtimes, broadcast dates, season & episode counts, tags, and ratings from The Movie Database (TMDB) for Movies, TV Shows, and TMDB-linked Anime.",
            icon = Icons.Default.Movie,
            state = SyncJobReadiness.tmdbUiState(tmdbSyncState, isTmdbConfigured = isTmdbReady),
            primaryActions = listOf(
                SyncJobAction(
                    label = "Fetch Missing",
                    onClick = { onStartTmdbSync(false, false) },
                    icon = Icons.Default.Sync,
                    enabled = isTmdbReady
                ),
                SyncJobAction(
                    label = "Re-fetch All",
                    onClick = {
                        replaceCustomCovers = false
                        pendingRefetchJob = SyncJob.TMDB
                    },
                    icon = Icons.Default.Refresh,
                    enabled = isTmdbReady,
                    style = SyncJobActionStyle.SECONDARY
                )
            ),
            onCancel = onCancelTmdbSync
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceElevated)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_tmdb_logo),
                    contentDescription = "TMDB",
                    modifier = Modifier.height(18.dp).width(26.dp)
                )
                Text(
                    text = TmdbConfig.ATTRIBUTION_TEXT,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary.copy(alpha = 0.8f)
                )
            }
        }

        SyncJobCard(
            title = SyncJob.BOOKS.displayName,
            description = "Fetches official covers, author & publisher details, page & volume counts, publication dates, categories/tags, and descriptions from Google Books and Open Library (plus Light Novels via AniList/MAL).",
            icon = Icons.AutoMirrored.Filled.MenuBook,
            state = SyncJobReadiness.bookUiState(bookSyncState),
            primaryActions = listOf(
                SyncJobAction(
                    label = "Fetch Missing",
                    onClick = { onStartBookSync(false, false) },
                    icon = Icons.Default.Sync
                ),
                SyncJobAction(
                    label = "Re-fetch All",
                    onClick = {
                        replaceCustomCovers = false
                        pendingRefetchJob = SyncJob.BOOKS
                    },
                    icon = Icons.Default.Refresh,
                    style = SyncJobActionStyle.SECONDARY
                )
            ),
            onCancel = onCancelBookSync
        )

        SyncJobCard(
            title = SyncJob.GAMES.displayName,
            description = "Fetches official covers, platforms, completion times, release dates, genres, and ratings for Games from IGDB and RAWG.",
            icon = Icons.Default.SportsEsports,
            state = SyncJobReadiness.gameUiState(
                progress = gameSyncState,
                isIgdbConfigured = isIgdbReady,
                isRawgConfigured = isRawgReady
            ),
            primaryActions = listOf(
                SyncJobAction(
                    label = "Fetch Missing",
                    onClick = { onStartGameSync(false, false) },
                    icon = Icons.Default.Sync,
                    enabled = isGamesReady
                ),
                SyncJobAction(
                    label = "Re-fetch All",
                    onClick = {
                        replaceCustomCovers = false
                        pendingRefetchJob = SyncJob.GAMES
                    },
                    icon = Icons.Default.Refresh,
                    enabled = isGamesReady,
                    style = SyncJobActionStyle.SECONDARY
                )
            ),
            onCancel = onCancelGameSync
        ) {
            GameAttributionBanner(containerColor = colors.surfaceElevated)
        }

        SyncJobCard(
            title = SyncJob.MUSIC.displayName,
            description = "Fetches official album artwork, artist attribution, album names, track numbers, durations, release dates, genres, and related album tracks for Music from Apple Music / iTunes, MusicBrainz, and Cover Art Archive.",
            icon = Icons.Default.MusicNote,
            state = SyncJobReadiness.musicUiState(musicSyncState),
            primaryActions = listOf(
                SyncJobAction(
                    label = "Fetch Missing",
                    onClick = { onStartMusicSync(false, false) },
                    icon = Icons.Default.Sync
                ),
                SyncJobAction(
                    label = "Re-fetch All",
                    onClick = {
                        replaceCustomCovers = false
                        pendingRefetchJob = SyncJob.MUSIC
                    },
                    icon = Icons.Default.Refresh,
                    style = SyncJobActionStyle.SECONDARY
                )
            ),
            onCancel = onCancelMusicSync
        )

        SyncJobCard(
            title = SyncJob.SOFTWARE.displayName,
            description = "Fetches app icons, developers, descriptions, platforms, licenses, release dates and links for Software from Wikidata, Wikipedia, Flathub and the App Store.",
            icon = getCategoryIcon(MediaType.SOFTWARE),
            state = SyncJobReadiness.softwareUiState(softwareSyncState),
            primaryActions = listOf(
                SyncJobAction(
                    label = "Fetch Missing",
                    onClick = { onStartSoftwareSync(false, false) },
                    icon = Icons.Default.Sync
                ),
                SyncJobAction(
                    label = "Re-fetch All",
                    onClick = {
                        replaceCustomCovers = false
                        pendingRefetchJob = SyncJob.SOFTWARE
                    },
                    icon = Icons.Default.Refresh,
                    style = SyncJobActionStyle.SECONDARY
                )
            ),
            onCancel = onCancelSoftwareSync
        )

        SyncJobCard(
            title = SyncJob.RESOLVE_IDS.displayName,
            description = StorageHelper.buildResolveIdsDescription(dataFolderPath),
            icon = Icons.Default.Search,
            state = SyncJobReadiness.resolveIdsUiState(tachiyomiResolveState),
            accentColor = colors.scoreGold,
            monospaceLastRun = true,
            primaryActions = listOf(
                SyncJobAction(
                    label = "Resolve IDs",
                    onClick = onStartTachiyomiResolution,
                    icon = Icons.Default.Search
                )
            ),
            onCancel = onCancelTachiyomiResolution
        )

        SyncJobsApiKeysSection(
            onApiKeysChanged = { apiKeysRevision++ }
        )

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun ConflictResolutionContent(
    selectedStrategy: ConflictStrategy,
    onSelectStrategy: (ConflictStrategy) -> Unit,
    onMergeDuplicates: (() -> Unit)? = null,
    isScanningDuplicates: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Sync, contentDescription = null, tint = LXScoreGold)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Conflict Resolution Strategy",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                }

                Text(
                    text = "Determines how matching entries are handled for backup imports, MAL XML, Tachiyomi backups, and MyAnimeList sync:",
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )

                ConflictStrategy.entries.forEach { strategy ->
                    val isSelected = selectedStrategy == strategy
                    val desc = when (strategy) {
                        ConflictStrategy.SKIP -> "Keep existing entry, ignore imported version"
                        ConflictStrategy.OVERWRITE -> "Replace existing entry completely with imported data"
                        ConflictStrategy.MERGE -> "Fill blank metadata/custom fields, keep higher file progress (or newer file status by updatedAt), and let MyAnimeList pull update linked status, score & progress"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) LXPrimaryGreen.copy(alpha = 0.12f) else LXSurfaceElevated)
                            .border(1.dp, if (isSelected) LXPrimaryGreen else LXBorder, RoundedCornerShape(8.dp))
                            .clickable { onSelectStrategy(strategy) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) LXPrimaryGreen else LXBorder),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = LXBackgroundBlack, modifier = Modifier.size(14.dp))
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = strategy.name,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (isSelected) LXPrimaryGreen else LXTextPrimary
                                )
                                if (strategy == ConflictStrategy.MERGE) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(LXPrimaryGreen.copy(alpha = 0.2f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "RECOMMENDED",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = LXPrimaryGreen
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.labelMedium,
                                color = LXTextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Merge Existing Duplicates Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = LXScoreGold)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Merge Duplicate Entries",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                }

                Text(
                    text = "If re-importing a backup file or resolving titles created duplicate entries (e.g. original title vs translated title), scan and merge them into single entries while preserving all progress, chapters, and external database IDs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )

                Button(
                    onClick = { onMergeDuplicates?.invoke() },
                    enabled = !isScanningDuplicates,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LXScoreGold,
                        contentColor = LXBackgroundBlack
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isScanningDuplicates) "Scanning Library..." else "Scan & Merge Duplicates",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun PreferencesContent(
    isSwipeToSwitchTabsEnabled: Boolean,
    onSetSwipeToSwitchTabsEnabled: (Boolean) -> Unit,
    onNavigateToStartupView: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (onNavigateToStartupView != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToStartupView() },
                colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
                border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), com.lx.tracklist.ui.theme.LXWarningAmber.copy(alpha = 0.5f)),
                shape = lxCardShape()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(com.lx.tracklist.ui.theme.LXWarningAmber.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.RocketLaunch,
                                contentDescription = null,
                                tint = com.lx.tracklist.ui.theme.LXWarningAmber,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "Default Startup View",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = LXTextPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Configure default Category and Status or SubCategory when app boots up (per Profile)",
                                style = MaterialTheme.typography.bodySmall,
                                color = LXTextSecondary
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                        contentDescription = "Open",
                        tint = LXPrimaryGreen,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Swipe to Switch Tabs",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Swipe left or right on Home screen to switch between status and subcategory tabs",
                            style = MaterialTheme.typography.bodySmall,
                            color = LXTextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = isSwipeToSwitchTabsEnabled,
                        onCheckedChange = onSetSwipeToSwitchTabsEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = LXBackgroundBlack,
                            checkedTrackColor = LXPrimaryGreen,
                            uncheckedThumbColor = LXTextSecondary,
                            uncheckedTrackColor = LXSurfaceElevated
                        )
                    )
                }

                HorizontalDivider(color = LXBorder, thickness = 1.dp)

                Text(
                    text = "Tip: When enabled, swiping across the Home screen smoothly navigates through All, status tabs, Completed, On Hold, and custom subcategories.",
                    style = MaterialTheme.typography.labelMedium,
                    color = LXTextSecondary.copy(alpha = 0.8f)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartupViewContent(
    state: SettingsUiState,
    onUpdateStartupDefaults: (Long, MediaType?, String?, String?, MediaStatus?) -> Unit,
    onResetStartupDefaults: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val targetProfile = state.activeUser

    val currentCustomCat = targetProfile.defaultCustomCategory
    val currentMediaType = currentCustomCat?.let { state.customCategories.effectiveMediaTypeFor(it) }
        ?: targetProfile.defaultMediaType
        ?: MediaType.ANIME
    val currentSubCat = targetProfile.defaultSubCategory
    val currentStatus = targetProfile.defaultStatus

    val categoryDisplayName = currentCustomCat ?: currentMediaType.displayName
    val tabDisplayName = currentSubCat ?: (currentStatus?.getDisplayLabel(currentMediaType) ?: "All")

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Active Boot Target Summary Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), com.lx.tracklist.ui.theme.LXWarningAmber.copy(alpha = 0.6f)),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(com.lx.tracklist.ui.theme.LXWarningAmber.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.RocketLaunch,
                                contentDescription = null,
                                tint = com.lx.tracklist.ui.theme.LXWarningAmber,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Current Boot Target",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = com.lx.tracklist.ui.theme.LXWarningAmber
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(LXSurfaceElevated)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = targetProfile.name,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                    }
                }

                Text(
                    text = "$categoryDisplayName • $tabDisplayName",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )

                Text(
                    text = "When LX Track List launches into \"${targetProfile.name}\", it will open directly to $categoryDisplayName with the $tabDisplayName tab active.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )
            }
        }

        // Section 1: Default Category
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "1. Default Category",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )
                Text(
                    text = "Select which category tab appears when opening the app:",
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )

                Text(
                    text = "BUILT-IN CATEGORIES",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = LXTextSecondary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    MediaType.entries.forEach { mediaType ->
                        val isSelected = currentCustomCat == null && currentMediaType == mediaType
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) LXPrimaryGreen.copy(alpha = 0.15f) else LXSurfaceElevated)
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) LXPrimaryGreen else LXBorder,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    val newSubCat = if (currentSubCat != null && state.allSubCategories.any {
                                            it.categoryKey.equals(mediaType.name, ignoreCase = true) &&
                                                    it.name.equals(currentSubCat, ignoreCase = true)
                                        }) currentSubCat else null
                                    onUpdateStartupDefaults(targetProfile.id, mediaType, null, newSubCat, currentStatus)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = getCategoryIcon(mediaType),
                                contentDescription = null,
                                tint = if (isSelected) LXPrimaryGreen else LXTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = mediaType.displayName,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isSelected) LXPrimaryGreen else LXTextPrimary
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = LXPrimaryGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                if (state.customCategories.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "CUSTOM CATEGORIES",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = LXTextSecondary
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        state.customCategories.forEach { customCat ->
                            val isSelected = currentCustomCat.equals(customCat.name, ignoreCase = true)
                            val accentColor = parseHexColor(customCat.colorHex)

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) accentColor.copy(alpha = 0.15f) else LXSurfaceElevated)
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) accentColor else LXBorder,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        val newSubCat = if (currentSubCat != null && state.allSubCategories.any {
                                                it.categoryKey.equals(customCat.name, ignoreCase = true) &&
                                                        it.name.equals(currentSubCat, ignoreCase = true)
                                            }) currentSubCat else null
                                        onUpdateStartupDefaults(
                                            targetProfile.id,
                                            customCat.effectiveMediaType(),
                                            customCat.name,
                                            newSubCat,
                                            currentStatus
                                        )
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                )
                                Text(
                                    text = customCat.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSelected) accentColor else LXTextPrimary
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = accentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Default Tab (Status or SubCategory)
        val activeKey = currentCustomCat ?: currentMediaType.name
        val subCatsForActive = state.allSubCategories.filter { it.categoryKey.equals(activeKey, ignoreCase = true) }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "2. Default Tab (Status / SubCategory)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )
                Text(
                    text = "Choose which tab is active for $categoryDisplayName on launch. Subcategory and Status are mutually exclusive.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )

                Text(
                    text = "STATUS TABS",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = LXTextSecondary
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // ALL tab
                    val isAllSelected = currentSubCat == null && currentStatus == null
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isAllSelected) LXPrimaryGreen.copy(alpha = 0.15f) else LXSurfaceElevated)
                            .border(
                                width = if (isAllSelected) 1.5.dp else 1.dp,
                                color = if (isAllSelected) LXPrimaryGreen else LXBorder,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                onUpdateStartupDefaults(targetProfile.id, currentMediaType, currentCustomCat, null, null)
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "ALL (Default)",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isAllSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isAllSelected) LXPrimaryGreen else LXTextPrimary
                        )
                        if (isAllSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Selected",
                                tint = LXPrimaryGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Status entries
                    val statuses = listOf(
                        MediaStatus.WATCHING,
                        MediaStatus.PLAN_TO_WATCH,
                        MediaStatus.COMPLETED,
                        MediaStatus.ON_HOLD,
                        MediaStatus.DROPPED
                    )

                    statuses.forEach { st ->
                        val isStatusSelected = currentSubCat == null && currentStatus == st
                        val label = st.getDisplayLabel(currentMediaType)

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isStatusSelected) LXPrimaryGreen.copy(alpha = 0.15f) else LXSurfaceElevated)
                                .border(
                                    width = if (isStatusSelected) 1.5.dp else 1.dp,
                                    color = if (isStatusSelected) LXPrimaryGreen else LXBorder,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    onUpdateStartupDefaults(targetProfile.id, currentMediaType, currentCustomCat, null, st)
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isStatusSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isStatusSelected) LXPrimaryGreen else LXTextPrimary
                            )
                            if (isStatusSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = LXPrimaryGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "SUBCATEGORIES FOR $categoryDisplayName",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = LXTextSecondary
                )

                if (subCatsForActive.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        subCatsForActive.forEach { subCat ->
                            val isSubSelected = currentSubCat.equals(subCat.name, ignoreCase = true)
                            val color = parseHexColor(subCat.colorHex)

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSubSelected) color.copy(alpha = 0.15f) else LXSurfaceElevated)
                                    .border(
                                        width = if (isSubSelected) 1.5.dp else 1.dp,
                                        color = if (isSubSelected) color else LXBorder,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        onUpdateStartupDefaults(
                                            targetProfile.id,
                                            currentMediaType,
                                            currentCustomCat,
                                            subCat.name,
                                            null
                                        )
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                                Text(
                                    text = subCat.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSubSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isSubSelected) color else LXTextPrimary
                                )
                                if (isSubSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = color,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(LXSurfaceElevated.copy(alpha = 0.5f))
                            .border(1.dp, LXBorder.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "No subcategories found for $categoryDisplayName. You can create subcategories directly from the Home screen tab bar (+) to use them as your startup view.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LXTextSecondary
                        )
                    }
                }
            }
        }

        // Section 3: Reset
        OutlinedButton(
            onClick = { onResetStartupDefaults(targetProfile.id) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = LXTextSecondary),
            border = androidx.compose.foundation.BorderStroke(1.dp, LXBorder),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = LXTextSecondary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Reset ${targetProfile.name} to App Default (Anime • All)",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun AboutContent(
    state: SettingsUiState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: (Context) -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onInstallDownloadedUpdate: (Context) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val openUrl: (String) -> Unit = { url ->
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Could not open browser: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // App Branding Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(R.drawable.lx_logo),
                    contentDescription = "LX Logo",
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                )

                Spacer(modifier = Modifier.width(16.dp))

                Column {
                    Text(
                        text = "LX Track List",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXPrimaryGreen
                    )
                    Text(
                        text = "Version ${com.lx.tracklist.BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LXTextSecondary
                    )
                    Text(
                        text = "Optimized for Phone & Tablet",
                        style = MaterialTheme.typography.labelMedium,
                        color = LXTextSecondary.copy(alpha = 0.8f)
                    )
                }
            }
        }

        // App Updates Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = BorderStroke(
                1.dp,
                if (state.updateStatus is AppUpdateStatus.UpdateAvailable) LXPrimaryGreen else LXBorder
            ),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (state.updateStatus is AppUpdateStatus.UpdateAvailable)
                                        LXPrimaryGreen.copy(alpha = 0.15f)
                                    else
                                        LXSurfaceElevated
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (state.updateStatus) {
                                    is AppUpdateStatus.UpdateAvailable -> Icons.Default.NewReleases
                                    is AppUpdateStatus.UpToDate -> Icons.Default.CheckCircle
                                    is AppUpdateStatus.Error -> Icons.Default.ErrorOutline
                                    else -> Icons.Default.SystemUpdate
                                },
                                contentDescription = "App Updates",
                                tint = when (state.updateStatus) {
                                    is AppUpdateStatus.UpdateAvailable -> LXPrimaryGreen
                                    is AppUpdateStatus.UpToDate -> LXPrimaryGreen
                                    is AppUpdateStatus.Error -> com.lx.tracklist.ui.theme.LXErrorRed
                                    else -> LXTextSecondary
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = "Check for Updates",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = LXTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Current version: v${com.lx.tracklist.BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.bodySmall,
                                color = LXTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Status Badge
                    when (state.updateStatus) {
                        is AppUpdateStatus.UpdateAvailable -> {
                            Surface(
                                color = LXPrimaryGreen.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, LXPrimaryGreen.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "UPDATE AVAILABLE",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LXPrimaryGreen,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        is AppUpdateStatus.UpToDate -> {
                            Surface(
                                color = LXSurfaceElevated,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, LXBorder)
                            ) {
                                Text(
                                    text = "LATEST VERSION",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LXTextSecondary,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        else -> Unit
                    }
                }

                HorizontalDivider(color = LXBorder, thickness = 1.dp)

                when (val status = state.updateStatus) {
                    AppUpdateStatus.Idle -> {
                        Text(
                            text = "Check GitHub Releases to see if a newer version is available and download APK updates in-app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LXTextSecondary
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onCheckForUpdates,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LXPrimaryGreen,
                                    contentColor = com.lx.tracklist.ui.theme.LXOnAccent
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Check for Updates",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            OutlinedButton(
                                onClick = { openUrl(AppUpdateChecker.RELEASES_PAGE_URL) },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                border = BorderStroke(1.dp, LXBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = LXTextSecondary),
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = RELEASE_GITHUB_ACTION_LABEL,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    AppUpdateStatus.Checking -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(LXSurfaceElevated)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = LXPrimaryGreen,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Checking GitHub Releases for updates...",
                                style = MaterialTheme.typography.bodySmall,
                                color = LXTextPrimary
                            )
                        }
                    }

                    is AppUpdateStatus.UpdateAvailable -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(LXPrimaryGreen.copy(alpha = 0.08f))
                                .border(1.dp, LXPrimaryGreen.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                .clickable { openUrl(status.updateInfo.releaseUrl) }
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = status.updateInfo.releaseName ?: "New Release ${status.updateInfo.latestVersion}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = LXPrimaryGreen,
                                    modifier = Modifier.weight(1f, fill = false),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = RELEASE_GITHUB_ACTION_LABEL,
                                    tint = LXPrimaryGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Text(
                                text = "A new version (${status.updateInfo.latestVersion}) is available! You can download and install it directly from the app.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LXTextPrimary
                            )

                            val noteLines = remember(status.updateInfo.releaseNotes) {
                                formatReleaseNotesLines(status.updateInfo.releaseNotes.orEmpty())
                            }
                            if (noteLines.isNotEmpty()) {
                                var notesExpanded by remember(status.updateInfo.latestVersion) { mutableStateOf(false) }
                                val displayedNotes = (if (notesExpanded) noteLines else noteLines.take(4)).joinToString("\n")
                                Text(
                                    text = displayedNotes,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LXTextSecondary
                                )
                                if (noteLines.size > 4) {
                                    Text(
                                        text = if (notesExpanded) "Show less" else "Show more",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = LXPrimaryGreen,
                                        modifier = Modifier
                                            .clickable { notesExpanded = !notesExpanded }
                                            .padding(vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        if (status.isDownloading) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(LXSurfaceElevated)
                                    .border(1.dp, LXBorder, RoundedCornerShape(8.dp))
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Downloading update...",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = LXTextPrimary
                                    )
                                    val pct = status.downloadProgress?.let { (it * 100).toInt() }
                                    if (pct != null) {
                                        Text(
                                            text = "$pct%",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = LXPrimaryGreen
                                        )
                                    }
                                }

                                if (status.downloadProgress != null) {
                                    LinearProgressIndicator(
                                        progress = { status.downloadProgress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = LXPrimaryGreen,
                                        trackColor = LXProgressTrack
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = LXPrimaryGreen,
                                        trackColor = LXProgressTrack
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val downloadedMb = String.format(java.util.Locale.US, "%.1f MB", status.downloadedBytes / (1024.0 * 1024.0))
                                    val totalMb = if (status.totalBytes > 0) {
                                        String.format(java.util.Locale.US, "%.1f MB", status.totalBytes / (1024.0 * 1024.0))
                                    } else "?"
                                    Text(
                                        text = "$downloadedMb / $totalMb",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = LXTextSecondary
                                    )

                                    TextButton(
                                        onClick = onCancelDownload,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) {
                                        Text("Cancel", color = com.lx.tracklist.ui.theme.LXErrorRed, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        } else if (status.downloadedFile != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onInstallDownloadedUpdate(context) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = LXPrimaryGreen,
                                        contentColor = com.lx.tracklist.ui.theme.LXOnAccent
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.fillMaxWidth().height(42.dp)
                                ) {
                                    Icon(Icons.Default.DownloadDone, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Install Update Now", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onDownloadUpdate(context) },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        border = BorderStroke(1.dp, LXBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LXTextSecondary),
                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Re-download",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { openUrl(status.updateInfo.releaseUrl) },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        border = BorderStroke(1.dp, LXBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LXTextSecondary),
                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = RELEASE_GITHUB_ACTION_LABEL,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        } else {
                            if (!status.downloadError.isNullOrBlank()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(com.lx.tracklist.ui.theme.LXErrorRed.copy(alpha = 0.12f))
                                        .border(1.dp, com.lx.tracklist.ui.theme.LXErrorRed.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ErrorOutline,
                                        contentDescription = null,
                                        tint = com.lx.tracklist.ui.theme.LXErrorRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Download failed: ${status.downloadError}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = com.lx.tracklist.ui.theme.LXErrorRed
                                    )
                                }
                            }

                            val hasApk = !status.updateInfo.apkDownloadUrl.isNullOrBlank()
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (hasApk) {
                                            onDownloadUpdate(context)
                                        } else {
                                            openUrl(status.updateInfo.releaseUrl)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = LXPrimaryGreen,
                                        contentColor = com.lx.tracklist.ui.theme.LXOnAccent
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier.fillMaxWidth().height(42.dp)
                                ) {
                                    Icon(
                                        imageVector = if (hasApk) Icons.Default.Download else Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (hasApk) "Download & Install (${status.updateInfo.latestVersion})" else "$RELEASE_GITHUB_ACTION_LABEL (${status.updateInfo.latestVersion})",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { openUrl(status.updateInfo.releaseUrl) },
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        border = BorderStroke(1.dp, LXBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LXTextSecondary),
                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = RELEASE_GITHUB_ACTION_LABEL,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = onCheckForUpdates,
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        border = BorderStroke(1.dp, LXBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LXTextSecondary),
                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Check Again",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    is AppUpdateStatus.UpToDate -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(LXSurfaceElevated)
                                .clickable { openUrl(status.updateInfo.releaseUrl) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = LXPrimaryGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "You are up to date!",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = LXTextPrimary
                                )
                                Text(
                                    text = "Version ${status.updateInfo.currentVersion} is the latest available release.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LXTextSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = RELEASE_GITHUB_ACTION_LABEL,
                                tint = LXTextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onCheckForUpdates,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                border = BorderStroke(1.dp, LXBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = LXTextPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Check Again",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = { openUrl(status.updateInfo.releaseUrl) },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                border = BorderStroke(1.dp, LXBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = LXTextSecondary),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = RELEASE_GITHUB_ACTION_LABEL,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    is AppUpdateStatus.Error -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(com.lx.tracklist.ui.theme.LXErrorRed.copy(alpha = 0.1f))
                                .border(1.dp, com.lx.tracklist.ui.theme.LXErrorRed.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                .clickable { openUrl(status.fallbackUrl) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = com.lx.tracklist.ui.theme.LXErrorRed,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Update check failed",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = com.lx.tracklist.ui.theme.LXErrorRed
                                )
                                Text(
                                    text = status.message,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LXTextSecondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onCheckForUpdates,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = LXSurfaceElevated,
                                    contentColor = LXTextPrimary
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Retry",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = { openUrl(status.fallbackUrl) },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                border = BorderStroke(1.dp, LXBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = LXTextSecondary),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = RELEASE_GITHUB_ACTION_LABEL,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Details Specifications Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Storage Location",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )

                StorageLocationItem(
                    label = "Root Storage Folder",
                    path = state.homeFolderPath.ifBlank { "/storage/emulated/0/LXTrackList" }
                )

                StorageLocationItem(
                    label = "Auto Backup Folder",
                    path = state.autoBackupFolderPath.ifBlank { "/storage/emulated/0/LXTrackList/autobackup" }
                )

                HorizontalDivider(color = LXBorder, thickness = 1.dp)

                Text(
                    text = "App Configuration",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )

                InfoRow(label = "Custom Categories", value = "${state.customCategories.size} created")
                InfoRow(label = "Conflict Resolution", value = state.selectedConflictStrategy.name)
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun AutoBackupCard(
    state: SettingsUiState,
    onSetEnabled: (Boolean) -> Unit,
    onSetInterval: (AutoBackupInterval) -> Unit,
    onSetMaxCount: (Int) -> Unit,
    onEditFolder: () -> Unit
) {
    val colors = LocalLXColors.current
    val backup = state.autoBackup
    val run = state.autoBackupRun
    // Only this profile's run is shown here; other profiles' backups stay out of this page.
    val isBackingUpThisProfile = run.isRunning && run.runningProfileId == state.activeUser.id
    val controlsAlpha = if (backup.enabled) 1f else 0.45f
    val lastBackupText = remember(backup.lastBackupAt) {
        if (backup.lastBackupAt > 0L) {
            java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                .format(java.util.Date(backup.lastBackupAt))
        } else {
            "Never"
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
        border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
        shape = lxCardShape()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Backup, contentDescription = null, tint = LXPrimaryGreen)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Automatic Backups",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Switch(
                    checked = backup.enabled,
                    onCheckedChange = onSetEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = if (colors.isLight) Color.White else colors.background,
                        checkedTrackColor = colors.primary,
                        uncheckedThumbColor = colors.textSecondary,
                        uncheckedTrackColor = colors.border
                    )
                )
            }

            Text(
                text = "Backs up this profile (${state.activeUser.name}) when the app is opened or running, " +
                    "once per interval. Other profiles have their own setting. " +
                    "Profiles with a passkey are encrypted with their passkey.",
                style = MaterialTheme.typography.bodySmall,
                color = LXTextSecondary
            )

            Column(
                modifier = Modifier.alpha(controlsAlpha),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Frequency",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = LXTextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AutoBackupInterval.entries.forEach { interval ->
                        LXChip(
                            selected = backup.interval == interval,
                            label = interval.label,
                            onClick = { if (backup.enabled) onSetInterval(interval) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Keep last ${backup.maxBackups} backups",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LXTextPrimary
                        )
                        Text(
                            text = "Older ones are deleted after each new backup",
                            style = MaterialTheme.typography.labelSmall,
                            color = LXTextSecondary
                        )
                    }
                    IconButton(
                        onClick = { onSetMaxCount(backup.maxBackups - 1) },
                        enabled = backup.enabled && backup.maxBackups > AutoBackupRules.MAX_BACKUPS_RANGE.first
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Keep fewer backups", tint = LXPrimaryGreen)
                    }
                    Text(
                        text = backup.maxBackups.toString(),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(min = 28.dp)
                    )
                    IconButton(
                        onClick = { onSetMaxCount(backup.maxBackups + 1) },
                        enabled = backup.enabled && backup.maxBackups < AutoBackupRules.MAX_BACKUPS_RANGE.last
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Keep more backups", tint = LXPrimaryGreen)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(LXSurfaceElevated)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Folder: ",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = LXPrimaryGreen
                    )
                    Text(
                        text = state.autoBackupFolderPath,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = LXTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    IconButton(
                        onClick = onEditFolder,
                        enabled = backup.enabled,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Change Auto Backup Folder",
                            tint = LXPrimaryGreen,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            InfoRow(label = "Last auto backup", value = lastBackupText)

            backup.lastBackupFile?.let { path ->
                Text(
                    text = "File: ${java.io.File(path).name}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = LXTextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isBackingUpThisProfile) {
                val fraction = if (run.progressTotal > 0) {
                    (run.progressDone.toFloat() / run.progressTotal).coerceIn(0f, 1f)
                } else 0f
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth(),
                    color = LXPrimaryGreen,
                    trackColor = LXBorder
                )
                Text(
                    text = "Backing up ${run.currentProfileName ?: state.activeUser.name}... " +
                        "${formatCount(run.progressDone)} / ${formatCount(run.progressTotal)} entries",
                    style = MaterialTheme.typography.labelMedium,
                    color = LXTextSecondary
                )
            }

            if (backup.enabled && !state.hasStoragePermission) {
                Text(
                    text = "Needs storage access. Grant it in Home Storage Folder above.",
                    style = MaterialTheme.typography.labelMedium,
                    color = LXScoreGold
                )
            } else if (backup.enabled && !isBackingUpThisProfile && !backup.lastError.isNullOrBlank()) {
                Text(
                    text = "Last attempt failed: ${backup.lastError}",
                    style = MaterialTheme.typography.labelMedium,
                    color = LXErrorRed
                )
            }
        }
    }
}

@Composable
private fun EncryptedBackupNote(profileName: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(LXPrimaryGreen.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Lock, contentDescription = null, tint = LXPrimaryGreen, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "This backup will be encrypted with the passkey of \"$profileName\". You'll need that passkey to import it.",
            style = MaterialTheme.typography.bodySmall,
            color = LXTextPrimary
        )
    }
}

@Composable
private fun StorageLocationItem(
    label: String,
    path: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(LXSurfaceElevated)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = LXTextSecondary
            )
            Text(
                text = path,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium
                ),
                color = LXPrimaryGreen,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ChangeStorageLocationDialog(
    currentPath: String,
    onDismiss: () -> Unit,
    onConfirm: (String?) -> Unit,
    defaultPath: String = remember { StorageHelper.getDefaultBaseDir().absolutePath },
    title: String = "Change Storage Location",
    description: String = "Specify the root folder where all backups, input files, output exports, and data reports are stored. Defaults to $defaultPath.",
    fieldLabel: String = "Storage Folder Path"
) {
    var pathInput by remember { mutableStateOf(currentPath) }
    val isDefault = pathInput.trim() == defaultPath || pathInput.isBlank()

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val resolved = StorageHelper.parseTreeUriToPath(uri)
            if (!resolved.isNullOrBlank()) {
                pathInput = resolved
            }
        }
    }

    LXDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                color = LXTextPrimary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )

                OutlinedTextField(
                    value = pathInput,
                    onValueChange = { pathInput = it },
                    label = { Text(fieldLabel, color = LXTextSecondary) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = LXTextPrimary,
                        unfocusedTextColor = LXTextPrimary,
                        focusedBorderColor = LXPrimaryGreen,
                        unfocusedBorderColor = LXBorder,
                        focusedLabelColor = LXPrimaryGreen
                    ),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { folderPickerLauncher.launch(null) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LXPrimaryGreen),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LXBorder),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pick Folder", style = MaterialTheme.typography.bodySmall)
                    }

                    if (!isDefault) {
                        OutlinedButton(
                            onClick = { pathInput = defaultPath },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = LXScoreGold),
                            border = androidx.compose.foundation.BorderStroke(1.dp, LXBorder),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Reset Default", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalPath = if (pathInput.trim() == defaultPath || pathInput.isBlank()) null else pathInput.trim()
                    onConfirm(finalPath)
                },
                colors = ButtonDefaults.buttonColors(containerColor = LXPrimaryGreen, contentColor = LXBackgroundBlack),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LXTextSecondary)
            }
        }
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = LXTextSecondary)
        Text(text = value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = LXTextPrimary)
    }
}

@Composable
private fun ExportGuidesContent(
    onNavigateToStorage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val clipboardManager = LocalClipboardManager.current
    var copiedUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedUrl) {
        if (copiedUrl != null) {
            kotlinx.coroutines.delay(2000)
            copiedUrl = null
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Overview Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(LXPrimaryGreen.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        tint = LXPrimaryGreen,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column {
                    Text(
                        text = "Importing & Exporting Help",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXPrimaryGreen
                    )
                    Text(
                        text = "Follow these step-by-step instructions to export your lists from other tracking platforms and import them into LX Track List.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LXTextSecondary
                    )
                }
            }
        }

        // Section 1: MyAnimeList (MAL) Guide (Featured)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXPrimaryGreen.copy(alpha = 0.5f)),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF2E51A2).copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.LiveTv,
                                contentDescription = null,
                                tint = com.lx.tracklist.ui.theme.LXInfoBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "MyAnimeList (MAL)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(LXPrimaryGreen.copy(alpha = 0.15f))
                            .border(1.dp, LXPrimaryGreen.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "XML / GZ",
                            color = LXPrimaryGreen,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Text(
                    text = "MyAnimeList provides a dedicated export panel where you can download your complete Anime and Manga watch lists in a compressed XML (.xml.gz) format.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LXTextSecondary
                )

                // Interactive URL Box with Open and Copy actions
                val malExportUrl = "https://myanimelist.net/panel.php?go=export"
                val isMalCopied = copiedUrl == malExportUrl

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(LXSurfaceElevated)
                        .border(1.dp, LXBorder, RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Official Export Panel URL:",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = LXTextSecondary
                    )

                    Text(
                        text = malExportUrl,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        ),
                        color = LXPrimaryGreen
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                try {
                                    uriHandler.openUri(malExportUrl)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Could not open browser", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LXPrimaryGreen,
                                contentColor = LXBackgroundBlack
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Open Link",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(malExportUrl))
                                copiedUrl = malExportUrl
                                Toast.makeText(context, "MyAnimeList export URL copied to clipboard", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (isMalCopied) LXPrimaryGreen else LXTextPrimary
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isMalCopied) LXPrimaryGreen else LXBorder
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isMalCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isMalCopied) "Copied!" else "Copy URL",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                Text(
                    text = "Step-by-step instructions:",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )

                GuideStepItem(
                    number = "1",
                    title = "Log in & Open Export Page",
                    description = "Tap 'Open Link' above or copy the URL into your browser (log in to MyAnimeList if prompted)."
                )
                GuideStepItem(
                    number = "2",
                    title = "Export List",
                    description = "Select 'Anime List' or 'Manga List', then tap the 'Export My List' button."
                )
                GuideStepItem(
                    number = "3",
                    title = "Download Archive",
                    description = "Wait a few seconds for MAL to generate your file, then download the .xml.gz archive."
                )
                GuideStepItem(
                    number = "4",
                    title = "Import into LX Track List",
                    description = ImportGuideCopy.MAL_IMPORT_STEP
                )
            }
        }

        // Section 2: AniList Guide
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF02A9FF).copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tv,
                                contentDescription = null,
                                tint = Color(0xFF02A9FF),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "AniList",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF02A9FF).copy(alpha = 0.15f))
                            .border(1.dp, Color(0xFF02A9FF).copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = ImportGuideCopy.ANILIST_FORMAT_BADGE,
                            color = Color(0xFF02A9FF),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Text(
                    text = ImportGuideCopy.ANILIST_OVERVIEW,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LXTextSecondary
                )

                val anilistUrl = ImportGuideCopy.ANILIST_EXCHANGE_URL
                val isAnilistCopied = copiedUrl == anilistUrl

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(LXSurfaceElevated)
                        .border(1.dp, LXBorder, RoundedCornerShape(8.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "AniList Import / Settings URL:",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = LXTextSecondary
                    )

                    Text(
                        text = anilistUrl,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color(0xFF02A9FF)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                try {
                                    uriHandler.openUri(anilistUrl)
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Could not open browser", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF02A9FF),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Open Link",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(anilistUrl))
                                copiedUrl = anilistUrl
                                Toast.makeText(context, "AniList URL copied to clipboard", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (isAnilistCopied) Color(0xFF02A9FF) else LXTextPrimary
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isAnilistCopied) Color(0xFF02A9FF) else LXBorder
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isAnilistCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isAnilistCopied) "Copied!" else "Copy URL",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                Text(
                    text = "Step-by-step instructions:",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )

                GuideStepItem(number = "1", title = "Log in to AniList", description = ImportGuideCopy.ANILIST_STEP_1)
                GuideStepItem(number = "2", title = "Export MAL-Compatible XML", description = ImportGuideCopy.ANILIST_STEP_2)
                GuideStepItem(number = "3", title = "Download & Import", description = ImportGuideCopy.ANILIST_STEP_3)
            }
        }

        // Section 3: Tachiyomi / Mihon / Aniyomi Guide
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(LXScoreGold.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Book,
                                contentDescription = null,
                                tint = LXScoreGold,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Tachiyomi / Mihon / Aniyomi",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(LXScoreGold.copy(alpha = 0.15f))
                            .border(1.dp, LXScoreGold.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = ".tachibk",
                            color = LXScoreGold,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Text(
                    text = ImportGuideCopy.TACHIYOMI_OVERVIEW,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LXTextSecondary
                )

                Text(
                    text = "Step-by-step instructions:",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )

                GuideStepItem(number = "1", title = "Open App Settings", description = "In Tachiyomi, Mihon, or Aniyomi, go to More > Settings > Data and storage.")
                GuideStepItem(number = "2", title = "Create Backup", description = "Tap 'Create backup' and save the .tachibk backup file to your device.")
                GuideStepItem(number = "3", title = "Import into LX Track List", description = ImportGuideCopy.TACHIYOMI_IMPORT_STEP)
            }
        }

        // Section 4: CSV / JSON Generic
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFBA68C8).copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = Color(0xFFBA68C8),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Custom Spreadsheets",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFBA68C8).copy(alpha = 0.15f))
                            .border(1.dp, Color(0xFFBA68C8).copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "CSV / JSON",
                            color = Color(0xFFBA68C8),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Text(
                    text = "You can also import custom CSV files or previously exported LX Track List JSON backups. Supported CSV columns: title, alternateTitle, mediaType, customCategory, subCategory, status, score, externalScore, progress, currentEpisodes, totalEpisodes, totalSeasons, currentChapters, totalChapters, currentVolumes, totalVolumes, currentPages, totalPages, trackingUnit, platforms, gameProgressPercent, runtime/duration, hours, originalLanguage, priority, startDate, finishDate, releaseDate (yyyy-MM-dd), isFavorite, coverUrl, description, user_comments, and tags.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LXTextSecondary
                )
            }
        }

        // Ready to Import Call-to-action
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onNavigateToStorage() },
            colors = CardDefaults.cardColors(containerColor = LXPrimaryGreen.copy(alpha = 0.12f)),
            border = androidx.compose.foundation.BorderStroke(lxCardBorderWidth(), LXPrimaryGreen.copy(alpha = 0.4f)),
            shape = lxCardShape()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.FileUpload,
                    contentDescription = null,
                    tint = LXPrimaryGreen,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ready to import?",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXPrimaryGreen
                    )
                    Text(
                        text = "Go to Backup & Storage to pick or auto-import your files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LXTextSecondary
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                    contentDescription = null,
                    tint = LXPrimaryGreen,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

internal const val RELEASE_GITHUB_ACTION_LABEL = "View Release on GitHub"

internal object ImportGuideCopy {
    const val PICK_FILE_BUTTON_LABEL = "Import File\u2026"
    const val ANILIST_FORMAT_BADGE = "MAL XML"
    const val ANILIST_EXCHANGE_URL = "https://anilist.co/settings/import"
    const val MAL_IMPORT_STEP =
        "Go to Backup & Restore in this app, tap '$PICK_FILE_BUTTON_LABEL' (or drop the file into /LXTrackList/input), and your entries will be imported automatically."
    const val ANILIST_OVERVIEW =
        "AniList Settings does not provide a native MAL-XML list export (its GDPR data dump is a raw JSON archive without readable titles). Export your AniList anime and manga lists as MAL-compatible XML and import the .xml / .xml.gz file."
    const val ANILIST_STEP_1 =
        "Open your AniList profile / Data & Import settings (or connect an AniList XML exporter tool using your username)."
    const val ANILIST_STEP_2 =
        "Generate a MAL-compatible .xml or .xml.gz export of your Anime & Manga lists rather than the raw AniList GDPR JSON archive."
    const val ANILIST_STEP_3 =
        "Go to Backup & Restore in LX Track List, tap '$PICK_FILE_BUTTON_LABEL' (or drop the .xml/.xml.gz file into /LXTrackList/input) to import it via the MAL XML importer."
    const val TACHIYOMI_OVERVIEW =
        "Export your manga and comic reading library directly from Tachiyomi, Mihon, or Aniyomi (Aniyomi: manga library only)."
    const val TACHIYOMI_IMPORT_STEP =
        "In Backup & Restore, tap '$PICK_FILE_BUTTON_LABEL' and choose your .tachibk file. Your manga titles, read chapters, and Tachiyomi categories will be imported as subcategories."
}

@Composable
private fun GuideStepItem(
    number: String,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(LXPrimaryGreen.copy(alpha = 0.15f))
                .border(1.dp, LXPrimaryGreen.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                color = LXPrimaryGreen,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = LXTextPrimary
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = LXTextSecondary
            )
        }
    }
}

@Composable
private fun SecurityContent(
    activeUser: UserProfile,
    onUpdatePassKey: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var showSetPasskeyDialog by remember { mutableStateOf(false) }
    var showVerifyForChangeDialog by remember { mutableStateOf(false) }
    var showVerifyForRemoveDialog by remember { mutableStateOf(false) }

    val hasPasskey = !activeUser.passKey.isNullOrBlank()

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Status Card
        Card(
            colors = CardDefaults.cardColors(containerColor = LXSurfaceElevated),
            border = BorderStroke(lxCardBorderWidth(), if (hasPasskey) LXPrimaryGreen.copy(alpha = 0.5f) else LXBorder),
            shape = lxCardShape(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (hasPasskey) LXPrimaryGreen.copy(alpha = 0.15f) else LXSurfaceBlack),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (hasPasskey) LXPrimaryGreen else LXTextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeUser.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                        Text(
                            text = if (hasPasskey) "Passkey Protection Enabled (4 digits)" else "No Passkey Protection",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasPasskey) LXPrimaryGreen else LXTextSecondary
                        )
                    }
                }

                HorizontalDivider(color = LXBorder.copy(alpha = 0.5f))

                Text(
                    text = if (hasPasskey) {
                        "When switching to this profile from the profile switcher, you will be required to enter the 4-digit passkey. If entered incorrectly 3 times, a 10-second cooldown is enforced."
                    } else {
                        "Protect \"${activeUser.name}\" with a 4-digit passkey. Switching to this profile will require this passkey. If entered incorrectly 3 times, a 10-second cooldown is enforced."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary,
                    lineHeight = 16.sp
                )
            }
        }

        // Action Buttons
        if (!hasPasskey) {
            Button(
                onClick = { showSetPasskeyDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = LXPrimaryGreen, contentColor = LXBackgroundBlack),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Set 4-Digit Passkey", fontWeight = FontWeight.Bold)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { showVerifyForChangeDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = LXPrimaryGreen, contentColor = LXBackgroundBlack),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Change Passkey", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }

                OutlinedButton(
                    onClick = { showVerifyForRemoveDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LXErrorRed),
                    border = BorderStroke(1.dp, LXErrorRed.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Remove Passkey", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                }
            }
        }

        // Verification dialog before changing passkey (with 3-attempt 10s cooldown)
        if (showVerifyForChangeDialog) {
            PasskeyVerificationDialog(
                profileName = activeUser.name,
                expectedPasskey = activeUser.passKey ?: "",
                profileId = activeUser.id,
                title = "Verify Current Passkey",
                subtitle = "Enter current 4-digit passkey to continue",
                onSuccess = {
                    showVerifyForChangeDialog = false
                    showSetPasskeyDialog = true
                },
                onDismiss = { showVerifyForChangeDialog = false }
            )
        }

        // Verification dialog before removing passkey (with 3-attempt 10s cooldown)
        if (showVerifyForRemoveDialog) {
            PasskeyVerificationDialog(
                profileName = activeUser.name,
                expectedPasskey = activeUser.passKey ?: "",
                profileId = activeUser.id,
                title = "Remove Passkey",
                subtitle = "Enter current 4-digit passkey to remove protection",
                onSuccess = {
                    showVerifyForRemoveDialog = false
                    onUpdatePassKey(null)
                },
                onDismiss = { showVerifyForRemoveDialog = false }
            )
        }

        // Set or Change Passkey Dialog
        if (showSetPasskeyDialog) {
            SetPasskeyDialog(
                profileName = activeUser.name,
                isChanging = hasPasskey,
                onSave = { newPin ->
                    onUpdatePassKey(newPin)
                    showSetPasskeyDialog = false
                },
                onDismiss = { showSetPasskeyDialog = false }
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun SetPasskeyDialog(
    profileName: String,
    isChanging: Boolean = false,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    LXDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = LXPrimaryGreen)
                Text(
                    text = if (isChanging) "Change Passkey" else "Set 4-Digit Passkey",
                    color = LXTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Choose a 4-digit passkey for profile \"$profileName\".",
                    color = LXTextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )

                OutlinedTextField(
                    value = pin,
                    onValueChange = { input ->
                        val digits = input.filter { it.isDigit() }.take(4)
                        pin = digits
                        error = null
                    },
                    label = { Text(if (isChanging) "New 4-Digit Passkey" else "4-Digit Passkey") },
                    placeholder = { Text("e.g. 1234") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
                    ),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LXPrimaryGreen,
                        unfocusedBorderColor = LXBorder,
                        focusedTextColor = LXTextPrimary,
                        unfocusedTextColor = LXTextPrimary,
                        cursorColor = LXPrimaryGreen
                    )
                )

                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { input ->
                        val digits = input.filter { it.isDigit() }.take(4)
                        confirmPin = digits
                        error = null
                    },
                    label = { Text("Confirm 4-Digit Passkey") },
                    placeholder = { Text("Re-enter passkey") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword
                    ),
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LXPrimaryGreen,
                        unfocusedBorderColor = LXBorder,
                        focusedTextColor = LXTextPrimary,
                        unfocusedTextColor = LXTextPrimary,
                        cursorColor = LXPrimaryGreen
                    )
                )

                if (error != null) {
                    Text(text = error ?: "", color = LXErrorRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (pin.length != 4) {
                        error = "Passkey must be exactly 4 digits"
                    } else if (pin != confirmPin) {
                        error = "Passkeys do not match"
                    } else {
                        onSave(pin)
                    }
                },
                enabled = pin.length == 4 && confirmPin.length == 4,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = LXPrimaryGreen, contentColor = LXBackgroundBlack)
            ) {
                Text("Save Passkey", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LXTextSecondary)
            }
        }
    )
}

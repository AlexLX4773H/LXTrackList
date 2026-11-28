package com.lx.tracklist.ui.settings

import android.content.Context
import com.lx.tracklist.ui.theme.lxCardBorderWidth
import com.lx.tracklist.ui.theme.lxCardShape
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.lx.tracklist.ui.theme.CustomThemeData
import com.lx.tracklist.ui.theme.LXBackgroundBlack
import com.lx.tracklist.ui.theme.LXBorder
import com.lx.tracklist.ui.theme.LXPrimaryGreen
import com.lx.tracklist.ui.theme.LXScoreGold
import com.lx.tracklist.ui.theme.LXSurfaceBlack
import com.lx.tracklist.ui.theme.LXSurfaceElevated
import com.lx.tracklist.ui.theme.LXTextDisabled
import com.lx.tracklist.ui.theme.LXTextPrimary
import com.lx.tracklist.ui.theme.LXTextSecondary
import com.lx.tracklist.ui.theme.ThemeManager
import com.lx.tracklist.ui.theme.ThemePreset
import com.lx.tracklist.ui.theme.parseThemeHexColor

@Composable
fun ThemesContent(
    activeProfile: com.lx.tracklist.data.model.UserProfile,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentPreset = ThemeManager.currentPreset
    val currentCustom = ThemeManager.currentCustomTheme
    val customBgUri = ThemeManager.customBackgroundUri
    val dimAlpha = ThemeManager.backgroundDimAlpha

    var showEditorDialog by remember { mutableStateOf(false) }
    var themeToEdit by remember { mutableStateOf<CustomThemeData?>(null) }
    var themeToDelete by remember { mutableStateOf<CustomThemeData?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(activeProfile.id) {
        if (ThemeManager.currentProfileId != activeProfile.id) {
            ThemeManager.loadForProfile(activeProfile.id, context)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val persisted = persistPickedWallpaper(context, uri)
            ThemeManager.setCustomBackground(persisted, context, activeProfile.id)
        }
    }

    if (showResetConfirm) {
        com.lx.tracklist.ui.components.LXConfirmDialog(
            title = "Reset Theme?",
            message = "This will restore the default theme and clear any custom wallpaper and dim settings.",
            confirmText = "Reset",
            destructive = true,
            onConfirm = {
                ThemeManager.resetTheme(context, activeProfile.id)
                showResetConfirm = false
            },
            onDismiss = { showResetConfirm = false }
        )
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Profile Identification Header
        Surface(
            color = LXSurfaceElevated,
            shape = lxCardShape(),
            border = BorderStroke(lxCardBorderWidth(), LXBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(
                            try {
                                Color(android.graphics.Color.parseColor(activeProfile.avatarColorHex))
                            } catch (_: Exception) {
                                LXPrimaryGreen
                            }
                        )
                )
                Text(
                    text = "Profile: ${activeProfile.name}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )
                Text(
                    text = "• Theme & wallpaper are unique to this profile",
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )
            }
        }
        // Active Theme Banner
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = BorderStroke(lxCardBorderWidth(), LXPrimaryGreen.copy(alpha = 0.35f)),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header row: ACTIVE THEME label + Category badge on left, Reset button on right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "ACTIVE THEME",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = LXTextSecondary
                        )
                        val badgeText = resolveThemeSummaryBadge(
                            hasCustomBg = customBgUri != null,
                            isCustomTheme = currentCustom != null
                        )
                        Surface(
                            color = LXPrimaryGreen.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(4.dp),
                            border = BorderStroke(1.dp, LXPrimaryGreen.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = badgeText,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                ),
                                color = LXPrimaryGreen,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { showResetConfirm = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 1.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LXTextSecondary),
                        border = BorderStroke(1.dp, LXBorder),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset", style = MaterialTheme.typography.labelMedium)
                    }
                }

                // Active Theme Display Name
                Text(
                    text = ThemeManager.activeThemeDisplayName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )

                // Active Theme Description
                Text(
                    text = ThemeManager.activeThemeDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )

                // Color Swatches of active theme
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ColorSwatchPill(label = "Primary", color = ThemeManager.currentColors.primary)
                    ColorSwatchPill(label = "Surface", color = ThemeManager.currentColors.surface)
                    ColorSwatchPill(label = "Background", color = ThemeManager.currentColors.background)
                    ColorSwatchPill(label = "Accent", color = ThemeManager.currentColors.accentSecondary)
                    ColorSwatchPill(label = "Score", color = ThemeManager.currentColors.scoreGold)
                }
            }
        }

        // Section 1: Default Themes
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Palette, contentDescription = null, tint = LXPrimaryGreen, modifier = Modifier.size(20.dp))
                Text(
                    text = "Default Themes",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )
            }
            Text(
                text = "Clean, high-contrast palettes tailored for reading and tracking.",
                style = MaterialTheme.typography.bodySmall,
                color = LXTextSecondary
            )

            val defaultPresets = ThemePreset.entries.filter { it.category == "default" }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                defaultPresets.forEach { preset ->
                    val isSelected = currentCustom == null && currentPreset.id == preset.id && customBgUri == null
                    ThemePresetCard(
                        preset = preset,
                        isSelected = isSelected,
                        onClick = {
                            ThemeManager.setTheme(preset.id, context, activeProfile.id)
                        }
                    )
                }
            }
        }

        // Section 2: Advanced Themes (Anime & Gaming Themed Looks)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = LXScoreGold, modifier = Modifier.size(20.dp))
                Text(
                    text = "Advanced Themed Concepts",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )
            }
            Text(
                text = "Custom atmospheric wallpapers, tailored button badges, and styled UI accents.",
                style = MaterialTheme.typography.bodySmall,
                color = LXTextSecondary
            )

            val advancedPresets = ThemePreset.entries.filter { it.category == "advanced" }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                advancedPresets.forEach { preset ->
                    val isSelected = currentCustom == null && currentPreset.id == preset.id && customBgUri == null
                    AdvancedThemeCard(
                        preset = preset,
                        isSelected = isSelected,
                        onClick = {
                            ThemeManager.setTheme(preset.id, context, activeProfile.id)
                        }
                    )
                }
            }
        }

        // Section 3: Custom Background Image
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Image, contentDescription = null, tint = LXPrimaryGreen, modifier = Modifier.size(20.dp))
                Text(
                    text = "Custom Background Wallpaper",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = LXTextPrimary
                )
            }
            Text(
                text = "Personalize your app with any image from your device storage.",
                style = MaterialTheme.typography.bodySmall,
                color = LXTextSecondary
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
                border = BorderStroke(lxCardBorderWidth(), if (customBgUri != null) LXPrimaryGreen.copy(alpha = 0.5f) else LXBorder),
                shape = lxCardShape()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (customBgUri != null) {
                        // Display active custom background preview
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, LXBorder, RoundedCornerShape(8.dp))
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(customBgUri)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "Custom Background Preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Custom Image Applied",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = LXTextPrimary
                                )
                                Text(
                                    text = "Active behind all app screens and cards.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LXTextSecondary
                                )
                            }
                        }

                        // Dimming Slider
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Background Scrim / Dim",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LXTextSecondary
                                )
                                Text(
                                    text = "${(dimAlpha * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LXPrimaryGreen
                                )
                            }
                            Slider(
                                value = dimAlpha,
                                onValueChange = { ThemeManager.setBackgroundDim(it, context, activeProfile.id) },
                                valueRange = 0.10f..0.90f,
                                colors = SliderDefaults.colors(
                                    thumbColor = LXPrimaryGreen,
                                    activeTrackColor = LXPrimaryGreen,
                                    inactiveTrackColor = LXSurfaceElevated
                                )
                            )
                            Text(
                                text = "Adjust darkness overlay to keep text and cover cards crystal-clear.",
                                style = MaterialTheme.typography.labelSmall,
                                color = LXTextDisabled
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { imagePickerLauncher.launch(arrayOf("image/*")) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, LXBorder),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Change Image", style = MaterialTheme.typography.bodySmall)
                            }

                            Button(
                                onClick = { ThemeManager.setCustomBackground(null, context, activeProfile.id) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444).copy(alpha = 0.2f), contentColor = Color(0xFFEF4444)),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Remove", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    } else {
                        // No custom background active
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "No Custom Image Active",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = LXTextPrimary
                                )
                                Text(
                                    text = "Select any photo or wallpaper to render behind all app content.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LXTextSecondary
                                )
                            }

                            Button(
                                onClick = { imagePickerLauncher.launch(arrayOf("image/*")) },
                                colors = ButtonDefaults.buttonColors(containerColor = LXPrimaryGreen, contentColor = LXBackgroundBlack),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Choose Image", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
            }
        }

        // Section 4: Custom User Defined Themes
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = null,
                        tint = LXPrimaryGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Custom User Themes",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                }

                Button(
                    onClick = {
                        themeToEdit = null
                        showEditorDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LXPrimaryGreen,
                        contentColor = LXBackgroundBlack
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 1.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Create Theme", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                }
            }

            Text(
                text = "Personalize your app with bespoke color palettes, RGB hex codes, and saved custom wallpapers.",
                style = MaterialTheme.typography.bodySmall,
                color = LXTextSecondary
            )

            val customList = ThemeManager.customThemes
            if (customList.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    customList.forEach { customTheme ->
                        val isSelected = currentCustom?.id == customTheme.id && customBgUri == null
                        CustomThemeCard(
                            theme = customTheme,
                            isSelected = isSelected,
                            onApply = {
                                ThemeManager.setTheme(customTheme.id, context, activeProfile.id)
                            },
                            onEdit = {
                                themeToEdit = customTheme
                                showEditorDialog = true
                            },
                            onDelete = {
                                themeToDelete = customTheme
                            }
                        )
                    }
                }
            } else {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            themeToEdit = null
                            showEditorDialog = true
                        },
                    colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
                    border = BorderStroke(lxCardBorderWidth(), LXBorder),
                    shape = lxCardShape()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(LXPrimaryGreen.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = null,
                                tint = LXPrimaryGreen,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Text(
                            text = "No Custom Themes Yet",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = LXTextPrimary
                        )
                        Text(
                            text = "Tap here or '+ Create Theme' to build your own personalized color palette and wallpaper.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LXTextSecondary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }

    if (showEditorDialog) {
        CustomThemeEditorDialog(
            themeToEdit = themeToEdit,
            onDismiss = {
                showEditorDialog = false
                themeToEdit = null
            },
            onSave = { savedTheme ->
                showEditorDialog = false
                themeToEdit = null
                ThemeManager.saveCustomTheme(
                    theme = savedTheme,
                    context = context,
                    autoApplyForProfileId = activeProfile.id
                )
            }
        )
    }

    val toDelete = themeToDelete
    if (toDelete != null) {
        com.lx.tracklist.ui.components.LXConfirmDialog(
            title = "Delete Custom Theme?",
            message = "Are you sure you want to delete '${toDelete.name}'? This cannot be undone.",
            confirmText = "Delete",
            onConfirm = {
                ThemeManager.deleteCustomTheme(toDelete.id, context, activeProfile.id)
                themeToDelete = null
            },
            onDismiss = { themeToDelete = null },
            destructive = true
        )
    }
}

@Composable
private fun CustomThemeCard(
    theme: CustomThemeData,
    isSelected: Boolean,
    onApply: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val prim = parseThemeHexColor(theme.primaryHex, Color(0xFFA7EF60))
    val bg = parseThemeHexColor(theme.backgroundHex, Color.Black)
    val surf = parseThemeHexColor(theme.surfaceHex, Color(0xFF121212))
    val accent = parseThemeHexColor(theme.accentSecondaryHex, Color(0xFFC4FF8E))

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onApply),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) LXSurfaceElevated else LXSurfaceBlack
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) LXPrimaryGreen else LXBorder
        ),
        shape = lxCardShape()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Name + Badges + Edit/Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = theme.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )

                    if (isSelected) {
                        Surface(
                            color = LXPrimaryGreen,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "ACTIVE",
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = LXBackgroundBlack
                            )
                        }
                    }

                    if (theme.backgroundUri != null) {
                        Surface(
                            color = LXPrimaryGreen.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(4.dp),
                            border = BorderStroke(0.5.dp, LXPrimaryGreen.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "WALLPAPER",
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = LXPrimaryGreen
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Theme",
                            tint = LXTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete Theme",
                            tint = Color(0xFFEF4444).copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Swatches Row + Wallpaper preview
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ColorSwatchPill(label = "Primary", color = prim)
                    ColorSwatchPill(label = "Surface", color = surf)
                    ColorSwatchPill(label = "Background", color = bg)
                    ColorSwatchPill(label = "Accent", color = accent)
                }

                if (theme.backgroundUri != null) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.dp, LXBorder, RoundedCornerShape(6.dp))
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(theme.backgroundUri)
                                .crossfade(true)
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Bottom Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (theme.isLight) "Light Canvas Base" else "Dark Canvas Base",
                    style = MaterialTheme.typography.labelSmall,
                    color = LXTextDisabled
                )

                Button(
                    onClick = onApply,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) LXPrimaryGreen else LXSurfaceElevated,
                        contentColor = if (isSelected) LXBackgroundBlack else LXTextPrimary
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 1.dp)
                ) {
                    Text(
                        text = if (isSelected) "Applied" else "Apply",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchPill(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(LXSurfaceElevated)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, LXBorder, CircleShape)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LXTextSecondary
        )
    }
}

@Composable
private fun ThemePresetCard(
    preset: ThemePreset,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) LXSurfaceElevated else LXSurfaceBlack
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) LXPrimaryGreen else LXBorder
        ),
        shape = lxCardShape()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = preset.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                    if (isSelected) {
                        Surface(
                            color = LXPrimaryGreen,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "ACTIVE",
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = LXBackgroundBlack
                            )
                        }
                    }
                }
                Text(
                    text = preset.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Radio check icon
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) LXPrimaryGreen else Color.Transparent)
                    .border(1.5.dp, if (isSelected) LXPrimaryGreen else LXBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = LXBackgroundBlack,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AdvancedThemeCard(
    preset: ThemePreset,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val context = LocalContext.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) LXPrimaryGreen else LXBorder
        ),
        shape = lxCardShape()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Theme Preview Image Banner
            if (!preset.previewAssetPath.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(preset.previewAssetPath)
                            .crossfade(true)
                            .build(),
                        contentDescription = "${preset.displayName} Theme Preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Scrim gradient
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f))
                    )

                    // Tag badge
                    Surface(
                        color = Color.Black.copy(alpha = 0.70f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = LXScoreGold, modifier = Modifier.size(12.dp))
                            Text(
                                text = "CONCEPT",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }

                    if (isSelected) {
                        Surface(
                            color = LXPrimaryGreen,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = LXBackgroundBlack, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "ACTIVE THEME",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = LXBackgroundBlack
                                )
                            }
                        }
                    }
                }
            }

            // Info & Action Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = preset.displayName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                    Text(
                        text = preset.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = LXTextSecondary
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Button(
                    onClick = onClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) LXPrimaryGreen else LXSurfaceElevated,
                        contentColor = if (isSelected) LXBackgroundBlack else LXTextPrimary
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (isSelected) "Applied" else "Apply",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

/** Shared summary badge for Settings menu and Themes header ("CUSTOM" or "PRESET"). */
internal fun resolveThemeSummaryBadge(
    hasCustomBg: Boolean,
    isCustomTheme: Boolean
): String = if (hasCustomBg || isCustomTheme) "CUSTOM" else "PRESET"

internal fun persistPickedWallpaper(context: android.content.Context, uri: android.net.Uri): String {
    try {
        context.contentResolver.takePersistableUriPermission(
            uri,
            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
    } catch (_: Exception) {}

    return try {
        val dir = java.io.File(context.filesDir, "theme_wallpapers").apply { mkdirs() }
        val dest = java.io.File(dir, "wallpaper_${System.currentTimeMillis()}.img")
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        } ?: return uri.toString()
        android.net.Uri.fromFile(dest).toString()
    } catch (_: Exception) {
        uri.toString()
    }
}

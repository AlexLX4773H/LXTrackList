package com.lx.tracklist.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lx.tracklist.ui.theme.LXBackgroundBlack
import com.lx.tracklist.ui.theme.LXBorder
import com.lx.tracklist.ui.theme.LXPrimaryGreen
import com.lx.tracklist.ui.theme.LXSurfaceBlack
import com.lx.tracklist.ui.theme.LXSurfaceElevated
import com.lx.tracklist.ui.theme.LXTextPrimary
import com.lx.tracklist.ui.theme.LXTextSecondary
import com.lx.tracklist.ui.theme.lxCardBorderWidth
import com.lx.tracklist.ui.theme.lxCardShape

private val LibraryRowShape = RoundedCornerShape(8.dp)

/** Jellyfin backup options in the import dialog: one Jellyfin user, a library checklist, sub-category switch. */
@Composable
internal fun JellyfinImportSection(
    jellyfin: JellyfinImportPreview,
    isEnabled: Boolean,
    onSelectUser: (String) -> Unit,
    onToggleLibrary: (String) -> Unit,
    onSetAllLibraries: (Boolean) -> Unit,
    onKeepSubCategoriesChange: (Boolean) -> Unit
) {
    val backup = jellyfin.backup
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val version = formatJellyfinVersion(backup.serverVersion)
        val libraryCount = backup.libraries.size
        Text(
            text = buildString {
                append(if (version != null) "Jellyfin $version backup" else "Jellyfin backup")
                append(" · $libraryCount ${if (libraryCount == 1) "library" else "libraries"}")
            },
            style = MaterialTheme.typography.labelMedium,
            color = LXTextSecondary
        )

        JellyfinUserPicker(jellyfin = jellyfin, isEnabled = isEnabled, onSelectUser = onSelectUser)

        val supportedIds = jellyfin.libraryRows.filter { it.isSupported }.map { it.library.id }.toSet()
        val allSelected = supportedIds.isNotEmpty() && jellyfin.selectedLibraryIds.containsAll(supportedIds)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Libraries",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = LXTextSecondary
            )
            TextButton(onClick = { onSetAllLibraries(!allSelected) }, enabled = isEnabled && supportedIds.isNotEmpty()) {
                Text(
                    text = if (allSelected) "Deselect All" else "Select All",
                    color = LXPrimaryGreen,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        jellyfin.libraryRows.forEach { row ->
            JellyfinLibraryRowItem(
                row = row,
                isSelected = row.library.id in jellyfin.selectedLibraryIds,
                isEnabled = isEnabled && row.isSupported,
                onToggle = { onToggleLibrary(row.library.id) }
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = isEnabled) { onKeepSubCategoriesChange(!jellyfin.keepLibrariesAsSubCategories) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "Keep library names as sub-categories",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = LXTextPrimary
                    )
                    Text(
                        text = if (jellyfin.keepLibrariesAsSubCategories) {
                            "Each library becomes a sub-category in LX"
                        } else {
                            "Entries go straight into their categories"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (jellyfin.keepLibrariesAsSubCategories) LXPrimaryGreen else LXTextSecondary
                    )
                }
                Switch(
                    checked = jellyfin.keepLibrariesAsSubCategories,
                    onCheckedChange = { onKeepSubCategoriesChange(it) },
                    enabled = isEnabled,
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
}

@Composable
private fun JellyfinUserPicker(
    jellyfin: JellyfinImportPreview,
    isEnabled: Boolean,
    onSelectUser: (String) -> Unit
) {
    val backup = jellyfin.backup
    val selected = backup.users.firstOrNull { it.id == jellyfin.selectedUserId }
    var expanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
        border = BorderStroke(lxCardBorderWidth(), LXBorder),
        shape = lxCardShape()
    ) {
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = isEnabled) { expanded = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = LXPrimaryGreen,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Jellyfin user",
                        style = MaterialTheme.typography.labelMedium,
                        color = LXTextSecondary
                    )
                    Text(
                        text = selected?.name ?: "Choose a user",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = LXTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formatWatchedItems(selected?.let { backup.watchedItemCount(it.id) } ?: 0),
                    style = MaterialTheme.typography.labelMedium,
                    color = LXTextSecondary,
                    maxLines = 1
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Choose Jellyfin user",
                    tint = LXTextSecondary
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(LXSurfaceElevated)
            ) {
                backup.users.forEach { user ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = user.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = if (user.id == jellyfin.selectedUserId) LXPrimaryGreen else LXTextPrimary
                                )
                                Text(
                                    text = formatWatchedItems(backup.watchedItemCount(user.id)),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LXTextSecondary
                                )
                            }
                        },
                        onClick = {
                            expanded = false
                            onSelectUser(user.id)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun JellyfinLibraryRowItem(
    row: JellyfinLibraryRow,
    isSelected: Boolean,
    isEnabled: Boolean,
    onToggle: () -> Unit
) {
    val highlighted = isSelected && row.isSupported
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LibraryRowShape)
            .background(if (highlighted) LXPrimaryGreen.copy(alpha = 0.12f) else LXSurfaceElevated)
            .border(
                width = 1.dp,
                color = if (highlighted) LXPrimaryGreen.copy(alpha = 0.6f) else LXBorder,
                shape = LibraryRowShape
            )
            .clickable(enabled = isEnabled, onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = highlighted,
            onCheckedChange = { onToggle() },
            enabled = isEnabled,
            colors = CheckboxDefaults.colors(
                checkedColor = LXPrimaryGreen,
                checkmarkColor = LXBackgroundBlack,
                uncheckedColor = LXTextSecondary
            )
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.library.name,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (row.isSupported) LXTextPrimary else LXTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val target = row.library.targetType?.displayName
            if (target != null) {
                Text(
                    text = "→ $target",
                    style = MaterialTheme.typography.labelMedium,
                    color = LXTextSecondary,
                    maxLines = 1
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = formatJellyfinLibrarySummary(row),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
            color = LXTextSecondary,
            maxLines = 2
        )
    }
}

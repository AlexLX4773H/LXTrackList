package com.lx.tracklist.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.lx.tracklist.data.model.UserProfile
import com.lx.tracklist.ui.components.ProfileAvatar
import com.lx.tracklist.ui.theme.LXBorder
import com.lx.tracklist.ui.theme.LXPrimaryGreen
import com.lx.tracklist.ui.theme.LXSurfaceBlack
import com.lx.tracklist.ui.theme.LXSurfaceElevated
import com.lx.tracklist.ui.theme.LXTextPrimary
import com.lx.tracklist.ui.theme.LXTextSecondary
import com.lx.tracklist.ui.theme.lxCardBorderWidth
import com.lx.tracklist.ui.theme.lxCardShape

private val ProfileRowShape = RoundedCornerShape(10.dp)
private val ProfileRowSpacing = 8.dp
private val ProfileRowMinHeight = 64.dp

/**
 * Settings → Profile Order: the order profiles appear in on the Switch Profile sheet. A profile
 * moves by dragging its handle or with its arrows; every move is saved at once.
 */
@Composable
internal fun ProfileOrderContent(
    profiles: List<UserProfile>,
    activeUserId: Long,
    onReorder: (List<Long>) -> Unit,
    onResetOrder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val spacingPx = with(LocalDensity.current) { ProfileRowSpacing.toPx() }

    // A drag gesture outlives recompositions, so everything it touches is read through stable state.
    val savedProfiles by rememberUpdatedState(profiles)
    val latestOnReorder by rememberUpdatedState(onReorder)

    // The list on screen. It follows the saved order and moves ahead of it while dragging.
    var order by remember { mutableStateOf(profiles) }
    var draggedId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val rowHeights = remember { mutableStateMapOf<Long, Int>() }

    LaunchedEffect(profiles) {
        if (draggedId == null) order = profiles
    }

    fun save(newOrder: List<UserProfile>) {
        order = newOrder
        val ids = newOrder.map { it.id }
        if (ids != savedProfiles.map { it.id }) latestOnReorder(ids)
    }

    fun endDrag() {
        draggedId = null
        dragOffset = 0f
        save(order)
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = LXSurfaceBlack),
            border = BorderStroke(lxCardBorderWidth(), LXBorder),
            shape = lxCardShape()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SwapVert, contentDescription = null, tint = LXPrimaryGreen)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Profile Order (${order.size})",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LXTextPrimary
                    )
                }

                Text(
                    text = if (order.size > 1) {
                        "This is the order profiles appear in when you switch profiles. Drag a profile by its handle, or use the arrows."
                    } else {
                        "You have one profile. Add more from the profile menu (tap your avatar), then set their order here."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = LXTextSecondary
                )

                Column(verticalArrangement = Arrangement.spacedBy(ProfileRowSpacing)) {
                    order.forEachIndexed { index, profile ->
                        key(profile.id) {
                            val isDragged = draggedId == profile.id
                            ProfileOrderRow(
                                profile = profile,
                                isActive = profile.id == activeUserId,
                                isDragged = isDragged,
                                canMoveUp = index > 0,
                                canMoveDown = index < order.lastIndex,
                                onMoveUp = { save(ProfileOrdering.moved(order, index, index - 1)) },
                                onMoveDown = { save(ProfileOrdering.moved(order, index, index + 1)) },
                                handleModifier = Modifier.pointerInput(profile.id) {
                                    detectDragGestures(
                                        onDragStart = {
                                            draggedId = profile.id
                                            dragOffset = 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                            val stepPx = (rowHeights[profile.id] ?: 0) + spacingPx
                                            val from = order.indexOfFirst { it.id == profile.id }
                                            val to = ProfileOrdering.dragTargetIndex(from, dragOffset, stepPx, order.lastIndex)
                                            if (from >= 0 && to != from) {
                                                order = ProfileOrdering.moved(order, from, to)
                                                dragOffset -= (to - from) * stepPx
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        },
                                        onDragEnd = { endDrag() },
                                        onDragCancel = { endDrag() }
                                    )
                                },
                                modifier = Modifier
                                    .onSizeChanged { rowHeights[profile.id] = it.height }
                                    .zIndex(if (isDragged) 1f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragged) dragOffset else 0f
                                        shadowElevation = if (isDragged) 8.dp.toPx() else 0f
                                        shape = ProfileRowShape
                                        clip = isDragged
                                    }
                            )
                        }
                    }
                }

                if (!ProfileOrdering.isCreationOrder(order)) {
                    TextButton(
                        onClick = onResetOrder,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(
                            Icons.Default.Restore,
                            contentDescription = null,
                            tint = LXPrimaryGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Reset to Creation Order",
                            style = MaterialTheme.typography.labelLarge,
                            color = LXPrimaryGreen
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileOrderRow(
    profile: UserProfile,
    isActive: Boolean,
    isDragged: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    handleModifier: Modifier,
    modifier: Modifier = Modifier
) {
    val arrowColors = IconButtonDefaults.iconButtonColors(
        contentColor = LXTextSecondary,
        disabledContentColor = LXTextSecondary.copy(alpha = 0.3f)
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ProfileRowMinHeight)
            .clip(ProfileRowShape)
            .background(LXSurfaceElevated)
            .border(1.dp, if (isDragged || isActive) LXPrimaryGreen else LXBorder, ProfileRowShape)
            .padding(start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = handleModifier.size(40.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.DragIndicator,
                contentDescription = "Drag ${profile.name} to Reorder",
                tint = if (isDragged) LXPrimaryGreen else LXTextSecondary
            )
        }

        ProfileAvatar(user = profile, size = 40.dp)

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    color = if (isActive) LXPrimaryGreen else LXTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!profile.passKey.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Passkey Protected",
                        tint = LXPrimaryGreen,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            if (isActive) {
                Text("Active Profile", style = MaterialTheme.typography.labelMedium, color = LXPrimaryGreen)
            }
        }

        IconButton(onClick = onMoveUp, enabled = canMoveUp, colors = arrowColors) {
            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move ${profile.name} Up")
        }
        IconButton(onClick = onMoveDown, enabled = canMoveDown, colors = arrowColors) {
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move ${profile.name} Down")
        }
    }
}

package com.lx.tracklist.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lx.tracklist.data.model.UserProfile
import com.lx.tracklist.ui.theme.contrastTextOn
import com.lx.tracklist.ui.theme.parseHexColor

/** A profile's round avatar: its picture, or its initial on its avatar color. */
@Composable
fun ProfileAvatar(
    user: UserProfile,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val avatarColor = parseHexColor(user.avatarColorHex)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(avatarColor)
            .border(1.5.dp, avatarColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!user.avatarImageUri.isNullOrBlank()) {
            AsyncImage(
                model = user.avatarImageUri,
                contentDescription = user.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .border(1.5.dp, avatarColor, CircleShape)
            )
        } else {
            Text(
                text = user.name.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = contrastTextOn(avatarColor)
            )
        }
    }
}

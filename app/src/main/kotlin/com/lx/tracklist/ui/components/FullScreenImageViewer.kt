package com.lx.tracklist.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.lx.tracklist.data.local.CoverImageDownloader
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal const val MIN_VIEWER_ZOOM = 1f
internal const val DOUBLE_TAP_VIEWER_ZOOM = 2.5f
internal const val MAX_VIEWER_ZOOM = 5f
internal const val MAX_VIEWER_BITMAP_SIDE_PX = 3072
internal const val MIN_VIEWER_BITMAP_SIDE_PX = 1024

internal data class ViewerTransform(
    val scale: Float = MIN_VIEWER_ZOOM,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
)

/**
 * Computes a bounded square decode target for Coil's [Scale.FIT] request so zoomed posters stay
 * sharp while staying below GPU texture and HWUI RecordingCanvas bitmap size limits.
 */
internal fun computeViewerDecodeSidePx(
    containerWidthPx: Int,
    containerHeightPx: Int,
    maxSidePx: Int = MAX_VIEWER_BITMAP_SIDE_PX,
    minSidePx: Int = MIN_VIEWER_BITMAP_SIDE_PX,
    zoomHeadroom: Int = 2
): Int {
    val safeMax = maxSidePx.coerceAtLeast(1)
    val safeMin = minSidePx.coerceIn(1, safeMax)
    val longest = maxOf(containerWidthPx, containerHeightPx).coerceAtLeast(0)
    if (longest == 0) return safeMin
    val desired = longest.toLong() * zoomHeadroom.coerceAtLeast(1).toLong()
    return desired.coerceIn(safeMin.toLong(), safeMax.toLong()).toInt()
}

/**
 * Computes the fitted image dimensions inside a container using [ContentScale.Fit] math.
 * Returns `(0f, 0f)` when any dimension is non-positive or non-finite.
 */
internal fun fittedImageDimensions(
    containerWidth: Float,
    containerHeight: Float,
    imageWidth: Float,
    imageHeight: Float
): Pair<Float, Float> {
    if (!containerWidth.isFinite() || !containerHeight.isFinite() ||
        !imageWidth.isFinite() || !imageHeight.isFinite() ||
        containerWidth <= 0f || containerHeight <= 0f ||
        imageWidth <= 0f || imageHeight <= 0f
    ) {
        return 0f to 0f
    }
    val fitScale = minOf(containerWidth / imageWidth, containerHeight / imageHeight)
    return (imageWidth * fitScale) to (imageHeight * fitScale)
}

/**
 * Clamps [transform] scale to `[MIN_VIEWER_ZOOM, MAX_VIEWER_ZOOM]` and clamps translation so the
 * displayed image can never be dragged past the viewport edges.
 */
internal fun clampViewerTransform(
    transform: ViewerTransform,
    containerWidth: Float,
    containerHeight: Float,
    imageWidth: Float = 0f,
    imageHeight: Float = 0f
): ViewerTransform {
    val safeScale = if (transform.scale.isFinite()) {
        transform.scale.coerceIn(MIN_VIEWER_ZOOM, MAX_VIEWER_ZOOM)
    } else {
        MIN_VIEWER_ZOOM
    }
    if (!containerWidth.isFinite() || !containerHeight.isFinite() ||
        containerWidth <= 0f || containerHeight <= 0f
    ) {
        return ViewerTransform(scale = safeScale, offsetX = 0f, offsetY = 0f)
    }

    val (fittedW, fittedH) = fittedImageDimensions(
        containerWidth = containerWidth,
        containerHeight = containerHeight,
        imageWidth = imageWidth,
        imageHeight = imageHeight
    )
    val baseW = if (fittedW > 0f) fittedW else containerWidth
    val baseH = if (fittedH > 0f) fittedH else containerHeight

    val maxOffsetX = maxOf(0f, (baseW * safeScale - containerWidth) / 2f)
    val maxOffsetY = maxOf(0f, (baseH * safeScale - containerHeight) / 2f)

    val safeX = if (transform.offsetX.isFinite()) transform.offsetX else 0f
    val safeY = if (transform.offsetY.isFinite()) transform.offsetY else 0f
    val clampedX = safeX.coerceIn(-maxOffsetX, maxOffsetX)
    val clampedY = safeY.coerceIn(-maxOffsetY, maxOffsetY)
    return ViewerTransform(
        scale = safeScale,
        offsetX = if (clampedX == 0f) 0f else clampedX,
        offsetY = if (clampedY == 0f) 0f else clampedY
    )
}

/**
 * Applies a pinch-zoom and pan delta anchored at [centroidX]/[centroidY] (in container pixels),
 * using center-pivoted `graphicsLayer` translation coordinates, and clamps the result.
 */
internal fun applyViewerPinchAndPan(
    current: ViewerTransform,
    centroidX: Float,
    centroidY: Float,
    panX: Float,
    panY: Float,
    zoomChange: Float,
    containerWidth: Float,
    containerHeight: Float,
    imageWidth: Float = 0f,
    imageHeight: Float = 0f
): ViewerTransform {
    val clampedCurrent = clampViewerTransform(
        current,
        containerWidth,
        containerHeight,
        imageWidth,
        imageHeight
    )
    val safeZoom = if (zoomChange.isFinite() && zoomChange > 0f) zoomChange else 1f
    val nextScale = (clampedCurrent.scale * safeZoom).coerceIn(MIN_VIEWER_ZOOM, MAX_VIEWER_ZOOM)
    val scaleRatio = nextScale / clampedCurrent.scale

    val centerX = containerWidth / 2f
    val centerY = containerHeight / 2f
    val centroidRelX = if (centroidX.isFinite()) centroidX - centerX else 0f
    val centroidRelY = if (centroidY.isFinite()) centroidY - centerY else 0f
    val safePanX = if (panX.isFinite()) panX else 0f
    val safePanY = if (panY.isFinite()) panY else 0f

    val nextOffsetX = centroidRelX + safePanX - (centroidRelX - clampedCurrent.offsetX) * scaleRatio
    val nextOffsetY = centroidRelY + safePanY - (centroidRelY - clampedCurrent.offsetY) * scaleRatio

    return clampViewerTransform(
        ViewerTransform(scale = nextScale, offsetX = nextOffsetX, offsetY = nextOffsetY),
        containerWidth = containerWidth,
        containerHeight = containerHeight,
        imageWidth = imageWidth,
        imageHeight = imageHeight
    )
}

/**
 * Toggles between fit ([MIN_VIEWER_ZOOM]) and [DOUBLE_TAP_VIEWER_ZOOM] centered on the tapped point.
 */
internal fun toggleViewerDoubleTapZoom(
    current: ViewerTransform,
    tapX: Float,
    tapY: Float,
    containerWidth: Float,
    containerHeight: Float,
    imageWidth: Float = 0f,
    imageHeight: Float = 0f
): ViewerTransform {
    if (current.scale > MIN_VIEWER_ZOOM + 0.05f) {
        return ViewerTransform()
    }
    return applyViewerPinchAndPan(
        current = ViewerTransform(),
        centroidX = tapX,
        centroidY = tapY,
        panX = 0f,
        panY = 0f,
        zoomChange = DOUBLE_TAP_VIEWER_ZOOM,
        containerWidth = containerWidth,
        containerHeight = containerHeight,
        imageWidth = imageWidth,
        imageHeight = imageHeight
    )
}

/**
 * Re-clamps zoom state when the viewport size changes (for example on rotation).
 */
internal fun reclampViewerOnSizeChange(
    current: ViewerTransform,
    newContainerWidth: Float,
    newContainerHeight: Float,
    imageWidth: Float = 0f,
    imageHeight: Float = 0f
): ViewerTransform {
    if (current.scale <= MIN_VIEWER_ZOOM + 0.05f) {
        return ViewerTransform()
    }
    return clampViewerTransform(
        transform = current,
        containerWidth = newContainerWidth,
        containerHeight = newContainerHeight,
        imageWidth = imageWidth,
        imageHeight = imageHeight
    )
}

internal fun lerpViewerTransform(
    start: ViewerTransform,
    end: ViewerTransform,
    fraction: Float
): ViewerTransform {
    val t = fraction.coerceIn(0f, 1f)
    return ViewerTransform(
        scale = start.scale + (end.scale - start.scale) * t,
        offsetX = start.offsetX + (end.offsetX - start.offsetX) * t,
        offsetY = start.offsetY + (end.offsetY - start.offsetY) * t
    )
}

/**
 * Truly full-screen, edge-to-edge black image viewer supporting pinch zoom, clamped panning,
 * double-tap zoom toggle, and long-press to trigger [onLongPress] without firing during zoom,
 * pan, or double tap. Single tap intentionally does nothing so it never conflicts with double tap.
 */
@Composable
fun FullScreenImageViewer(
    imageUri: String,
    contentDescription: String,
    onDismiss: () -> Unit,
    onLongPress: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            WindowCompat.setDecorFitsSystemWindows(window, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val attrs = window.attributes
                val desiredMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                if (attrs.layoutInDisplayCutoutMode != desiredMode) {
                    attrs.layoutInDisplayCutoutMode = desiredMode
                    window.attributes = attrs
                }
            }
            // Dialog windows lack this flag by default. Without it the system fills the bar areas with
            // black and ignores the colors below, which hides parts of a zoomed image.
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            @Suppress("DEPRECATION")
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    @Suppress("DEPRECATION")
                    window.isStatusBarContrastEnforced = false
                }
                window.isNavigationBarContrastEnforced = false
            }
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }

        val context = LocalContext.current
        val haptic = LocalHapticFeedback.current
        val scope = rememberCoroutineScope()

        val imageModel = remember(imageUri) {
            if (imageUri.trim().startsWith("data:image/", ignoreCase = true)) {
                CoverImageDownloader.decodeDataImageUri(imageUri) ?: imageUri
            } else {
                imageUri
            }
        }

        var transform by remember(imageUri) { mutableStateOf(ViewerTransform()) }
        var containerSize by remember { mutableStateOf(IntSize.Zero) }
        var imageIntrinsicSize by remember(imageUri) { mutableStateOf(Size.Zero) }
        var imageLoaded by remember(imageUri) { mutableStateOf(false) }
        var zoomAnimJob by remember { mutableStateOf<Job?>(null) }

        // Gesture callbacks read the state above directly: it is always current, even between frames,
        // and panning only redraws the graphics layer instead of recomposing the viewer.
        val currentOnLongPress by rememberUpdatedState(onLongPress)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clipToBounds()
        ) {
            val decodeSidePx = remember(constraints.maxWidth, constraints.maxHeight) {
                computeViewerDecodeSidePx(
                    containerWidthPx = constraints.maxWidth,
                    containerHeightPx = constraints.maxHeight
                )
            }
            val imageRequest = remember(imageModel, decodeSidePx, context) {
                ImageRequest.Builder(context)
                    .data(imageModel)
                    .size(decodeSidePx, decodeSidePx)
                    .scale(Scale.FIT)
                    .precision(Precision.INEXACT)
                    .crossfade(false)
                    .build()
            }

            // The image is fitted inside the safe area so bars and cutouts never cover it at 1x.
            // Zoomed content is not clipped here, so it still draws behind the bars.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .onSizeChanged { newSize ->
                        if (newSize != containerSize) {
                            zoomAnimJob?.cancel()
                            zoomAnimJob = null
                            containerSize = newSize
                            transform = reclampViewerOnSizeChange(
                                current = transform,
                                newContainerWidth = newSize.width.toFloat(),
                                newContainerHeight = newSize.height.toFloat(),
                                imageWidth = imageIntrinsicSize.width,
                                imageHeight = imageIntrinsicSize.height
                            )
                        }
                    }
                    .semantics {
                        if (imageLoaded) {
                            onLongClick(label = "Download cover image") {
                                currentOnLongPress()
                                true
                            }
                        }
                    }
                    .pointerInput(imageUri) {
                        detectViewerGestures(
                            canInteract = { imageLoaded },
                            onFirstDown = {
                                zoomAnimJob?.cancel()
                                zoomAnimJob = null
                            },
                            onTransform = { centroid, pan, zoom ->
                                val size = containerSize
                                val imgSize = imageIntrinsicSize
                                transform = applyViewerPinchAndPan(
                                    current = transform,
                                    centroidX = centroid.x,
                                    centroidY = centroid.y,
                                    panX = pan.x,
                                    panY = pan.y,
                                    zoomChange = zoom,
                                    containerWidth = size.width.toFloat(),
                                    containerHeight = size.height.toFloat(),
                                    imageWidth = imgSize.width,
                                    imageHeight = imgSize.height
                                )
                            },
                            onDoubleTap = { tapPos ->
                                val size = containerSize
                                val imgSize = imageIntrinsicSize
                                val start = transform
                                val target = toggleViewerDoubleTapZoom(
                                    current = start,
                                    tapX = tapPos.x,
                                    tapY = tapPos.y,
                                    containerWidth = size.width.toFloat(),
                                    containerHeight = size.height.toFloat(),
                                    imageWidth = imgSize.width,
                                    imageHeight = imgSize.height
                                )
                                zoomAnimJob?.cancel()
                                zoomAnimJob = scope.launch {
                                    val progress = Animatable(0f)
                                    progress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(
                                            durationMillis = 200,
                                            easing = FastOutSlowInEasing
                                        )
                                    ) {
                                        val latestSize = containerSize
                                        val latestImg = imageIntrinsicSize
                                        transform = clampViewerTransform(
                                            transform = lerpViewerTransform(start, target, value),
                                            containerWidth = latestSize.width.toFloat(),
                                            containerHeight = latestSize.height.toFloat(),
                                            imageWidth = latestImg.width,
                                            imageHeight = latestImg.height
                                        )
                                    }
                                }
                            },
                            onLongPress = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnLongPress()
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                SubcomposeAsyncImage(
                    model = imageRequest,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Fit,
                    onLoading = { imageLoaded = false },
                    onError = { imageLoaded = false },
                    onSuccess = { state ->
                        val drawable = state.result.drawable
                        val nextImgSize = Size(
                            drawable.intrinsicWidth.coerceAtLeast(0).toFloat(),
                            drawable.intrinsicHeight.coerceAtLeast(0).toFloat()
                        )
                        imageIntrinsicSize = nextImgSize
                        imageLoaded = true
                        if (containerSize.width > 0 && containerSize.height > 0) {
                            transform = clampViewerTransform(
                                transform = transform,
                                containerWidth = containerSize.width.toFloat(),
                                containerHeight = containerSize.height.toFloat(),
                                imageWidth = nextImgSize.width,
                                imageHeight = nextImgSize.height
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = transform.scale
                            scaleY = transform.scale
                            translationX = transform.offsetX
                            translationY = transform.offsetY
                        },
                    loading = {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = Color.White.copy(alpha = 0.85f))
                        }
                    },
                    error = {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.BrokenImage,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "Couldn't load image",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    },
                    success = { SubcomposeAsyncImageContent() }
                )
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                    )
                    .padding(12.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close full-screen image viewer",
                    tint = Color.White
                )
            }
        }
    }
}

private suspend fun PointerInputScope.detectViewerGestures(
    canInteract: () -> Boolean,
    onFirstDown: () -> Unit,
    onTransform: (centroid: Offset, pan: Offset, zoom: Float) -> Unit,
    onDoubleTap: (position: Offset) -> Unit,
    onLongPress: () -> Unit
) {
    val touchSlop = viewConfiguration.touchSlop
    val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis
    val doubleTapTimeoutMs = viewConfiguration.doubleTapTimeoutMillis
    val doubleTapSlop = touchSlop * 2f

    var lastTapUpTimeMs: Long? = null
    var lastTapPos: Offset = Offset.Zero

    awaitEachGesture {
        val firstDown = awaitFirstDown(requireUnconsumed = false)
        if (!canInteract()) {
            return@awaitEachGesture
        }
        onFirstDown()

        val downTimeMs = firstDown.uptimeMillis
        val downPos = firstDown.position
        val prevTapUpTime = lastTapUpTimeMs
        val isPotentialDoubleTap = prevTapUpTime != null &&
            (downTimeMs - prevTapUpTime) in 0..doubleTapTimeoutMs &&
            (downPos - lastTapPos).getDistance() <= doubleTapSlop

        var multiTouchSeen = false
        var movedPastSlop = false
        var upTimeMs: Long? = null
        var canceled = false

        val beforeTimeout: Boolean? = if (!isPotentialDoubleTap) {
            withTimeoutOrNull(longPressTimeoutMs) {
                var releasedEarly: Boolean? = null
                while (releasedEarly == null) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) {
                        val upChange = event.changes.firstOrNull { it.id == firstDown.id }
                        canceled = upChange == null || upChange.isConsumed
                        if (!canceled && (upChange!!.position - downPos).getDistance() > touchSlop) {
                            movedPastSlop = true
                            lastTapUpTimeMs = null
                            dispatchReleasePan(event, onTransform)
                        }
                        upTimeMs = upChange?.uptimeMillis
                        releasedEarly = true
                    } else if (pressed.size >= 2) {
                        multiTouchSeen = true
                        lastTapUpTimeMs = null
                        dispatchTransform(event, onTransform)
                        releasedEarly = false
                    } else {
                        val active = pressed.first()
                        if ((active.position - downPos).getDistance() > touchSlop) {
                            movedPastSlop = true
                            lastTapUpTimeMs = null
                            dispatchTransform(event, onTransform)
                            releasedEarly = false
                        }
                    }
                }
                releasedEarly
            }
        } else {
            null
        }

        if (beforeTimeout == null && !isPotentialDoubleTap) {
            // Finger stayed stationary past long-press timeout without a second finger.
            lastTapUpTimeMs = null
            onLongPress()
            do {
                val event = awaitPointerEvent()
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
            return@awaitEachGesture
        }

        if (beforeTimeout == true) {
            if (!canceled && !multiTouchSeen && !movedPastSlop && upTimeMs != null) {
                lastTapUpTimeMs = upTimeMs
                lastTapPos = downPos
            }
            return@awaitEachGesture
        }

        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) {
                val release = event.changes.firstOrNull { it.id == firstDown.id }
                val releaseTime = release?.uptimeMillis
                if (release != null && (release.position - downPos).getDistance() > touchSlop) {
                    movedPastSlop = true
                    lastTapUpTimeMs = null
                }
                if (multiTouchSeen || movedPastSlop) {
                    dispatchReleasePan(event, onTransform)
                }
                val shortTap = releaseTime != null && (releaseTime - downTimeMs) < longPressTimeoutMs
                if (isPotentialDoubleTap && !multiTouchSeen && !movedPastSlop && shortTap) {
                    lastTapUpTimeMs = null
                    onDoubleTap(downPos)
                } else if (isPotentialDoubleTap && !multiTouchSeen && !movedPastSlop) {
                    lastTapUpTimeMs = null
                }
                break
            }
            if (pressed.size >= 2) {
                multiTouchSeen = true
                lastTapUpTimeMs = null
            } else if (!movedPastSlop && (pressed.first().position - downPos).getDistance() > touchSlop) {
                movedPastSlop = true
                lastTapUpTimeMs = null
            }
            if (multiTouchSeen || movedPastSlop) {
                dispatchTransform(event, onTransform)
            }
        }
    }
}

private fun dispatchTransform(
    event: PointerEvent,
    onTransform: (centroid: Offset, pan: Offset, zoom: Float) -> Unit
) {
    val zoom = event.calculateZoom()
    val pan = event.calculatePan()
    val centroid = event.calculateCentroid(useCurrent = true)
    if ((zoom != 1f || pan != Offset.Zero) && centroid != Offset.Unspecified) {
        onTransform(centroid, pan, zoom)
    }
    event.changes.forEach { it.consume() }
}

/**
 * Applies the movement carried by the event that lifts the last finger. `calculatePan` ignores
 * lifted pointers, which would drop the end of a fast drag.
 */
private fun dispatchReleasePan(
    event: PointerEvent,
    onTransform: (centroid: Offset, pan: Offset, zoom: Float) -> Unit
) {
    val released = event.changes.singleOrNull()?.takeIf { !it.isConsumed } ?: return
    val pan = released.position - released.previousPosition
    if (pan != Offset.Zero) {
        onTransform(released.position, pan, 1f)
    }
    released.consume()
}

/**
 * Shared confirmation prompt and runtime storage-permission flow for downloading a cover image.
 * Place after any [FullScreenImageViewer] in the composition so the confirmation dialog renders
 * above the full-screen viewer window.
 */
@Composable
fun CoverImageDownloadDialogHost(
    visible: Boolean,
    coverUri: String?,
    entryTitle: String?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val currentCoverUri by rememberUpdatedState(coverUri)
    val currentTitle by rememberUpdatedState(entryTitle)

    var pendingPermissionDownload by rememberSaveable { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }

    fun startDownload() {
        val uri = currentCoverUri?.trim()?.takeIf { it.isNotEmpty() } ?: return
        if (isDownloading) return
        isDownloading = true
        val titleSnapshot = currentTitle
        scope.launch {
            try {
                val result = CoverImageDownloader.saveCoverImage(
                    context = appContext,
                    coverUri = uri,
                    entryTitle = titleSnapshot
                )
                result.onSuccess { saved ->
                    Toast.makeText(
                        appContext,
                        "Saved to ${saved.displayLocation}",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(
                        appContext,
                        "Failed to save image: ${err.message ?: "Unknown error"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                isDownloading = false
            }
        }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val shouldContinue = pendingPermissionDownload
        pendingPermissionDownload = false
        if (!shouldContinue) return@rememberLauncherForActivityResult
        if (granted) {
            startDownload()
        } else {
            Toast.makeText(
                appContext,
                "Storage permission is required to save images",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    if (visible && !currentCoverUri.isNullOrBlank()) {
        LXConfirmDialog(
            title = "Download image?",
            message = "Save this cover image to ${CoverImageDownloader.DISPLAY_FOLDER_PATH}.",
            confirmText = "Download",
            onConfirm = {
                onDismiss()
                if (isDownloading) return@LXConfirmDialog
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    val granted = ContextCompat.checkSelfPermission(
                        appContext,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        pendingPermissionDownload = true
                        storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        return@LXConfirmDialog
                    }
                }
                startDownload()
            },
            onDismiss = onDismiss
        )
    }
}

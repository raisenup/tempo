package com.raisen.tempo.feature.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.raisen.tempo.domain.model.PlaybackPhase
import com.raisen.tempo.feature.tempo.PlayerUiModel
import com.raisen.tempo.ui.theme.TempoBg
import com.raisen.tempo.ui.theme.TempoFocusAccent
import com.raisen.tempo.ui.theme.TempoIdleAccent
import com.raisen.tempo.ui.theme.TempoLagAccent
import com.raisen.tempo.ui.theme.TempoOnSurface
import com.raisen.tempo.ui.theme.TempoOnSurfaceMuted
import com.raisen.tempo.ui.theme.TempoOutline
import com.raisen.tempo.ui.theme.TempoSurface
import com.raisen.tempo.ui.theme.TempoSurfaceVariant
import kotlinx.coroutines.isActive

private val VinylBaseDark = Color(0xFF101217)
private val VinylRimDark = Color(0xFF1E222B)
private val VinylSpindleDark = Color(0xFF0A0B0E)

@Composable
fun PlayerScreen(
    player: PlayerUiModel,
    onPlayOrResume: () -> Unit,
    onPause: () -> Unit,
    onStopSession: () -> Unit,
    onNextTrack: () -> Unit,
    onSkipTrack: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val resolvedVinylTarget = player.vinylAccentColorArgb?.let { Color(it) } ?: TempoFocusAccent
    val vinylAccent by animateColorAsState(
        targetValue = resolvedVinylTarget,
        animationSpec = tween(durationMillis = 320),
        label = "vinyl-accent"
    )

    val (phaseLabel, phaseAccent) = when (player.phase) {
        PlaybackPhase.STOPPED -> "READY" to TempoOnSurfaceMuted
        PlaybackPhase.FOCUSING -> "FOCUS" to vinylAccent
        PlaybackPhase.LAGGING -> "LAG" to TempoLagAccent
        PlaybackPhase.IDLE -> "IDLE" to TempoIdleAccent
    }

    val ringColor = when (player.phase) {
        PlaybackPhase.LAGGING -> TempoLagAccent
        PlaybackPhase.IDLE -> TempoIdleAccent
        PlaybackPhase.FOCUSING -> vinylAccent
        PlaybackPhase.STOPPED -> vinylAccent.copy(alpha = 0.35f)
    }

    val timerColor = when (player.phase) {
        PlaybackPhase.LAGGING -> TempoLagAccent
        PlaybackPhase.IDLE -> TempoIdleAccent
        PlaybackPhase.FOCUSING, PlaybackPhase.STOPPED -> TempoOnSurface
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        PlayerTopHeader(onOpenSettings = onOpenSettings)

        Spacer(modifier = Modifier.height(10.dp))

        UpNextBanner(
            upNextTitle = player.upNextTitle,
            upNextDurationLabel = player.upNextDurationLabel,
            accentColor = vinylAccent,
            onClick = onOpenQueue
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Track title & category neatly framing the centerpiece deck
            Text(
                text = player.activeTaskTitle ?: "No active track",
                style = MaterialTheme.typography.headlineSmall,
                color = TempoOnSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Fixed-height category slot prevents the vinyl deck from jumping on Play / Stop
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp),
                contentAlignment = Alignment.Center
            ) {
                if (player.activeTaskCategory != null) {
                    val categoryAccent = player.activeTaskCategoryColorArgb?.let { Color(it) }
                        ?: TempoOnSurfaceMuted
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(categoryAccent)
                        )
                        Text(
                            text = player.activeTaskCategory,
                            style = MaterialTheme.typography.labelLarge,
                            color = categoryAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Unified centered Vinyl Deck: spinning disc + integrated center dial + docked controls
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(348.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                SpinningVinylWithCenterDial(
                    isSpinning = player.isSpinning,
                    progressFraction = if (player.phase == PlaybackPhase.LAGGING) 1f else player.progressFraction,
                    labelColor = vinylAccent,
                    progressRingColor = ringColor,
                    trackRingColor = TempoOutline.copy(alpha = 0.5f),
                    phaseLabel = phaseLabel,
                    phaseAccent = phaseAccent,
                    primaryTimerText = player.primaryTimerText,
                    timerColor = timerColor,
                    modifier = Modifier.size(296.dp)
                )

                DockedControlsPill(
                    canPlayOrResume = player.canPlayOrResume,
                    canPause = player.canPause,
                    canStopSession = player.canStopSession,
                    canNextTrack = player.canNextTrack,
                    canSkipTrack = player.canSkipTrack,
                    phase = player.phase,
                    accentColor = vinylAccent,
                    onPlayOrResume = onPlayOrResume,
                    onPause = onPause,
                    onStopSession = onStopSession,
                    onNextTrack = onNextTrack,
                    onSkipTrack = onSkipTrack,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
                contentAlignment = Alignment.Center
            ) {
                if (player.secondaryTimerText != null) {
                    Text(
                        text = player.secondaryTimerText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TempoOnSurfaceMuted,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Fixed-height footer slot keeps layout completely stationary when hint or CTA toggles
            val stopHintAlpha by animateFloatAsState(
                targetValue = if (player.canStopSession) 0.72f else 0f,
                animationSpec = tween(durationMillis = 180),
                label = "stop-hint-alpha"
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                contentAlignment = Alignment.Center
            ) {
                if (player.phase == PlaybackPhase.STOPPED && !player.canPlayOrResume) {
                    OutlinedButton(
                        onClick = onOpenQueue,
                        border = BorderStroke(1.dp, TempoOutline)
                    ) {
                        Text("Open Queue", color = TempoOnSurface)
                    }
                } else {
                    val holdActionLabel = if (player.phase == PlaybackPhase.IDLE) "Play" else "Pause"
                    Text(
                        text = "Hold $holdActionLabel to stop session",
                        style = MaterialTheme.typography.labelSmall,
                        color = TempoOnSurfaceMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.alpha(stopHintAlpha)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerTopHeader(
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "tempo",
            style = MaterialTheme.typography.titleLarge,
            color = TempoOnSurface
        )
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(38.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = "Settings",
                tint = TempoOnSurfaceMuted,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun UpNextBanner(
    upNextTitle: String?,
    upNextDurationLabel: String?,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        color = TempoSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, TempoOutline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = null,
                tint = if (upNextTitle != null) accentColor else TempoOnSurfaceMuted,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "UP NEXT",
                    style = MaterialTheme.typography.labelSmall,
                    color = TempoOnSurfaceMuted
                )
                Text(
                    text = upNextTitle ?: "Queue finished",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TempoOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (upNextDurationLabel != null) {
                Surface(
                    color = TempoSurfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = upNextDurationLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = TempoOnSurfaceMuted,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SpinningVinylWithCenterDial(
    isSpinning: Boolean,
    progressFraction: Float,
    labelColor: Color,
    progressRingColor: Color,
    trackRingColor: Color,
    phaseLabel: String,
    phaseAccent: Color,
    primaryTimerText: String,
    timerColor: Color,
    modifier: Modifier = Modifier
) {
    val rotation = remember { Animatable(0f) }
    var hasSpun by remember { mutableStateOf(false) }

    LaunchedEffect(isSpinning) {
        if (isSpinning) {
            hasSpun = true
            while (isActive) {
                val startAngle = rotation.value % 360f
                rotation.snapTo(startAngle)
                rotation.animateTo(
                    targetValue = startAngle + 360f,
                    animationSpec = tween(durationMillis = 7_500, easing = LinearEasing)
                )
            }
        } else if (hasSpun) {
            val startAngle = rotation.value % 360f
            rotation.snapTo(startAngle)
            rotation.animateTo(
                targetValue = startAngle + 14f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
            )
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 300),
        label = "vinyl-progress"
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // Outer progress ring around the platter
        Canvas(modifier = Modifier.fillMaxSize()) {
            val ringStrokePx = 5.dp.toPx()
            val inset = ringStrokePx / 2f
            val arcSize = Size(size.width - ringStrokePx, size.height - ringStrokePx)

            drawArc(
                color = trackRingColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = ringStrokePx)
            )

            if (animatedProgress > 0.002f) {
                drawArc(
                    color = progressRingColor,
                    startAngle = -90f,
                    sweepAngle = animatedProgress * 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = ringStrokePx, cap = StrokeCap.Round)
                )
            }
        }

        // Spinning grooved vinyl platter + colored center label rim
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(11.dp)
                .graphicsLayer { rotationZ = rotation.value }
        ) {
            val radius = size.minDimension / 2f
            val centerOffset = Offset(size.width / 2f, size.height / 2f)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(VinylRimDark, VinylBaseDark, VinylSpindleDark),
                    center = centerOffset,
                    radius = radius
                ),
                radius = radius,
                center = centerOffset
            )

            drawCircle(
                brush = Brush.sweepGradient(
                    colorStops = arrayOf(
                        0.00f to Color.Transparent,
                        0.12f to Color.White.copy(alpha = 0.12f),
                        0.24f to Color.Transparent,
                        0.50f to Color.Transparent,
                        0.62f to Color.White.copy(alpha = 0.09f),
                        0.74f to Color.Transparent,
                        1.00f to Color.Transparent
                    ),
                    center = centerOffset
                ),
                radius = radius * 0.97f,
                center = centerOffset
            )

            val grooveStrokePx = 1.dp.toPx()
            val grooveFractions = listOf(0.58f, 0.63f, 0.68f, 0.73f, 0.78f, 0.83f, 0.88f, 0.93f)
            grooveFractions.forEachIndexed { index, fraction ->
                val grooveAlpha = if (index % 2 == 0) 0.14f else 0.07f
                drawCircle(
                    color = Color.White.copy(alpha = grooveAlpha),
                    radius = radius * fraction,
                    center = centerOffset,
                    style = Stroke(width = grooveStrokePx)
                )
            }

            drawCircle(
                color = Color.White.copy(alpha = 0.16f),
                radius = radius - grooveStrokePx,
                center = centerOffset,
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Colored vinyl center label ("яблучко") surrounding the stationary timer dial
            val labelRadius = radius * 0.52f
            drawCircle(
                color = labelColor,
                radius = labelRadius,
                center = centerOffset
            )

            // Subtle rotating notch on the colored label rim so rotation is crisp and tactile
            drawLine(
                color = VinylSpindleDark.copy(alpha = 0.7f),
                start = Offset(centerOffset.x, centerOffset.y - labelRadius * 0.84f),
                end = Offset(centerOffset.x, centerOffset.y - labelRadius * 0.97f),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Stationary crisp center dial inside the vinyl's label
        Surface(
            modifier = Modifier.size(124.dp),
            shape = CircleShape,
            color = TempoSurface.copy(alpha = 0.96f),
            border = BorderStroke(1.5.dp, labelColor.copy(alpha = 0.55f)),
            shadowElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = phaseLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = phaseAccent,
                    letterSpacing = 1.2.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = primaryTimerText,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = if (primaryTimerText.length >= 7) 22.sp else 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = timerColor,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DockedControlsPill(
    canPlayOrResume: Boolean,
    canPause: Boolean,
    canStopSession: Boolean,
    canNextTrack: Boolean,
    canSkipTrack: Boolean,
    phase: PlaybackPhase,
    accentColor: Color,
    onPlayOrResume: () -> Unit,
    onPause: () -> Unit,
    onStopSession: () -> Unit,
    onNextTrack: () -> Unit,
    onSkipTrack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPlaying = phase == PlaybackPhase.FOCUSING || phase == PlaybackPhase.LAGGING
    val isPrimaryEnabled = if (isPlaying) canPause else canPlayOrResume
    val haptic = LocalHapticFeedback.current
    val primaryContainerColor = when {
        !isPrimaryEnabled && !canStopSession -> TempoSurfaceVariant
        phase == PlaybackPhase.LAGGING -> TempoLagAccent
        else -> accentColor
    }
    val primaryContentColor = if (!isPrimaryEnabled && !canStopSession) {
        TempoOnSurfaceMuted.copy(alpha = 0.5f)
    } else {
        TempoBg
    }

    Surface(
        modifier = modifier,
        color = TempoSurface,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, TempoOutline),
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = onNextTrack,
                enabled = canNextTrack,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                modifier = Modifier.height(54.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = TempoSurfaceVariant,
                    contentColor = TempoOnSurface
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Complete block",
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text(
                    text = "Done",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }

            Surface(
                shape = CircleShape,
                color = primaryContainerColor,
                contentColor = primaryContentColor,
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        enabled = isPrimaryEnabled || canStopSession,
                        role = Role.Button,
                        onClickLabel = if (isPlaying) "Pause" else "Play",
                        onLongClickLabel = if (canStopSession) "Stop session" else null,
                        onClick = {
                            if (isPlaying) {
                                if (canPause) onPause()
                            } else if (canPlayOrResume) {
                                onPlayOrResume()
                            }
                        },
                        onLongClick = if (canStopSession) {
                            {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStopSession()
                            }
                        } else {
                            null
                        }
                    )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            FilledTonalButton(
                onClick = onSkipTrack,
                enabled = canSkipTrack,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                modifier = Modifier.height(54.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = TempoSurfaceVariant,
                    contentColor = TempoOnSurface
                )
            ) {
                Text(
                    text = "Skip",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Skip to next block",
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

package com.alqercity.wirelessreceive.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.alqercity.wirelessreceive.ui.theme.LocalSemanticColors
import com.example.R

/**
 * Hardware-accelerated soft puffed 3D surface with layered bottom-right drop shadows
 * and subtle top-left specular bevel highlight.
 */
@Composable
fun Modifier.raisedSoftSurface(
    cornerRadius: Dp = 26.dp,
    surfaceColor: Color = MaterialTheme.colorScheme.surface,
    shadowColor: Color = LocalSemanticColors.current.shadow,
    highlightColor: Color = LocalSemanticColors.current.highlight,
    elevation: Dp = 8.dp,
    isDark: Boolean = LocalSemanticColors.current.isDark
): Modifier = this.drawBehind {
    val cr = cornerRadius.toPx()
    val elev = elevation.toPx()

    // Layered soft outer drop shadows (bottom-right) for plump depth
    val shadowLayers = if (isDark) {
        listOf(0.55f to 1.0f, 0.36f to 0.72f, 0.20f to 0.46f)
    } else {
        listOf(0.30f to 1.0f, 0.22f to 0.68f, 0.14f to 0.40f)
    }
    for ((alpha, scale) in shadowLayers) {
        val spread = elev * scale * 0.45f
        val offX = elev * scale * 0.32f
        val offY = elev * scale * 0.56f
        drawRoundRect(
            color = shadowColor.copy(alpha = alpha),
            topLeft = Offset(offX - spread * 0.5f, offY - spread * 0.35f),
            size = Size(size.width + spread, size.height + spread * 0.85f),
            cornerRadius = CornerRadius(cr + spread * 0.4f, cr + spread * 0.4f)
        )
    }

    // Soft top-left ambient lift halo
    val liftAlpha = if (isDark) 0.28f else 0.72f
    val liftOff = elev * 0.24f
    drawRoundRect(
        color = highlightColor.copy(alpha = liftAlpha),
        topLeft = Offset(-liftOff * 0.65f, -liftOff),
        size = Size(size.width + liftOff * 0.3f, size.height + liftOff * 0.3f),
        cornerRadius = CornerRadius(cr, cr)
    )

    // Main puffed body with gentle top-left to bottom-right dimensional sheen
    val bodyBrush = Brush.linearGradient(
        colors = listOf(
            surfaceColor,
            surfaceColor.copy(alpha = if (isDark) 0.96f else 0.98f)
        ),
        start = Offset.Zero,
        end = Offset(size.width, size.height)
    )
    drawRoundRect(
        brush = bodyBrush,
        topLeft = Offset.Zero,
        size = size,
        cornerRadius = CornerRadius(cr, cr)
    )

    // Inner specular highlight rim (top-left bright -> bottom-right soft shade)
    val bevelBrush = Brush.linearGradient(
        colors = listOf(
            highlightColor.copy(alpha = if (isDark) 0.45f else 0.92f),
            Color.Transparent,
            shadowColor.copy(alpha = if (isDark) 0.45f else 0.28f)
        ),
        start = Offset.Zero,
        end = Offset(size.width, size.height)
    )
    val strokeW = 1.6.dp.toPx()
    drawRoundRect(
        brush = bevelBrush,
        topLeft = Offset(strokeW / 2f, strokeW / 2f),
        size = Size(size.width - strokeW, size.height - strokeW),
        cornerRadius = CornerRadius(cr - strokeW / 2f, cr - strokeW / 2f),
        style = Stroke(width = strokeW)
    )
}

/**
 * Recessed soft inner well for PIN readouts, path displays, icon chips, and tracks.
 */
@Composable
fun Modifier.recessedSoftWell(
    cornerRadius: Dp = 18.dp,
    wellColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    shadowColor: Color = LocalSemanticColors.current.shadow,
    highlightColor: Color = LocalSemanticColors.current.highlight,
    isDark: Boolean = LocalSemanticColors.current.isDark
): Modifier = this.drawBehind {
    val cr = cornerRadius.toPx()
    drawRoundRect(
        color = wellColor,
        topLeft = Offset.Zero,
        size = size,
        cornerRadius = CornerRadius(cr, cr)
    )

    // Soft inner shadow top-left -> bright rim bottom-right creates pressed-in depth
    val innerRim = Brush.linearGradient(
        colors = listOf(
            shadowColor.copy(alpha = if (isDark) 0.72f else 0.50f),
            shadowColor.copy(alpha = if (isDark) 0.25f else 0.14f),
            highlightColor.copy(alpha = if (isDark) 0.28f else 0.85f)
        ),
        start = Offset.Zero,
        end = Offset(size.width, size.height)
    )
    val strokeW = 1.8.dp.toPx()
    drawRoundRect(
        brush = innerRim,
        topLeft = Offset(strokeW / 2f, strokeW / 2f),
        size = Size(size.width - strokeW, size.height - strokeW),
        cornerRadius = CornerRadius(cr - strokeW / 2f, cr - strokeW / 2f),
        style = Stroke(width = strokeW)
    )
}

@Composable
fun FixedScreenHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val semantic = LocalSemanticColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(color = Color.Transparent)
            }
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    content = trailing
                )
            }
            // Subtle soft bottom depth fade instead of a flat hard hairline
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                semantic.shadow.copy(alpha = if (semantic.isDark) 0.35f else 0.22f),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
    }
}

@Composable
fun SafetyNoticeBanner(modifier: Modifier = Modifier) {
    val semantic = LocalSemanticColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .raisedSoftSurface(
                cornerRadius = 20.dp,
                surfaceColor = semantic.warningBg,
                elevation = 5.dp
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .recessedSoftWell(
                        cornerRadius = 12.dp,
                        wellColor = semantic.warningInk.copy(alpha = 0.12f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = stringResource(R.string.security_warning),
                    tint = semantic.warningInk,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.security_warning),
                style = MaterialTheme.typography.labelLarge,
                color = semantic.warningInk
            )
        }
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .raisedSoftSurface(cornerRadius = 26.dp, elevation = 8.dp)
            .clip(RoundedCornerShape(26.dp))
    ) {
        content()
    }
}

@Composable
fun SoftIconBadge(
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    cornerRadius: Dp = 16.dp,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    raised: Boolean = false,
    content: @Composable () -> Unit
) {
    val shapeMod = if (raised) {
        modifier
            .size(size)
            .raisedSoftSurface(
                cornerRadius = cornerRadius,
                surfaceColor = backgroundColor,
                elevation = 5.dp
            )
    } else {
        modifier
            .size(size)
            .recessedSoftWell(
                cornerRadius = cornerRadius,
                wellColor = backgroundColor
            )
    }
    Box(
        modifier = shapeMod,
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
fun SoftInsetWell(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .recessedSoftWell(
                cornerRadius = cornerRadius,
                wellColor = backgroundColor
            )
            .clip(RoundedCornerShape(cornerRadius))
    ) {
        content()
    }
}

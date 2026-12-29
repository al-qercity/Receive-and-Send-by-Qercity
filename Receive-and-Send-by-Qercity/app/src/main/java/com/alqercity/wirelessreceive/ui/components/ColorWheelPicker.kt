package com.alqercity.wirelessreceive.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alqercity.wirelessreceive.ui.theme.AccentPresets
import com.alqercity.wirelessreceive.ui.theme.DarkInk
import com.alqercity.wirelessreceive.ui.theme.JetBrainsMonoFamily
import com.alqercity.wirelessreceive.ui.theme.LightInk
import com.alqercity.wirelessreceive.ui.theme.LocalSemanticColors
import com.alqercity.wirelessreceive.util.Formatters
import com.example.R

/**
 * Accent color picker with raised preset chips (starting with #FFD400) and a scrollable
 * hue track inside a soft recessed frame:
 * - Horizontal swipe scrolls smoothly through the spectrum
 * - Tap picks a color instantly
 * - Hold then drag fine-tunes hue continuously
 */
@Composable
fun AccentColorPicker(
    selectedColorArgb: Int,
    onColorSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalSemanticColors.current
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()
    var isHolding by remember { mutableStateOf(false) }

    val hsv = remember(selectedColorArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(selectedColorArgb, it) }
    }
    var activeHue by remember(selectedColorArgb) { mutableFloatStateOf(hsv[0]) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.accent_presets_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Box(
                modifier = Modifier.raisedSoftSurface(
                    cornerRadius = 12.dp,
                    surfaceColor = Color(selectedColorArgb),
                    shadowColor = Color(selectedColorArgb),
                    highlightColor = Color.White,
                    elevation = 4.dp,
                    isDark = false
                )
            ) {
                Text(
                    text = Formatters.toHexColor(selectedColorArgb),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = if (Color(selectedColorArgb).luminance() > 0.42f) LightInk else DarkInk,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Raised circular preset chips (48dp touch targets)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AccentPresets.forEachIndexed { index, colorArgb ->
                val color = Color(colorArgb)
                val isSelected = (colorArgb and 0xFFFFFF) == (selectedColorArgb and 0xFFFFFF)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .testTag("accent_preset_$index")
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onColorSelected(colorArgb)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isSelected) 38.dp else 34.dp)
                            .raisedSoftSurface(
                                cornerRadius = 19.dp,
                                surfaceColor = color,
                                shadowColor = if (isSelected) color else semantic.shadow,
                                highlightColor = Color.White,
                                elevation = if (isSelected) 6.dp else 3.dp,
                                isDark = false
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Selected color ${Formatters.toHexColor(colorArgb)}",
                                tint = if (color.luminance() > 0.42f) LightInk else DarkInk,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Scrollable hue ribbon inside a soft recessed frame
        val wheelWidth = 640.dp
        val hueColors = remember {
            List(13) { i -> Color.hsv((i * 30f).coerceAtMost(360f), 0.92f, 0.98f) }
        }
        val spectrumBrush = remember(hueColors) { Brush.horizontalGradient(hueColors) }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .recessedSoftWell(cornerRadius = 22.dp)
                .padding(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .horizontalScroll(scrollState, enabled = !isHolding)
                    .testTag("color_wheel_picker")
            ) {
                Canvas(
                    modifier = Modifier
                        .width(wheelWidth)
                        .height(54.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val hue = ((offset.x / size.width.toFloat()).coerceIn(0f, 1f)) * 359f
                                activeHue = hue
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onColorSelected(AndroidColor.HSVToColor(floatArrayOf(hue, 0.92f, 0.98f)))
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset ->
                                    isHolding = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val hue = ((offset.x / size.width.toFloat()).coerceIn(0f, 1f)) * 359f
                                    activeHue = hue
                                    onColorSelected(AndroidColor.HSVToColor(floatArrayOf(hue, 0.92f, 0.98f)))
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val hue = ((change.position.x / size.width.toFloat()).coerceIn(0f, 1f)) * 359f
                                    activeHue = hue
                                    onColorSelected(AndroidColor.HSVToColor(floatArrayOf(hue, 0.92f, 0.98f)))
                                },
                                onDragEnd = { isHolding = false },
                                onDragCancel = { isHolding = false }
                            )
                        }
                ) {
                    drawRoundRect(
                        brush = spectrumBrush,
                        cornerRadius = CornerRadius(15.dp.toPx(), 15.dp.toPx())
                    )

                    // Soft top gloss sheen across hue track
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.45f
                        ),
                        cornerRadius = CornerRadius(15.dp.toPx(), 15.dp.toPx())
                    )

                    // Subtle degree ticks for tactile precision
                    val tickCount = 36
                    for (i in 1 until tickCount) {
                        val x = (size.width / tickCount) * i
                        val isMajor = i % 3 == 0
                        val tickHeight = if (isMajor) 12.dp.toPx() else 6.dp.toPx()
                        drawLine(
                            color = Color.Black.copy(alpha = if (isMajor) 0.24f else 0.12f),
                            start = Offset(x, size.height - tickHeight),
                            end = Offset(x, size.height),
                            strokeWidth = 1.5.dp.toPx()
                        )
                    }

                    // Puffy raised hue indicator handle
                    val indicatorX = (activeHue / 360f).coerceIn(0f, 1f) * size.width
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.20f),
                        topLeft = Offset(indicatorX - 6.dp.toPx(), 7.dp.toPx()),
                        size = Size(14.dp.toPx(), size.height - 10.dp.toPx()),
                        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(indicatorX - 7.dp.toPx(), 5.dp.toPx()),
                        size = Size(14.dp.toPx(), size.height - 10.dp.toPx()),
                        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color(0xFF1A1916).copy(alpha = 0.18f),
                        topLeft = Offset(indicatorX - 7.dp.toPx(), 5.dp.toPx()),
                        size = Size(14.dp.toPx(), size.height - 10.dp.toPx()),
                        cornerRadius = CornerRadius(7.dp.toPx(), 7.dp.toPx()),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.color_wheel_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

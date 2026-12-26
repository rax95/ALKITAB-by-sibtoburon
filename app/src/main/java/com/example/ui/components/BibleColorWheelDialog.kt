package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.ui.i18n.tr
import com.example.ui.screens.resolveHighlightSwatchColor
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private val COLOR_WHEEL_STOPS = listOf(
    Color(0xFFFF0000),
    Color(0xFFFFFF00),
    Color(0xFF00FF00),
    Color(0xFF00FFFF),
    Color(0xFF0000FF),
    Color(0xFFFF00FF),
    Color(0xFFFF0000)
)

internal fun colorToHexCode(color: Color): String {
    val rgb = color.toArgb() and 0xFFFFFF
    return String.format("#%06X", rgb)
}

internal fun Color.toHsvTriple(): Triple<Float, Float, Float> {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(this.toArgb(), hsv)
    return Triple(hsv[0], hsv[1], hsv[2])
}

@Composable
internal fun ColorWheelIcon(
    modifier: Modifier = Modifier,
    diameter: Dp = 28.dp
) {
    Canvas(
        modifier = modifier
            .size(diameter)
            .clip(CircleShape)
    ) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            brush = Brush.sweepGradient(colors = COLOR_WHEEL_STOPS, center = center),
            radius = radius,
            center = center
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, Color.White.copy(alpha = 0f)),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
        drawCircle(
            color = Color.Black.copy(alpha = 0.22f),
            radius = radius - 0.75.dp.toPx(),
            center = center,
            style = Stroke(width = 1.5.dp.toPx())
        )
    }
}

@Composable
internal fun BibleColorWheelDialog(
    initialColor: Color,
    recentColors: List<String> = emptyList(),
    previewReference: String,
    previewVerseText: String,
    showClearHighlight: Boolean,
    onApplyColorHex: (String) -> Unit,
    onClearHighlight: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val (initH, initS, initV) = remember(initialColor) { initialColor.toHsvTriple() }
    var hue by remember(initialColor) { mutableFloatStateOf(initH) }
    var saturation by remember(initialColor) { mutableFloatStateOf(initS.coerceIn(0f, 1f)) }
    var value by remember(initialColor) { mutableFloatStateOf(initV.coerceIn(0.25f, 1f)) }

    val selectedColor = remember(hue, saturation, value) {
        Color.hsv(hue = hue, saturation = saturation, value = value)
    }
    val hexCode = remember(selectedColor) { colorToHexCode(selectedColor) }
    val previewBg = remember(selectedColor, isDark) {
        selectedColor.copy(alpha = if (isDark) 0.28f else 0.22f)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("bible_color_wheel_dialog")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Text(
                    text = tr("Pilih Warna Sorotan", "Highlight Color Wheel"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth()
                )

                // Live highlight preview strip
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = previewBg,
                    border = BorderStroke(1.dp, selectedColor.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(selectedColor)
                                .border(1.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$previewReference • $hexCode",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = previewVerseText,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                // Interactive HSV Color Wheel Canvas
                fun updateFromOffset(offset: Offset, width: Float, height: Float) {
                    val centerX = width / 2f
                    val centerY = height / 2f
                    val maxRadius = minOf(centerX, centerY)
                    if (maxRadius <= 0f) return
                    val dx = offset.x - centerX
                    val dy = offset.y - centerY
                    val dist = hypot(dx, dy).coerceAtMost(maxRadius)
                    val angleRad = atan2(dy, dx)
                    val angleDeg = ((angleRad * 180.0 / PI).toFloat() + 360f) % 360f
                    hue = angleDeg
                    saturation = (dist / maxRadius).coerceIn(0f, 1f)
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(216.dp)
                        .testTag("bible_color_wheel_canvas")
                ) {
                    Canvas(
                        modifier = Modifier
                            .size(216.dp)
                            .clip(CircleShape)
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    updateFromOffset(offset, size.width.toFloat(), size.height.toFloat())
                                }
                            }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        updateFromOffset(offset, size.width.toFloat(), size.height.toFloat())
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        updateFromOffset(change.position, size.width.toFloat(), size.height.toFloat())
                                    }
                                )
                            }
                    ) {
                        val radius = size.minDimension / 2f
                        val center = Offset(size.width / 2f, size.height / 2f)

                        // Hue wheel sweep gradient
                        drawCircle(
                            brush = Brush.sweepGradient(colors = COLOR_WHEEL_STOPS, center = center),
                            radius = radius,
                            center = center
                        )
                        // Radial white saturation blend (center = desaturated white, edge = pure hue)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.White, Color.White.copy(alpha = 0f)),
                                center = center,
                                radius = radius
                            ),
                            radius = radius,
                            center = center
                        )
                        // Darken subtly to reflect brightness slider value
                        if (value < 0.99f) {
                            drawCircle(
                                color = Color.Black.copy(alpha = (1f - value).coerceIn(0f, 0.78f)),
                                radius = radius,
                                center = center
                            )
                        }
                        // Crisp rim border
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.2f),
                            radius = radius - 1.dp.toPx(),
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )

                        // Draggable selector thumb reticle
                        val angleRad = (hue * PI / 180.0).toFloat()
                        val thumbRadius = (radius - 10.dp.toPx()).coerceAtLeast(1f) * saturation
                        val thumbCenter = Offset(
                            x = center.x + thumbRadius * cos(angleRad),
                            y = center.y + thumbRadius * sin(angleRad)
                        )
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.35f),
                            radius = 12.dp.toPx(),
                            center = thumbCenter,
                            style = Stroke(width = 3.dp.toPx())
                        )
                        drawCircle(
                            color = selectedColor,
                            radius = 9.5.dp.toPx(),
                            center = thumbCenter
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 10.5.dp.toPx(),
                            center = thumbCenter,
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                    }
                }

                // Brightness / Value slider
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tr("Kecerahan", "Brightness"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${(value * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Slider(
                        value = value,
                        onValueChange = { value = it },
                        valueRange = 0.25f..1f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bible_color_wheel_brightness_slider")
                    )
                }

                if (recentColors.isNotEmpty()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tr("Warna Terkini", "Recently Used"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .testTag("bible_color_wheel_recent_row")
                        ) {
                            recentColors.take(7).forEachIndexed { index, code ->
                                val swatch = resolveHighlightSwatchColor(code)
                                val isCurrent = colorToHexCode(swatch).equals(hexCode, ignoreCase = true)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val (h, s, v) = swatch.toHsvTriple()
                                            hue = h
                                            saturation = s.coerceIn(0f, 1f)
                                            value = v.coerceIn(0.25f, 1f)
                                        }
                                        .testTag("bible_color_wheel_recent_$index")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(swatch)
                                            .border(
                                                width = if (isCurrent) 2.5.dp else 1.dp,
                                                color = if (isCurrent) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                                                },
                                                shape = CircleShape
                                            )
                                    )
                                }
                            }
                        }
                    }
                }

                // Actions row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (showClearHighlight) {
                        TextButton(
                            onClick = onClearHighlight,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("bible_color_wheel_clear_button")
                        ) {
                            Text(
                                text = tr("Buang", "Clear"),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(tr("Batal", "Cancel"))
                        }
                    }
                    Spacer(modifier = Modifier.weight(0.15f))
                    Button(
                        onClick = { onApplyColorHex(hexCode) },
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .testTag("bible_color_wheel_apply_button")
                    ) {
                        Text(tr("Guna Warna", "Apply"))
                    }
                }
            }
        }
    }
}

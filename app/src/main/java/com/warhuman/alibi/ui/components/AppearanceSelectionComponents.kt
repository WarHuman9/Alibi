package com.warhuman.alibi.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.warhuman.alibi.compat.model.OemSkin
import com.warhuman.alibi.ui.theme.AlibiTheme

@Composable
fun ThemeSelectionRow(
    selectedThemeMode: Int,
    onThemeSelected: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val themes = listOf("System" to 0, "Light" to 1, "Dark" to 2)
        themes.forEach { (label, modeValue) ->
            ThemeSelectionCard(
                title = label,
                modeValue = modeValue,
                isSelected = selectedThemeMode == modeValue,
                onClick = { onThemeSelected(modeValue) }
            )
        }
    }
}

@Composable
fun ThemeSelectionCard(
    title: String,
    modeValue: Int,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val icon = when (modeValue) {
        1 -> Icons.Rounded.LightMode
        2 -> Icons.Rounded.DarkMode
        else -> Icons.Rounded.BrightnessAuto
    }

    val cardColor = when (modeValue) {
        1 -> Color(0xFFFFF8E1)
        2 -> Color(0xFF1E1E1E)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    val contentColor = when (modeValue) {
        1 -> Color(0xFFF57F17)
        2 -> Color(0xFFBB86FC)
        else -> MaterialTheme.colorScheme.primary
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(108.dp)
            .clickable { onClick() }
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ),
            color = cardColor,
            contentColor = contentColor,
            modifier = Modifier
                .width(108.dp)
                .height(56.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxSize().padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        modifier = Modifier.size(24.dp),
                        tint = contentColor
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = contentColor
                    )
                }
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun CallStyleInfoSubtext(
    supportsWindowBlur: Boolean = true,
    oemSkin: OemSkin = OemSkin.STOCK_OR_AOSP,
    apiLevel: Int = Build.VERSION.SDK_INT
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Some visual styles adapt dynamically to the active App Theme.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            )
        }

        if (!supportsWindowBlur) {
            val blurNotice = if (apiLevel < Build.VERSION_CODES.S) {
                "Window blur is not supported on Android 11 and below. Transparent style falls back to a solid gradient."
            } else {
                when (oemSkin) {
                    OemSkin.HYPER_OS -> "Window blur is disabled or unsupported on this HyperOS device (check Battery Saver or Developer Options). Transparent style falls back to a solid gradient."
                    OemSkin.MIUI -> "Window blur is disabled or unsupported on this MIUI device (check Battery Saver or Developer Options). Transparent style falls back to a solid gradient."
                    else -> "Window blur is unavailable on this device. Transparent style falls back to a solid gradient."
                }
            }
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = blurNotice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun CallStyleSelectionRow(
    selectedStyle: Int,
    currentThemeMode: Int,
    onStyleSelected: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val styles = listOf(
            "Angled Gradient" to 0,
            "Subtle" to 1,
            "Transparent" to 2
        )

        styles.forEach { (label, styleValue) ->
            CallStylePreviewCard(
                title = label,
                styleValue = styleValue,
                currentThemeMode = currentThemeMode,
                isSelected = selectedStyle == styleValue,
                onClick = { onStyleSelected(styleValue) }
            )
        }
    }
}

@Composable
fun CallStylePreviewCard(
    title: String,
    styleValue: Int,
    currentThemeMode: Int,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val systemInDark = isSystemInDarkTheme()
    val isDark = when (currentThemeMode) {
        1 -> false
        2 -> true
        else -> systemInDark
    }

    val backgroundBrush = when (styleValue) {
        1 -> { // Subtle
            if (isDark) Brush.verticalGradient(colors = listOf(Color(0xFF121212), Color(0xFF1E1E1E)))
            else SolidColor(MaterialTheme.colorScheme.surface)
        }
        2 -> { // Transparent (Frosted Glass)
            if (isDark) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF2A3042).copy(alpha = 0.60f),
                        Color(0xFF121620).copy(alpha = 0.75f)
                    )
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.70f),
                        Color(0xFFE2E8F0).copy(alpha = 0.80f)
                    )
                )
            }
        }
        else -> { // 0 = Angled Gradient (Bottom-Left to Top-Right)
            if (isDark) {
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF06101E),
                        Color(0xFF3A86FF)
                    )
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFD8B4FE),
                        Color(0xFFA5F3FC)
                    )
                )
            }
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(100.dp)
            .clickable { onClick() }
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            ),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .width(96.dp)
                .height(135.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(backgroundBrush)
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        modifier = Modifier.size(28.dp),
                        shape = CircleShape,
                        color = if (styleValue == 2 && !isDark) Color.Black.copy(alpha = 0.1f) else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = null,
                            modifier = Modifier.padding(6.dp),
                            tint = if (styleValue == 2 && !isDark) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                if ((styleValue == 1 || styleValue == 2) && !isDark) MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                    )
                }

                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(20.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            textAlign = TextAlign.Center,
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Preview(showBackground = true)
@Composable
fun AppearanceSelectionComponentsPreview() {
    AlibiTheme {
        Column(modifier = Modifier.padding(16.dp)) {
            ThemeSelectionRow(selectedThemeMode = 0, onThemeSelected = {})
            Spacer(modifier = Modifier.height(16.dp))
            CallStyleInfoSubtext()
            Spacer(modifier = Modifier.height(8.dp))
            CallStyleSelectionRow(selectedStyle = 0, currentThemeMode = 0, onStyleSelected = {})
        }
    }
}

@Preview(showBackground = true, name = "Call Style Blur Notice (HyperOS)")
@Composable
fun CallStyleBlurNoticeHyperOsPreview() {
    AlibiTheme {
        Surface(modifier = Modifier.padding(16.dp)) {
            CallStyleInfoSubtext(
                supportsWindowBlur = false,
                oemSkin = OemSkin.HYPER_OS
            )
        }
    }
}

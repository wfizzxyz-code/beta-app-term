package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BackdropStyle
import com.example.model.CursorStyle
import com.example.model.DefaultThemePresets
import com.example.model.GlassThemeConfig
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.IceWhite
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MistGrey

private val CustomSwatches = listOf(
    Color(0xFF38F2FF), // Cyan
    Color(0xFF60A5FA), // Sky Blue
    Color(0xFF7B61FF), // Violet
    Color(0xFFC084FC), // Orchid
    Color(0xFFF472B6), // Pink
    Color(0xFFFB7185), // Rose
    Color(0xFFFBBF24), // Amber
    Color(0xFF34D399), // Emerald
    Color(0xFF4ADE80), // Neon Lime
    Color(0xFFE2E8F0)  // Arctic White
)

@Composable
fun ThemeCustomizerScreen(
    config: GlassThemeConfig,
    onUpdateConfig: ((GlassThemeConfig) -> GlassThemeConfig) -> Unit,
    onPickCustomWallpaper: (Uri?) -> Unit,
    onClearCustomWallpaper: () -> Unit,
    modifier: Modifier = Modifier
) {
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = onPickCustomWallpaper
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Liquid Glass & Wallpaper",
                    style = MaterialTheme.typography.headlineSmall,
                    color = IceWhite
                )
                Text(
                    text = "Set custom photo wallpaper, glass translucency, blur depth & refraction colors",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MistGrey
                )
            }
        }

        // Custom Wallpaper Picker Card (Photo Picker - Zero Storage Permissions)
        item {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, tint = config.accentColor)
                        Text(
                            text = "Custom Wallpaper",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite
                        )
                    }

                    Text(
                        text = if (config.customWallpaperPath != null) {
                            "Custom wallpaper active. Adjust opacity & blur below for crisp terminal readability."
                        } else {
                            "Choose any image from your device gallery as the live translucent background."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistGrey
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = config.accentColor,
                                contentColor = DeepObsidian
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("pick_wallpaper_button")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (config.customWallpaperPath != null) "Change Wallpaper" else "Pick Wallpaper")
                        }

                        if (config.customWallpaperPath != null) {
                            OutlinedButton(
                                onClick = onClearCustomWallpaper,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = IceWhite),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("clear_wallpaper_button")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Reset wallpaper", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }
                    }

                    GlassSliderRow(
                        label = "Wallpaper Dimming (${(config.wallpaperDimAlpha * 100).toInt()}%)",
                        value = config.wallpaperDimAlpha,
                        range = 0.05f..0.82f,
                        accent = config.accentColor,
                        onValueChange = { v -> onUpdateConfig { it.copy(wallpaperDimAlpha = v) } },
                        testTag = "slider_wallpaper_dim"
                    )
                }
            }
        }

        // Live Glass Preview
        item {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = config.accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Live Console Glass Preview",
                            style = MaterialTheme.typography.labelLarge,
                            color = IceWhite
                        )
                    }
                    Text(
                        text = "~/home $ node -v && npm -v",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = config.terminalFontSizeSp.sp,
                            color = config.accentColor
                        )
                    )
                    Text(
                        text = "v20.11.0-aether | 10.4.0-aether",
                        style = TextStyle(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = config.terminalFontSizeSp.sp,
                            color = EmeraldGlow
                        )
                    )
                }
            }
        }

        // Theme Presets
        item {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Color Presets",
                        style = MaterialTheme.typography.titleMedium,
                        color = IceWhite
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DefaultThemePresets.forEach { preset ->
                            val selected = config.presetId == preset.id
                            Surface(
                                onClick = {
                                    onUpdateConfig { cur ->
                                        cur.copy(
                                            presetId = preset.id,
                                            accentColorArgb = preset.accentColor.toArgb().toLong() and 0xFFFFFFFFL,
                                            secondaryColorArgb = preset.secondaryColor.toArgb().toLong() and 0xFFFFFFFFL,
                                            backdropStyle = if (cur.customWallpaperPath != null && cur.backdropStyle == BackdropStyle.CUSTOM_WALLPAPER) {
                                                BackdropStyle.CUSTOM_WALLPAPER
                                            } else preset.backdropStyle
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) preset.accentColor.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.05f),
                                border = BorderStroke(
                                    1.5.dp,
                                    if (selected) preset.accentColor else Color.White.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier.testTag("theme_preset_${preset.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(preset.accentColor)
                                    )
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = IceWhite
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Custom Primary & Secondary Color Swatches
        item {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = config.accentColor)
                        Text(
                            text = "Custom Color Refraction",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite
                        )
                    }

                    Text("Primary Accent & Prompt Color", style = MaterialTheme.typography.labelMedium, color = MistGrey)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CustomSwatches.forEachIndexed { idx, swatch ->
                            val argb = swatch.toArgb().toLong() and 0xFFFFFFFFL
                            val isSelected = config.accentColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.3f),
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        onUpdateConfig { it.copy(presetId = "custom", accentColorArgb = argb) }
                                    }
                                    .testTag("accent_swatch_$idx"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected accent color",
                                        tint = Color.Black,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Text("Secondary Aurora Glow Color", style = MaterialTheme.typography.labelMedium, color = MistGrey)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CustomSwatches.forEachIndexed { idx, swatch ->
                            val argb = swatch.toArgb().toLong() and 0xFFFFFFFFL
                            val isSelected = config.secondaryColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.3f),
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        onUpdateConfig { it.copy(presetId = "custom", secondaryColorArgb = argb) }
                                    }
                                    .testTag("secondary_swatch_$idx"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected secondary color",
                                        tint = Color.Black,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Glass Sliders
        item {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Glass Optics & Typography",
                        style = MaterialTheme.typography.titleMedium,
                        color = IceWhite
                    )

                    GlassSliderRow(
                        label = "Glass Opacity (${(config.glassAlpha * 100).toInt()}%)",
                        value = config.glassAlpha,
                        range = 0.10f..0.78f,
                        accent = config.accentColor,
                        onValueChange = { v -> onUpdateConfig { it.copy(glassAlpha = v) } },
                        testTag = "slider_glass_alpha"
                    )

                    GlassSliderRow(
                        label = "Refraction Border Glow (${(config.borderGlowAlpha * 100).toInt()}%)",
                        value = config.borderGlowAlpha,
                        range = 0.10f..0.95f,
                        accent = config.accentColor,
                        onValueChange = { v -> onUpdateConfig { it.copy(borderGlowAlpha = v) } },
                        testTag = "slider_border_glow"
                    )

                    GlassSliderRow(
                        label = "Backdrop Blur (${config.blurIntensity.toInt()} dp)",
                        value = config.blurIntensity,
                        range = 0f..28f,
                        accent = config.accentColor,
                        onValueChange = { v -> onUpdateConfig { it.copy(blurIntensity = v) } },
                        testTag = "slider_blur_intensity"
                    )

                    GlassSliderRow(
                        label = "Terminal Font Size (${config.terminalFontSizeSp.toInt()} sp)",
                        value = config.terminalFontSizeSp,
                        range = 10f..20f,
                        accent = config.accentColor,
                        onValueChange = { v -> onUpdateConfig { it.copy(terminalFontSizeSp = v) } },
                        testTag = "slider_font_size"
                    )

                    Spacer(Modifier.height(4.dp))
                    Text("Backdrop Mode", style = MaterialTheme.typography.labelMedium, color = MistGrey)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BackdropStyle.entries.forEach { style ->
                            val selected = config.backdropStyle == style
                            Surface(
                                onClick = { onUpdateConfig { it.copy(backdropStyle = style) } },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) config.accentColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, if (selected) config.accentColor else Color.White.copy(alpha = 0.14f)),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("backdrop_${style.name}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(style.label, style = MaterialTheme.typography.labelMedium, color = IceWhite)
                                }
                            }
                        }
                    }

                    Text("Cursor Style", style = MaterialTheme.typography.labelMedium, color = MistGrey)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CursorStyle.entries.forEach { style ->
                            val selected = config.cursorStyle == style
                            Surface(
                                onClick = { onUpdateConfig { it.copy(cursorStyle = style) } },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) config.secondaryColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, if (selected) config.secondaryColor else Color.White.copy(alpha = 0.14f)),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("cursor_${style.name}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(style.label, style = MaterialTheme.typography.labelMedium, color = IceWhite)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = IceWhite
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

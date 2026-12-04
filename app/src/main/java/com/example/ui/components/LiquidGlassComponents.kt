package com.example.ui.components

import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BackdropStyle
import com.example.model.GlassThemeConfig
import com.example.ui.theme.DeepObsidian
import com.example.ui.theme.LocalGlassConfig
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LiquidGlassBackdrop(
    config: GlassThemeConfig = LocalGlassConfig.current,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "aurora_motion")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && config.blurIntensity > 0.5f) {
        Modifier.blur((config.blurIntensity * 0.65f).dp)
    } else {
        Modifier
    }

    val customBitmap = remember(config.customWallpaperPath, config.wallpaperRevision) {
        config.customWallpaperPath?.let { path ->
            val f = File(path)
            if (f.exists() && f.isFile) {
                runCatching { BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() }.getOrNull()
            } else null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeepObsidian)
    ) {
        if (config.backdropStyle == BackdropStyle.CUSTOM_WALLPAPER && customBitmap != null) {
            Image(
                bitmap = customBitmap,
                contentDescription = "Custom wallpaper",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurModifier)
            )
        } else if (config.backdropStyle == BackdropStyle.AETHER_ART || (config.backdropStyle == BackdropStyle.CUSTOM_WALLPAPER && customBitmap == null)) {
            Image(
                painter = painterResource(id = R.drawable.img_aether_backdrop_1796401897125),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.78f)
                    .then(blurModifier)
            )
        }

        // Dynamic reactive liquid aurora blobs tinted by user's selected primary & secondary colors
        val blobAlphaScale = if (config.backdropStyle == BackdropStyle.CUSTOM_WALLPAPER && customBitmap != null) 0.45f else 1f
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(blurModifier)
        ) {
            val w = size.width
            val h = size.height
            val c1 = config.accentColor
            val c2 = config.secondaryColor

            val x1 = w * (0.25f + 0.16f * cos(phase))
            val y1 = h * (0.22f + 0.10f * sin(phase))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        c1.copy(alpha = (if (config.backdropStyle == BackdropStyle.DEEP_VOID) 0.16f else 0.34f) * blobAlphaScale),
                        Color.Transparent
                    ),
                    center = Offset(x1, y1),
                    radius = w * 0.72f
                ),
                center = Offset(x1, y1),
                radius = w * 0.72f
            )

            val x2 = w * (0.78f + 0.14f * sin(phase * 0.8f))
            val y2 = h * (0.68f + 0.12f * cos(phase * 0.8f))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        c2.copy(alpha = (if (config.backdropStyle == BackdropStyle.DEEP_VOID) 0.14f else 0.32f) * blobAlphaScale),
                        Color.Transparent
                    ),
                    center = Offset(x2, y2),
                    radius = w * 0.78f
                ),
                center = Offset(x2, y2),
                radius = w * 0.78f
            )

            if (config.backdropStyle == BackdropStyle.CYBER_PRISM) {
                val step = 56f
                var gx = 0f
                while (gx < w) {
                    drawLine(
                        color = c1.copy(alpha = 0.06f),
                        start = Offset(gx, 0f),
                        end = Offset(gx, h),
                        strokeWidth = 1f
                    )
                    gx += step
                }
                var gy = 0f
                while (gy < h) {
                    drawLine(
                        color = c2.copy(alpha = 0.06f),
                        start = Offset(0f, gy),
                        end = Offset(w, gy),
                        strokeWidth = 1f
                    )
                    gy += step
                }
            }
        }

        // Readability dim scrim controlled by wallpaperDimAlpha
        val dim = config.wallpaperDimAlpha.coerceIn(0.05f, 0.85f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            DeepObsidian.copy(alpha = dim * 0.9f),
                            DeepObsidian.copy(alpha = dim * 0.65f),
                            DeepObsidian.copy(alpha = (dim + 0.15f).coerceAtMost(0.90f))
                        )
                    )
                )
        )
    }
}

@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    alphaMultiplier: Float = 1f,
    borderWidth: Dp = 1.dp,
    tintColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val config = LocalGlassConfig.current
    val baseFill = (tintColor ?: Color(0xFF0D1526)).copy(
        alpha = (config.glassAlpha * alphaMultiplier).coerceIn(0.08f, 0.88f)
    )

    val refractionBorder = BorderStroke(
        width = borderWidth,
        brush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = (0.28f * config.borderGlowAlpha * 2f).coerceIn(0.10f, 0.50f)),
                config.accentColor.copy(alpha = config.borderGlowAlpha.coerceIn(0.12f, 0.55f)),
                config.secondaryColor.copy(alpha = (config.borderGlowAlpha * 0.7f).coerceIn(0.08f, 0.40f)),
                Color.White.copy(alpha = 0.08f)
            )
        )
    )

    Surface(
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = baseFill,
        border = refractionBorder,
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier.background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.06f),
                        Color.Transparent,
                        config.accentColor.copy(alpha = 0.03f)
                    )
                )
            ),
            content = content
        )
    }
}

@Composable
fun GlassStatusBadge(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.50f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

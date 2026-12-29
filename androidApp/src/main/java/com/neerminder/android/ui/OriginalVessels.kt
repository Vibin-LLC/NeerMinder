package com.neerminder.android.ui

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neerminder.shared.model.DrinkColorSegment
import com.neerminder.shared.model.HomeDisplayStyle
import com.neerminder.shared.model.SilhouetteVariant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Dual-tone soulful icon badge used across Settings, Other Drinks, and Quick Cups.
 */
@Composable
fun DualToneIconBadge(
    icon: ImageVector,
    tint: Color,
    size: Dp = 34.dp,
    iconSize: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * 100% Original NeerMinder well-proportioned character & vessels with full 360° 2D metaball tilt-slosh physics
 * (including upside-down pouring into the head/arms with detaching droplets!).
 */
@Composable
fun TiltLiquidVessel(
    progress: Double,
    style: HomeDisplayStyle,
    silhouette: SilhouetteVariant,
    segments: List<DrinkColorSegment>,
    accentColor: Color,
    tiltAngle: Float,
    splashEnergy: Float,
    characterId: String = "classic_casual",
    enable360Physics: Boolean = false,
    gravityX: Float = 0f,
    gravityY: Float = 1f,
    accelX: Float = 0f,
    accelY: Float = 0f,
    pourTrigger: Int = 0,
    pourColor: Color = accentColor,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val charOption = remember(characterId) { AndroidAssetCatalog.character(characterId) }
    val rawMaskBitmap = remember(style, charOption.assetPrefix) {
        if (style == HomeDisplayStyle.SILHOUETTE && charOption.assetPrefix != null) {
            AndroidAssetCatalog.loadDrawableBitmap(context, "${charOption.assetPrefix}_mask")
        } else null
    }
    val lineArtBitmap = remember(style, charOption.assetPrefix) {
        if (style == HomeDisplayStyle.SILHOUETTE && charOption.assetPrefix != null) {
            AndroidAssetCatalog.loadDrawableBitmap(context, "${charOption.assetPrefix}_lineart")
        } else null
    }
    // Erode the 1px outer overshoot inward so the mask edge sits dead-center under the opaque black ink stroke
    // (eliminates the fuzzy colored halo outside the legs/shoes with zero interior gaps!)
    val maskBitmap = remember(rawMaskBitmap) {
        rawMaskBitmap?.let { buildCleanInwardMask(it) }
    }
    val maskImageBitmap = remember(maskBitmap) { maskBitmap?.asImageBitmap() }
    val lineArtImageBitmap = remember(lineArtBitmap) { lineArtBitmap?.asImageBitmap() }

    val animatedProgress by animateFloatAsState(
        targetValue = progress.toFloat().coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "hydration_progress"
    )

    val fluidEngine = remember { AndroidFluidMetaballEngine() }
    var simTick by remember { mutableLongStateOf(0L) }
    val latestProgress by rememberUpdatedState(progress)
    val latestGx by rememberUpdatedState(gravityX)
    val latestGy by rememberUpdatedState(gravityY)
    val latestAx by rememberUpdatedState(accelX)
    val latestAy by rememberUpdatedState(accelY)
    val latestSplash by rememberUpdatedState(splashEnergy)
    val latestPourTrigger by rememberUpdatedState(pourTrigger)
    val latestPourColor by rememberUpdatedState(pourColor)

    LaunchedEffect(enable360Physics) {
        if (!enable360Physics) return@LaunchedEffect
        while (true) {
            withFrameNanos { nanos ->
                simTick = nanos
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "wave_phase")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase_rad"
    )

    val contourColor = Color(0xFF4D647D)
    val surfaceBacking = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (style == HomeDisplayStyle.RINGS) {
            Canvas(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                val strokeWidth = 22.dp.toPx()
                drawArc(
                    color = contourColor.copy(alpha = 0.16f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                drawArc(
                    brush = Brush.sweepGradient(
                        if (segments.isEmpty()) listOf(accentColor, accentColor.copy(alpha = 0.65f), accentColor)
                        else segments.map { Color(it.colorHex) } + Color(segments.first().colorHex)
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
            Text(
                text = "${(progress * 100.0).roundToInt()}%",
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        } else if (maskBitmap != null && maskImageBitmap != null && lineArtImageBitmap != null) {
            // Illustrated Character Mode (Casual, Breezy, Surfer, Cozy Parka, Retro Mecha, Cyber Bot, Tung Tung Sahur!)
            val adaptiveInk = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
            Canvas(modifier = Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
                val imgAspect = maskBitmap.width.toFloat() / maskBitmap.height.coerceAtLeast(1).toFloat()
                val viewAspect = size.width / size.height.coerceAtLeast(1f)
                val drawW: Float
                val drawH: Float
                if (imgAspect > viewAspect) {
                    drawW = size.width
                    drawH = size.width / imgAspect
                } else {
                    drawH = size.height
                    drawW = size.height * imgAspect
                }
                val dstOffset = IntOffset(((size.width - drawW) * 0.5f).roundToInt(), ((size.height - drawH) * 0.5f).roundToInt())
                val dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1))

                // 1. Soft backing silhouette (High filter quality for silky smooth upscaling)
                drawImage(
                    image = maskImageBitmap,
                    dstOffset = dstOffset,
                    dstSize = dstSize,
                    colorFilter = ColorFilter.tint(surfaceBacking),
                    filterQuality = FilterQuality.High
                )

                // 2. Fluid fill clipped strictly to dstRect and masked cleanly to the character alpha silhouette
                //    (clipRect prevents DstIn from leaving unmasked vertical fluid strips in left/right margins!)
                if (animatedProgress > 0.002f) {
                    val dstRect = Rect(
                        left = dstOffset.x.toFloat(),
                        top = dstOffset.y.toFloat(),
                        right = (dstOffset.x + dstSize.width).toFloat(),
                        bottom = (dstOffset.y + dstSize.height).toFloat()
                    )
                    val layerPaint = Paint().apply {
                        isAntiAlias = true
                        filterQuality = FilterQuality.High
                    }
                    drawContext.canvas.save()
                    drawContext.canvas.clipRect(dstRect)
                    drawContext.canvas.saveLayer(dstRect, layerPaint)
                    if (enable360Physics) {
                        val nowSec = simTick / 1_000_000_000.0
                        val key = "img_${charOption.id}_${size.width.toInt()}x${size.height.toInt()}"
                        fluidEngine.ensureMaskFromBitmap(key, size, maskBitmap)
                        fluidEngine.triggerPourIfNeeded(latestPourTrigger, latestPourColor)
                        fluidEngine.step(
                            nowSec = nowSec,
                            progress = latestProgress,
                            gravityX = latestGx,
                            gravityY = latestGy,
                            accelX = latestAx,
                            accelY = latestAy,
                            splashEnergy = latestSplash
                        )
                        drawGravityFluid(
                            engine = fluidEngine,
                            nowSec = nowSec,
                            segments = segments,
                            accentColor = accentColor
                        )
                    } else {
                        val baseY = size.height * (1f - animatedProgress)
                        val topColor = segments.lastOrNull()?.let { Color(it.colorHex) } ?: accentColor
                        val wave = Path().apply {
                            val steps = 64
                            moveTo(0f, size.height)
                            var prevX = 0f
                            var prevY = baseY + sin(wavePhase).toFloat() * 7f
                            lineTo(prevX, prevY)
                            for (i in 1..steps) {
                                val frac = i.toFloat() / steps
                                val x = frac * size.width
                                val y = baseY + sin(frac * 2f * PI + wavePhase).toFloat() * 7f
                                val midX = (prevX + x) * 0.5f
                                val midY = (prevY + y) * 0.5f
                                quadraticTo(prevX, prevY, midX, midY)
                                prevX = x
                                prevY = y
                            }
                            lineTo(size.width, prevY)
                            lineTo(size.width, size.height)
                            close()
                        }
                        drawPath(wave, topColor)
                    }
                    // Mask fluid to anti-aliased character alpha via DstIn
                    drawImage(
                        image = maskImageBitmap,
                        dstOffset = dstOffset,
                        dstSize = dstSize,
                        blendMode = BlendMode.DstIn,
                        filterQuality = FilterQuality.High
                    )
                    drawContext.canvas.restore()
                    drawContext.canvas.restore()
                }

                // 3. Crisp comic-ink line art overlay (adapts to Light & Dark Mode!)
                drawImage(
                    image = lineArtImageBitmap,
                    dstOffset = dstOffset,
                    dstSize = dstSize,
                    colorFilter = ColorFilter.tint(adaptiveInk),
                    filterQuality = FilterQuality.High
                )
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val vesselPath = buildOriginalVesselPath(style, silhouette, size)

                drawPath(path = vesselPath, color = surfaceBacking)

                if (animatedProgress > 0.002f) {
                    clipPath(vesselPath) {
                        if (enable360Physics) {
                            // Touch simTick so Compose redraws every frame at 60Hz
                            val nowSec = simTick / 1_000_000_000.0
                            val key = "${style.name}_${silhouette.name}_${size.width.toInt()}x${size.height.toInt()}"
                            fluidEngine.ensureMask(key, size, vesselPath)
                            fluidEngine.triggerPourIfNeeded(latestPourTrigger, latestPourColor)
                            fluidEngine.step(
                                nowSec = nowSec,
                                progress = latestProgress,
                                gravityX = latestGx,
                                gravityY = latestGy,
                                accelX = latestAx,
                                accelY = latestAy,
                                splashEnergy = latestSplash
                            )
                            drawGravityFluid(
                                engine = fluidEngine,
                                nowSec = nowSec,
                                segments = segments,
                                accentColor = accentColor
                            )
                        } else {
                            val baseY = size.height * (1f - animatedProgress)
                            val waveAmp = 9f + splashEnergy * 26f + abs(tiltAngle) * 16f
                            val tiltSlope = tan(tiltAngle.coerceIn(-0.55f, 0.55f)) * (size.width * 0.42f)
                            val steps = 48

                            val backWave = Path().apply {
                                moveTo(0f, size.height)
                                for (i in 0..steps) {
                                    val frac = i.toFloat() / steps
                                    val x = frac * size.width
                                    val slope = (frac - 0.5f) * tiltSlope
                                    val y = baseY + slope + sin(frac * 2.4f * PI + wavePhase * 0.9 + 1.4).toFloat() * (waveAmp * 0.78f)
                                    lineTo(x, y)
                                }
                                lineTo(size.width, size.height)
                                close()
                            }
                            val topColor = segments.lastOrNull()?.let { Color(it.colorHex) } ?: accentColor
                            drawPath(backWave, color = topColor.copy(alpha = 0.42f))

                            val frontWave = Path().apply {
                                moveTo(0f, size.height)
                                for (i in 0..steps) {
                                    val frac = i.toFloat() / steps
                                    val x = frac * size.width
                                    val slope = (frac - 0.5f) * tiltSlope
                                    val p1 = sin(frac * 2f * PI + wavePhase).toFloat() * waveAmp
                                    val p2 = cos(frac * 4.2f * PI - wavePhase * 1.4).toFloat() * (waveAmp * 0.35f)
                                    lineTo(x, baseY + slope + p1 + p2)
                                }
                                lineTo(size.width, size.height)
                                close()
                            }

                            val colors = when {
                                segments.isEmpty() -> listOf(accentColor.copy(alpha = 0.85f), accentColor)
                                segments.size == 1 -> {
                                    val c = Color(segments[0].colorHex)
                                    listOf(c.copy(alpha = 0.82f), c)
                                }
                                else -> segments.reversed().map { Color(it.colorHex) }
                            }

                            drawPath(
                                path = frontWave,
                                brush = Brush.verticalGradient(
                                    colors = colors,
                                    startY = baseY.coerceAtLeast(0f),
                                    endY = size.height
                                )
                            )
                        }
                    }
                }

                // Crisp contour stroke
                drawPath(
                    path = vesselPath,
                    color = contourColor.copy(alpha = 0.72f),
                    style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Warm illustrated personality lines on Silhouette
                if (style == HomeDisplayStyle.SILHOUETTE) {
                    drawCharacterPersonalityOverlay(contourColor)
                }

                // Cute face on NeerDrop mascot
                if (style == HomeDisplayStyle.MASCOT_DROP) {
                    val eyeY = size.height * 0.57f
                    drawCircle(contourColor.copy(alpha = 0.82f), radius = 5.dp.toPx(), center = Offset(size.width * 0.43f, eyeY))
                    drawCircle(contourColor.copy(alpha = 0.82f), radius = 5.dp.toPx(), center = Offset(size.width * 0.57f, eyeY))
                    val smile = Path().apply {
                        moveTo(size.width * 0.45f, size.height * 0.64f)
                        quadraticTo(size.width * 0.5f, size.height * 0.69f, size.width * 0.55f, size.height * 0.64f)
                    }
                    drawPath(smile, color = contourColor.copy(alpha = 0.82f), style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                }
            }

            if (style == HomeDisplayStyle.WAVE) {
                Text(
                    text = "${(progress * 100.0).roundToInt()}%",
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                )
            }
        }
    }
}

private fun DrawScope.drawCharacterPersonalityOverlay(contourColor: Color) {
    val targetAspect = 160f / 360f
    val boxH = min(size.height, size.width / targetAspect)
    val boxW = boxH * targetAspect
    val ox = (size.width - boxW) * 0.5f
    val oy = (size.height - boxH) * 0.5f

    fun px(nx: Float) = ox + nx * boxW
    fun py(ny: Float) = oy + ny * boxH

    // Stylized hair cap
    val hair = Path().apply {
        moveTo(px(0.372f), py(0.100f))
        cubicTo(px(0.362f), py(0.048f), px(0.422f), py(0.022f), px(0.495f), py(0.025f))
        cubicTo(px(0.578f), py(0.024f), px(0.638f), py(0.052f), px(0.628f), py(0.102f))
        cubicTo(px(0.614f), py(0.088f), px(0.595f), py(0.075f), px(0.575f), py(0.078f))
        quadraticTo(px(0.535f), py(0.095f), px(0.490f), py(0.088f))
        quadraticTo(px(0.452f), py(0.082f), px(0.418f), py(0.076f))
        quadraticTo(px(0.388f), py(0.084f), px(0.372f), py(0.100f))
        close()
    }
    drawPath(hair, color = contourColor.copy(alpha = 0.85f))

    val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    // Crew-neck collar
    drawPath(Path().apply {
        moveTo(px(0.432f), py(0.210f))
        quadraticTo(px(0.50f), py(0.242f), px(0.568f), py(0.210f))
    }, color = contourColor.copy(alpha = 0.65f), style = stroke)

    // Shirt hem
    drawPath(Path().apply {
        moveTo(px(0.312f), py(0.452f))
        quadraticTo(px(0.50f), py(0.472f), px(0.688f), py(0.452f))
    }, color = contourColor.copy(alpha = 0.58f), style = stroke)

    // Shorts hems
    drawPath(Path().apply {
        moveTo(px(0.328f), py(0.648f))
        quadraticTo(px(0.398f), py(0.660f), px(0.468f), py(0.648f))
    }, color = contourColor.copy(alpha = 0.5f), style = stroke)

    drawPath(Path().apply {
        moveTo(px(0.532f), py(0.648f))
        quadraticTo(px(0.602f), py(0.660f), px(0.672f), py(0.648f))
    }, color = contourColor.copy(alpha = 0.5f), style = stroke)
}

private fun buildOriginalVesselPath(
    style: HomeDisplayStyle,
    silhouette: SilhouetteVariant,
    size: Size
): Path {
    return when (style) {
        HomeDisplayStyle.WAVE -> Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(size.width * 0.06f, size.height * 0.04f, size.width * 0.94f, size.height * 0.96f),
                    cornerRadius = CornerRadius(size.width * 0.16f, size.width * 0.16f)
                )
            )
        }

        HomeDisplayStyle.MASCOT_DROP -> {
            val h = min(size.height, size.width / 0.74f)
            val w = h * 0.74f
            val ox = (size.width - w) * 0.5f
            val oy = (size.height - h) * 0.5f
            val cx = ox + w * 0.5f
            Path().apply {
                moveTo(cx, oy + h * 0.04f)
                cubicTo(cx + w * 0.16f, oy + h * 0.24f, cx + w * 0.47f, oy + h * 0.42f, cx + w * 0.45f, oy + h * 0.62f)
                cubicTo(cx + w * 0.43f, oy + h * 0.86f, cx + w * 0.24f, oy + h * 0.96f, cx, oy + h * 0.96f)
                cubicTo(cx - w * 0.24f, oy + h * 0.96f, cx - w * 0.43f, oy + h * 0.86f, cx - w * 0.45f, oy + h * 0.62f)
                cubicTo(cx - w * 0.47f, oy + h * 0.42f, cx - w * 0.16f, oy + h * 0.24f, cx, oy + h * 0.04f)
                close()
            }
        }

        HomeDisplayStyle.BOTTLE -> {
            val h = min(size.height, size.width / 0.46f)
            val w = h * 0.46f
            val ox = (size.width - w) * 0.5f
            val oy = (size.height - h) * 0.5f
            val cx = ox + w * 0.5f
            val capHalf = w * 0.22f
            val bodyHalf = w * 0.42f
            Path().apply {
                moveTo(cx - capHalf, oy + h * 0.05f)
                lineTo(cx + capHalf, oy + h * 0.05f)
                lineTo(cx + capHalf, oy + h * 0.16f)
                quadraticTo(cx + bodyHalf, oy + h * 0.18f, cx + bodyHalf, oy + h * 0.26f)
                lineTo(cx + bodyHalf, oy + h * 0.91f)
                quadraticTo(cx + bodyHalf, oy + h * 0.96f, cx + bodyHalf - w * 0.10f, oy + h * 0.96f)
                lineTo(cx - bodyHalf + w * 0.10f, oy + h * 0.96f)
                quadraticTo(cx - bodyHalf, oy + h * 0.96f, cx - bodyHalf, oy + h * 0.91f)
                lineTo(cx - bodyHalf, oy + h * 0.26f)
                quadraticTo(cx - bodyHalf, oy + h * 0.18f, cx - capHalf, oy + h * 0.16f)
                close()
            }
        }

        HomeDisplayStyle.LOTUS -> {
            val h = min(size.height, size.width / 0.85f)
            val w = h * 0.85f
            val ox = (size.width - w) * 0.5f
            val oy = (size.height - h) * 0.5f
            val cx = ox + w * 0.5f
            Path().apply {
                moveTo(cx, oy + h * 0.08f)
                cubicTo(cx + w * 0.18f, oy + h * 0.18f, cx + w * 0.24f, oy + h * 0.30f, cx + w * 0.22f, oy + h * 0.42f)
                cubicTo(cx + w * 0.34f, oy + h * 0.34f, cx + w * 0.47f, oy + h * 0.38f, cx + w * 0.45f, oy + h * 0.48f)
                cubicTo(cx + w * 0.43f, oy + h * 0.80f, cx + w * 0.22f, oy + h * 0.94f, cx, oy + h * 0.94f)
                cubicTo(cx - w * 0.22f, oy + h * 0.94f, cx - w * 0.43f, oy + h * 0.80f, cx - w * 0.45f, oy + h * 0.48f)
                cubicTo(cx - w * 0.47f, oy + h * 0.38f, cx - w * 0.34f, oy + h * 0.34f, cx - w * 0.22f, oy + h * 0.42f)
                cubicTo(cx - w * 0.24f, oy + h * 0.30f, cx - w * 0.18f, oy + h * 0.18f, cx, oy + h * 0.08f)
                close()
            }
        }

        else -> {
            // Natural 160x360 aspect-locked character silhouette
            val targetAspect = 160f / 360f
            val boxH = min(size.height, size.width / targetAspect)
            val boxW = boxH * targetAspect
            val ox = (size.width - boxW) * 0.5f
            val oy = (size.height - boxH) * 0.5f
            fun px(nx: Float) = ox + nx * boxW
            fun py(ny: Float) = oy + ny * boxH

            val shoulderW = when (silhouette) {
                SilhouetteVariant.ATHLETIC -> 0.255f
                SilhouetteVariant.CURVY -> 0.205f
                SilhouetteVariant.RELAXED -> 0.240f
                SilhouetteVariant.CLASSIC -> 0.225f
            }
            val waistW = when (silhouette) {
                SilhouetteVariant.ATHLETIC -> 0.165f
                SilhouetteVariant.CURVY -> 0.135f
                SilhouetteVariant.RELAXED -> 0.185f
                SilhouetteVariant.CLASSIC -> 0.162f
            }
            val hipW = when (silhouette) {
                SilhouetteVariant.CURVY -> 0.225f
                SilhouetteVariant.ATHLETIC -> 0.185f
                SilhouetteVariant.RELAXED -> 0.205f
                SilhouetteVariant.CLASSIC -> 0.190f
            }

            val rShoulder = 0.50f + shoulderW
            val rArmOuter = rShoulder + 0.088f
            val rWaist = 0.50f + waistW
            val rHip = 0.50f + hipW
            val lShoulder = 0.50f - shoulderW
            val lArmOuter = lShoulder - 0.088f
            val lWaist = 0.50f - waistW
            val lHip = 0.50f - hipW

            Path().apply {
                moveTo(px(0.50f), py(0.032f))
                cubicTo(px(0.585f), py(0.032f), px(0.630f), py(0.062f), px(0.625f), py(0.105f))
                cubicTo(px(0.622f), py(0.145f), px(0.592f), py(0.168f), px(0.562f), py(0.175f))
                lineTo(px(0.568f), py(0.205f))
                cubicTo(px(0.61f), py(0.212f), px(rShoulder - 0.03f), py(0.216f), px(rShoulder), py(0.228f))
                cubicTo(px(rShoulder + 0.085f), py(0.248f), px(rArmOuter + 0.01f), py(0.305f), px(rArmOuter), py(0.365f))
                cubicTo(px(rArmOuter - 0.005f), py(0.425f), px(rArmOuter - 0.015f), py(0.468f), px(rArmOuter - 0.035f), py(0.505f))
                cubicTo(px(rArmOuter - 0.055f), py(0.532f), px(rArmOuter - 0.102f), py(0.525f), px(rArmOuter - 0.105f), py(0.495f))
                cubicTo(px(rArmOuter - 0.108f), py(0.445f), px(0.50f + waistW + 0.06f), py(0.388f), px(0.50f + waistW + 0.025f), py(0.345f))
                cubicTo(px(rWaist), py(0.425f), px(rHip + 0.005f), py(0.468f), px(rHip), py(0.515f))
                cubicTo(px(rHip - 0.005f), py(0.585f), px(0.685f), py(0.655f), px(0.665f), py(0.725f))
                cubicTo(px(0.650f), py(0.790f), px(0.642f), py(0.865f), px(0.655f), py(0.915f))
                cubicTo(px(0.692f), py(0.928f), px(0.725f), py(0.946f), px(0.715f), py(0.962f))
                cubicTo(px(0.695f), py(0.978f), px(0.585f), py(0.978f), px(0.562f), py(0.962f))
                cubicTo(px(0.548f), py(0.948f), px(0.552f), py(0.928f), px(0.558f), py(0.912f))
                cubicTo(px(0.560f), py(0.795f), px(0.545f), py(0.675f), px(0.525f), py(0.578f))
                quadraticTo(px(0.50f), py(0.564f), px(0.475f), py(0.578f))
                cubicTo(px(0.455f), py(0.675f), px(0.440f), py(0.795f), px(0.442f), py(0.912f))
                cubicTo(px(0.448f), py(0.928f), px(0.452f), py(0.948f), px(0.438f), py(0.962f))
                cubicTo(px(0.415f), py(0.978f), px(0.305f), py(0.978f), px(0.285f), py(0.962f))
                cubicTo(px(0.275f), py(0.946f), px(0.308f), py(0.928f), px(0.345f), py(0.915f))
                cubicTo(px(0.358f), py(0.865f), px(0.350f), py(0.790f), px(0.335f), py(0.725f))
                cubicTo(px(0.315f), py(0.655f), px(lHip + 0.005f), py(0.585f), px(lHip), py(0.515f))
                cubicTo(px(lHip - 0.005f), py(0.468f), px(lWaist), py(0.425f), px(0.50f - waistW - 0.025f), py(0.345f))
                cubicTo(px(0.50f - waistW - 0.06f), py(0.388f), px(lArmOuter + 0.108f), py(0.445f), px(lArmOuter + 0.105f), py(0.495f))
                cubicTo(px(lArmOuter + 0.102f), py(0.525f), px(lArmOuter + 0.055f), py(0.532f), px(lArmOuter + 0.035f), py(0.505f))
                cubicTo(px(lArmOuter + 0.015f), py(0.468f), px(lArmOuter + 0.005f), py(0.425f), px(lArmOuter), py(0.365f))
                cubicTo(px(lArmOuter - 0.01f), py(0.305f), px(lShoulder - 0.085f), py(0.248f), px(lShoulder), py(0.228f))
                cubicTo(px(lShoulder + 0.03f), py(0.216f), px(0.39f), py(0.212f), px(0.432f), py(0.205f))
                lineTo(px(0.438f), py(0.175f))
                cubicTo(px(0.408f), py(0.168f), px(0.378f), py(0.145f), px(0.375f), py(0.105f))
                cubicTo(px(0.370f), py(0.062f), px(0.415f), py(0.032f), px(0.50f), py(0.032f))
                close()
            }
        }
    }
}

/**
 * Unified 360° exact-area gravity fluid engine on Android (matching iOS FluidGravityEngine):
 * - Smooth spring-damper 360° gravity tracking (upright, sideways, diagonal, upside-down)
 * - Exact interior area conservation at every angle (fills both shoes cleanly at 5%-10%)
 * - Zero particle vibration, zero flashing
 */
private class AndroidFluidMetaballEngine {
    data class SurfaceSolution(val dSurface: Float, val minD: Float, val maxD: Float)
    class PourDrop(
        var depthFrac: Float,
        var velFrac: Float,
        val tangentFrac: Float,
        val radius: Float,
        var delay: Float,
        val color: Color,
        var hasSplashed: Boolean = false
    )
    class SplashRing(
        val depth: Float,
        val tangentOffset: Float,
        var age: Float,
        val color: Color
    )

    val pourDrops = ArrayList<PourDrop>()
    val splashRings = ArrayList<SplashRing>()
    private var lastPourTrigger = 0

    fun triggerPourIfNeeded(trigger: Int, color: Color) {
        if (trigger == lastPourTrigger) return
        lastPourTrigger = trigger
        if (trigger <= 0) return
        val offsets = floatArrayOf(-0.07f, 0.03f, -0.02f, 0.08f, -0.05f, 0.01f)
        val radii = floatArrayOf(11f, 13f, 9f, 11.5f, 8.5f, 10f)
        val delays = floatArrayOf(0f, 0.045f, 0.09f, 0.135f, 0.18f, 0.22f)
        for (i in offsets.indices) {
            pourDrops.add(
                PourDrop(
                    depthFrac = -0.06f,
                    velFrac = 0.55f + (i % 3) * 0.18f,
                    tangentFrac = offsets[i],
                    radius = radii[i],
                    delay = delays[i],
                    color = color
                )
            )
        }
    }

    fun updatePourDrops(dt: Float, surface: SurfaceSolution, width: Float) {
        val span = max(40f, surface.maxD - surface.minD)
        val surfaceFrac = (surface.dSurface - surface.minD) / span
        for (i in pourDrops.lastIndex downTo 0) {
            val d = pourDrops[i]
            if (d.delay > 0f) {
                d.delay -= dt
                continue
            }
            d.velFrac += 3.6f * dt
            d.depthFrac += d.velFrac * dt
            if (d.depthFrac >= surfaceFrac - 0.01f) {
                if (!d.hasSplashed) {
                    d.hasSplashed = true
                    waveEnergy = max(waveEnergy, 0.72f).coerceAtMost(1f)
                    splashRings.add(SplashRing(surface.dSurface, d.tangentFrac * width, 0f, d.color))
                }
                pourDrops.removeAt(i)
            }
        }
        for (i in splashRings.lastIndex downTo 0) {
            splashRings[i].age += dt
            if (splashRings[i].age > 0.45f) splashRings.removeAt(i)
        }
    }

    private val gridW = 64
    private val gridH = 128
    private var sampleX = FloatArray(0)
    private var sampleY = FloatArray(0)
    private var projScratch = FloatArray(0)
    private var cachedKey = ""

    var fluidAngle: Float = 0f
        private set
    private var angularVelocity: Float = 0f
    var waveEnergy: Float = 0f
        private set
    var wavePhase1: Float = 0f
        private set
    var wavePhase2: Float = 0f
        private set
    var sloshTilt: Float = 0f
        private set
    private var sloshTiltVelocity: Float = 0f
    var smoothedProgress: Float = -1f
        private set

    private var lastTimeSec = 0.0
    private var initializedAngle = false

    fun ensureMaskFromBitmap(key: String, size: Size, maskBmp: Bitmap) {
        if (key == cachedKey && sampleX.isNotEmpty()) return
        if (size.width <= 10f || size.height <= 10f) return
        cachedKey = key

        val bmp = Bitmap.createBitmap(gridW, gridH, Bitmap.Config.ALPHA_8)
        val c = AndroidCanvas(bmp)
        val imgAspect = maskBmp.width.toFloat() / maskBmp.height.coerceAtLeast(1).toFloat()
        val viewAspect = size.width / size.height.coerceAtLeast(1f)
        val drawW: Float
        val drawH: Float
        if (imgAspect > viewAspect) {
            drawW = gridW.toFloat()
            drawH = (size.width / imgAspect) / size.height * gridH
        } else {
            drawH = gridH.toFloat()
            drawW = (size.height * imgAspect) / size.width * gridW
        }
        val left = (gridW - drawW) * 0.5f
        val top = (gridH - drawH) * 0.5f
        c.drawBitmap(maskBmp, null, android.graphics.RectF(left, top, left + drawW, top + drawH), null)
        buildSamplesFromAlphaBitmap(bmp)
    }

    fun ensureMask(key: String, size: Size, composePath: Path) {
        if (key == cachedKey && sampleX.isNotEmpty()) return
        if (size.width <= 10f || size.height <= 10f) return
        cachedKey = key

        val bmp = Bitmap.createBitmap(gridW, gridH, Bitmap.Config.ALPHA_8)
        val c = AndroidCanvas(bmp)
        c.scale(gridW / size.width, gridH / size.height)
        val paint = AndroidPaint().apply {
            isAntiAlias = false
            style = AndroidPaint.Style.FILL
            color = android.graphics.Color.WHITE
        }
        c.drawPath(composePath.asAndroidPath(), paint)
        buildSamplesFromAlphaBitmap(bmp)
    }

    private fun buildSamplesFromAlphaBitmap(bmp: Bitmap) {
        val total = gridW * gridH
        val pixels = IntArray(total)
        bmp.getPixels(pixels, 0, gridW, 0, 0, gridW, gridH)
        bmp.recycle()

        val rawX = ArrayList<Float>(total / 2)
        val rawY = ArrayList<Float>(total / 2)
        for (y in 0 until gridH) {
            val ny = (y + 0.5f) / gridH
            val rowOff = y * gridW
            for (x in 0 until gridW) {
                if (((pixels[rowOff + x] ushr 24) and 0xFF) > 72) {
                    rawX.add((x + 0.5f) / gridW)
                    rawY.add(ny)
                }
            }
        }
        if (rawX.isEmpty()) {
            sampleX = FloatArray(0)
            sampleY = FloatArray(0)
            projScratch = FloatArray(0)
            return
        }
        val stride = max(1, rawX.size / 800)
        val outCount = (rawX.size + stride - 1) / stride
        sampleX = FloatArray(outCount)
        sampleY = FloatArray(outCount)
        var dst = 0
        var src = 0
        while (src < rawX.size && dst < outCount) {
            sampleX[dst] = rawX[src]
            sampleY[dst] = rawY[src]
            dst++
            src += stride
        }
        projScratch = FloatArray(outCount)
    }

    fun step(
        nowSec: Double,
        progress: Double,
        gravityX: Float,
        gravityY: Float,
        accelX: Float,
        accelY: Float,
        splashEnergy: Float
    ) {
        val clampedProgress = progress.toFloat().coerceIn(0f, 1f)
        val rawDt = if (lastTimeSec == 0.0) 1.0 / 60.0 else (nowSec - lastTimeSec)
        lastTimeSec = nowSec
        val dt = rawDt.toFloat().coerceIn(1f / 120f, 1f / 30f)

        if (smoothedProgress < 0f) {
            smoothedProgress = 0f
            if (clampedProgress > 0.01f) {
                waveEnergy = max(waveEnergy, 0.28f)
            }
        }
        val pAlpha = 1f - exp(-5.2f * dt)
        smoothedProgress += (clampedProgress - smoothedProgress) * pAlpha

        val gMag = hypot(gravityX, gravityY)
        val targetAngle = if (gMag > 0.001f) atan2(gravityX / gMag, gravityY / gMag) else 0f
        if (!initializedAngle) {
            fluidAngle = targetAngle
            initializedAngle = true
        }

        val tx = cos(fluidAngle)
        val ty = -sin(fluidAngle)
        val lateralAccel = accelX * tx + accelY * ty

        val subDt = dt * 0.5f
        val stiffness = 28f
        val damping = 7.6f
        repeat(2) {
            val delta = wrapPi(targetAngle - fluidAngle)
            val torque = delta * stiffness - angularVelocity * damping + lateralAccel * 5.2f
            angularVelocity = (angularVelocity + torque * subDt).coerceIn(-11f, 11f)
            fluidAngle = wrapPi(fluidAngle + angularVelocity * subDt)
        }

        val sloshDrive = -angularVelocity * 0.10f - lateralAccel * 0.16f
        sloshTiltVelocity += (sloshDrive - sloshTilt * 20f - sloshTiltVelocity * 4.4f) * dt
        sloshTilt = (sloshTilt + sloshTiltVelocity * dt).coerceIn(-0.22f, 0.22f)

        val motionExcite = (abs(angularVelocity) * 0.22f + abs(lateralAccel) * 0.50f + splashEnergy * 0.95f)
            .coerceAtMost(1f)
        waveEnergy = max(waveEnergy * exp(-2.8f * dt), motionExcite)

        wavePhase1 += dt * (2.2f + waveEnergy * 3.6f)
        wavePhase2 += dt * (3.1f + waveEnergy * 4.6f)
    }

    fun solveSurfaceDepth(size: Size, effGx: Float, effGy: Float): SurfaceSolution {
        val w = size.width
        val h = size.height
        val count = sampleX.size
        if (count == 0) {
            val c0 = 0f
            val c1 = w * effGx
            val c2 = h * effGy
            val c3 = w * effGx + h * effGy
            val minD = min(min(c0, c1), min(c2, c3))
            val maxD = max(max(c0, c1), max(c2, c3))
            return SurfaceSolution(maxD - smoothedProgress * (maxD - minD), minD, maxD)
        }

        var minD = Float.POSITIVE_INFINITY
        var maxD = Float.NEGATIVE_INFINITY
        for (i in 0 until count) {
            val d = sampleX[i] * w * effGx + sampleY[i] * h * effGy
            projScratch[i] = d
            if (d < minD) minD = d
            if (d > maxD) maxD = d
        }

        val p = smoothedProgress.coerceIn(0f, 1f)
        if (p >= 0.996f) return SurfaceSolution(minD - 24f, minD, maxD)
        if (p <= 0.002f) return SurfaceSolution(maxD + 24f, minD, maxD)

        val targetInside = (count * p).roundToInt()
        var lo = minD
        var hi = maxD
        repeat(10) {
            val mid = (lo + hi) * 0.5f
            var filled = 0
            for (i in 0 until count) {
                if (projScratch[i] >= mid) filled++
            }
            if (filled > targetInside) lo = mid else hi = mid
        }
        val dArea = (lo + hi) * 0.5f
        val dLinear = maxD - p * (maxD - minD)
        return SurfaceSolution(dArea * 0.76f + dLinear * 0.24f, minD, maxD)
    }

    private fun wrapPi(angle: Float): Float {
        val twoPi = (2.0 * PI).toFloat()
        var a = angle % twoPi
        if (a > PI.toFloat()) a -= twoPi
        if (a < -PI.toFloat()) a += twoPi
        return a
    }
}

private fun DrawScope.drawGravityFluid(
    engine: AndroidFluidMetaballEngine,
    nowSec: Double,
    segments: List<DrinkColorSegment>,
    accentColor: Color
) {
    val p = engine.smoothedProgress
    if (p <= 0.003f && engine.pourDrops.isEmpty() && engine.splashRings.isEmpty()) return

    val angle = engine.fluidAngle
    val gx = sin(angle)
    val gy = cos(angle)
    val tx = gy
    val ty = -gx

    val surface = engine.solveSurfaceDepth(size, gx, gy)
    engine.updatePourDrops(1f / 60f, surface, size.width)
    val dSurface = surface.dSurface

    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val sCenter = cx * tx + cy * ty
    val diag = hypot(size.width, size.height)
    val halfSpan = diag * 0.68f
    val deepOffset = diag * 1.15f

    val edgeDamp = min(1f, min(p / 0.045f, (1f - p) / 0.045f))
    val waveAmp = (4.5f + engine.waveEnergy * 24f) * edgeDamp
    val k1 = (2f * PI.toFloat()) / max(160f, size.width * 0.92f)
    val k2 = (2f * PI.toFloat()) / max(80f, size.width * 0.46f)
    val sloshSlope = engine.sloshTilt * 0.35f * edgeDamp

    val steps = 88
    val sStart = sCenter - halfSpan
    val sEnd = sCenter + halfSpan

    fun ptX(depth: Float, s: Float) = depth * gx + s * tx
    fun ptY(depth: Float, s: Float) = depth * gy + s * ty

    val primaryColor = segments.lastOrNull()?.let { Color(it.colorHex) } ?: accentColor
    val colors = when {
        segments.isEmpty() -> listOf(accentColor.copy(alpha = 0.88f), accentColor)
        segments.size == 1 -> {
            val c = Color(segments[0].colorHex)
            listOf(c.copy(alpha = 0.86f), c)
        }
        else -> segments.reversed().map { Color(it.colorHex) }
    }

    val backWave = Path().apply {
        moveTo(ptX(dSurface + deepOffset, sStart), ptY(dSurface + deepOffset, sStart))
        var prevX = 0f
        var prevY = 0f
        for (i in 0..steps) {
            val frac = i.toFloat() / steps
            val s = sStart + frac * (sEnd - sStart)
            val relS = s - sCenter
            val w = sin(relS * k1 * 1.15f + engine.wavePhase1 * 0.85f + 1.5f) * (waveAmp * 0.78f) +
                relS * (-sloshSlope * 0.55f)
            val d = dSurface - w - waveAmp * 0.25f
            val x = ptX(d, s)
            val y = ptY(d, s)
            if (i == 0) {
                lineTo(x, y)
            } else {
                quadraticTo(prevX, prevY, (prevX + x) * 0.5f, (prevY + y) * 0.5f)
            }
            prevX = x
            prevY = y
        }
        lineTo(prevX, prevY)
        lineTo(ptX(dSurface + deepOffset, sEnd), ptY(dSurface + deepOffset, sEnd))
        close()
    }
    drawPath(backWave, color = primaryColor.copy(alpha = 0.42f))

    val crestLine = Path()
    val frontWave = Path().apply {
        moveTo(ptX(dSurface + deepOffset, sStart), ptY(dSurface + deepOffset, sStart))
        var prevX = 0f
        var prevY = 0f
        for (i in 0..steps) {
            val frac = i.toFloat() / steps
            val s = sStart + frac * (sEnd - sStart)
            val relS = s - sCenter
            val primary = sin(relS * k1 + engine.wavePhase1) * waveAmp
            val harmonic = cos(relS * k2 - engine.wavePhase2) * (waveAmp * 0.32f)
            val slosh = relS * sloshSlope
            val d = dSurface - (primary + harmonic + slosh)
            val x = ptX(d, s)
            val y = ptY(d, s)
            if (i == 0) {
                lineTo(x, y)
                crestLine.moveTo(x, y)
            } else {
                val midX = (prevX + x) * 0.5f
                val midY = (prevY + y) * 0.5f
                quadraticTo(prevX, prevY, midX, midY)
                crestLine.quadraticTo(prevX, prevY, midX, midY)
            }
            prevX = x
            prevY = y
        }
        lineTo(prevX, prevY)
        crestLine.lineTo(prevX, prevY)
        lineTo(ptX(dSurface + deepOffset, sEnd), ptY(dSurface + deepOffset, sEnd))
        close()
    }

    val gradStart = Offset(ptX(dSurface, sCenter), ptY(dSurface, sCenter))
    val gradEnd = Offset(ptX(max(dSurface + 12f, surface.maxD), sCenter), ptY(max(dSurface + 12f, surface.maxD), sCenter))
    drawPath(
        path = frontWave,
        brush = Brush.linearGradient(colors = colors, start = gradStart, end = gradEnd)
    )

    if (edgeDamp > 0.05f) {
        drawPath(
            path = crestLine,
            color = Color.White.copy(alpha = 0.32f * edgeDamp),
            style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    val thickness = surface.maxD - dSurface
    if (thickness > 36f) {
        for (b in 0 until 7) {
            val seed = b * 1.73
            val cycle = ((nowSec * (0.20 + (b % 3) * 0.06) + seed) % 1.0).toFloat()
            val tangentSpread = ((sin(seed * 4.1) + cos(nowSec * 0.9 + seed) * 0.14).toFloat()) *
                (min(size.width, size.height) * 0.28f)
            val bubbleDepth = surface.maxD - 10f - cycle * max(16f, thickness - 22f)
            if (bubbleDepth > dSurface + 12f) {
                val r = 3.2f + (b % 3) * 2.0f
                val alpha = 0.25f * (1f - cycle) * min(1f, cycle * 5f)
                drawCircle(
                    color = Color.White.copy(alpha = alpha),
                    radius = r,
                    center = Offset(ptX(bubbleDepth, sCenter + tangentSpread), ptY(bubbleDepth, sCenter + tangentSpread))
                )
            }
        }
    }

    // Falling glossy droplets pouring from the top when a new drink is logged
    val span = max(40f, surface.maxD - surface.minD)
    for (drop in engine.pourDrops) {
        if (drop.delay > 0f) continue
        val depth = surface.minD + drop.depthFrac * span
        val cxDrop = ptX(depth, sCenter + drop.tangentFrac * size.width)
        val cyDrop = ptY(depth, sCenter + drop.tangentFrac * size.width)
        drawCircle(color = drop.color.copy(alpha = 0.94f), radius = drop.radius, center = Offset(cxDrop, cyDrop))
        drawCircle(
            color = Color.White.copy(alpha = 0.6f),
            radius = drop.radius * 0.28f,
            center = Offset(cxDrop - drop.radius * 0.25f, cyDrop - drop.radius * 0.25f)
        )
    }
    for (ring in engine.splashRings) {
        val frac = ring.age / 0.45f
        val alpha = (1f - frac).coerceAtLeast(0f)
        val spread = frac * 34f
        val arcHeight = sin(frac * PI).toFloat() * 20f
        for (side in floatArrayOf(-1f, 1f)) {
            val bx = ptX(ring.depth - arcHeight, sCenter + ring.tangentOffset + side * spread)
            val by = ptY(ring.depth - arcHeight, sCenter + ring.tangentOffset + side * spread)
            drawCircle(
                color = ring.color.copy(alpha = 0.85f * alpha),
                radius = max(2.2f, 6f * (1f - frac * 0.7f)),
                center = Offset(bx, by)
            )
        }
    }
}

/**
 * Builds a razor-clean character fill mask:
 * The raw flood-filled character mask extends 1px *outside* the black ink outline (`mask=255, line=0`),
 * which creates a fuzzy colored halo around legs/shoes when upscaled on high-DPI Android displays.
 *
 * 1. Pass 1 (8-connected 1px inward erosion): removes the outer overshoot completely.
 * 2. Pass 2 (4-connected 1px inward erosion): pulls the edge cleanly into the solid center of the ink stroke.
 * 3. Pass 3 (clamped 3x3 Gaussian smooth): anti-aliases the boundary *strictly inside* the ink stroke so
 *    zero colored pixels ever bleed outside the outline and zero gaps appear inside.
 */
private fun buildCleanInwardMask(src: Bitmap): Bitmap {
    val w = src.width
    val h = src.height
    if (w < 6 || h < 6) return src
    val total = w * h
    val srcPx = IntArray(total)
    src.getPixels(srcPx, 0, w, 0, 0, w, h)

    val orig = IntArray(total) { (srcPx[it] ushr 24) and 0xFF }

    // Pass 1: 8-connected 1px inward erosion (removes outer 1px overshoot & diagonal stairsteps)
    val eroded1 = IntArray(total)
    for (y in 1 until h - 1) {
        val row = y * w
        val up = row - w
        val down = row + w
        for (x in 1 until w - 1) {
            val idx = row + x
            if (orig[idx] > 128 &&
                orig[idx - 1] > 128 && orig[idx + 1] > 128 &&
                orig[up + x] > 128 && orig[down + x] > 128 &&
                orig[up + x - 1] > 128 && orig[up + x + 1] > 128 &&
                orig[down + x - 1] > 128 && orig[down + x + 1] > 128
            ) {
                eroded1[idx] = 255
            }
        }
    }

    // Pass 2: 4-connected 1px inward erosion (lands boundary dead-center under the opaque black ink stroke)
    val eroded2 = IntArray(total)
    for (y in 1 until h - 1) {
        val row = y * w
        val up = row - w
        val down = row + w
        for (x in 1 until w - 1) {
            val idx = row + x
            if (eroded1[idx] == 255 &&
                eroded1[idx - 1] == 255 && eroded1[idx + 1] == 255 &&
                eroded1[up + x] == 255 && eroded1[down + x] == 255
            ) {
                eroded2[idx] = 255
            }
        }
    }

    // Pass 3: Smooth 3x3 Gaussian anti-alias strictly clamped inside eroded1 (guaranteed zero outer bleed!)
    val out = IntArray(total)
    for (y in 1 until h - 1) {
        val row = y * w
        val up = row - w
        val down = row + w
        for (x in 1 until w - 1) {
            val idx = row + x
            if (eroded1[idx] == 0) {
                out[idx] = 0
                continue
            }
            val c = eroded2[idx]
            val l = eroded2[idx - 1]
            val r = eroded2[idx + 1]
            val t = eroded2[up + x]
            val b = eroded2[down + x]
            val a = if (c == l && c == r && c == t && c == b) {
                c
            } else {
                val tl = eroded2[up + x - 1]
                val tr = eroded2[up + x + 1]
                val bl = eroded2[down + x - 1]
                val br = eroded2[down + x + 1]
                (c * 4 + (l + r + t + b) * 2 + tl + tr + bl + br + 8) ushr 4
            }
            out[idx] = (a shl 24) or 0x00FFFFFF
        }
    }

    return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
        setPixels(out, 0, w, 0, 0, w, h)
    }
}

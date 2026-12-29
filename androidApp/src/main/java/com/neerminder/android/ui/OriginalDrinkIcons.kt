package com.neerminder.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 100% Original, distinct vector drink icons so every beverage on Android has its own unique silhouette
 * (coffee beans, coconut with straw, citrus wheel, foamy beer stein, teacup, blender, etc.).
 */
@Composable
fun OriginalDrinkIcon(
    iconKey: String,
    color: Color,
    size: Dp = 24.dp,
    monochromeWhite: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val primary = if (monochromeWhite) Color.White else color
        val soft = primary.copy(alpha = 0.25f)
        val detail = Color.White.copy(alpha = 0.92f)
        val lw = (min(w, h) * 0.068f).coerceAtLeast(2.2f)
        val stroke = Stroke(width = lw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        fun px(x: Float) = x * w
        fun py(y: Float) = y * h

        when (iconKey) {
            "water_drop", "drop" -> {
                val drop = Path().apply {
                    moveTo(px(0.50f), py(0.08f))
                    cubicTo(px(0.64f), py(0.28f), px(0.84f), py(0.46f), px(0.82f), py(0.62f))
                    cubicTo(px(0.80f), py(0.82f), px(0.67f), py(0.92f), px(0.50f), py(0.92f))
                    cubicTo(px(0.33f), py(0.92f), px(0.20f), py(0.82f), px(0.18f), py(0.62f))
                    cubicTo(px(0.16f), py(0.46f), px(0.36f), py(0.28f), px(0.50f), py(0.08f))
                    close()
                }
                drawPath(drop, primary)
                val shine = Path().apply {
                    moveTo(px(0.35f), py(0.56f))
                    quadraticTo(px(0.32f), py(0.72f), px(0.45f), py(0.78f))
                }
                drawPath(shine, detail, style = Stroke(lw * 1.15f, cap = StrokeCap.Round))
            }

            "coffee_beans", "coffee" -> {
                drawCoffeeBean(Offset(px(0.38f), py(0.44f)), w * 0.22f, h * 0.30f, -26f, primary, detail, lw)
                drawCoffeeBean(Offset(px(0.65f), py(0.62f)), w * 0.20f, h * 0.27f, 30f, primary.copy(alpha = 0.88f), detail, lw)
            }

            "tea_cup", "tea" -> {
                val cup = Path().apply {
                    moveTo(px(0.16f), py(0.36f))
                    lineTo(px(0.72f), py(0.36f))
                    cubicTo(px(0.72f), py(0.64f), px(0.60f), py(0.78f), px(0.44f), py(0.78f))
                    cubicTo(px(0.28f), py(0.78f), px(0.16f), py(0.64f), px(0.16f), py(0.36f))
                    close()
                }
                drawPath(cup, primary)
                val hdl = Path().apply {
                    moveTo(px(0.70f), py(0.43f))
                    cubicTo(px(0.90f), py(0.42f), px(0.90f), py(0.65f), px(0.70f), py(0.64f))
                }
                drawPath(hdl, primary, style = Stroke(lw * 1.25f, cap = StrokeCap.Round))
                drawRoundRect(primary.copy(alpha = 0.72f), Offset(px(0.14f), py(0.81f)), Size(w * 0.62f, h * 0.08f), CornerRadius(h * 0.04f))
                drawLine(detail, Offset(px(0.46f), py(0.36f)), Offset(px(0.46f), py(0.50f)), strokeWidth = lw * 0.8f)
                drawRoundRect(detail, Offset(px(0.39f), py(0.50f)), Size(w * 0.14f, h * 0.14f), CornerRadius(3f))
            }

            "sparkling_bottle", "sparkles" -> {
                val b = Path().apply {
                    moveTo(px(0.42f), py(0.12f))
                    lineTo(px(0.58f), py(0.12f))
                    lineTo(px(0.58f), py(0.26f))
                    quadraticTo(px(0.72f), py(0.30f), px(0.72f), py(0.42f))
                    lineTo(px(0.72f), py(0.86f))
                    quadraticTo(px(0.72f), py(0.92f), px(0.64f), py(0.92f))
                    lineTo(px(0.36f), py(0.92f))
                    quadraticTo(px(0.28f), py(0.92f), px(0.28f), py(0.86f))
                    lineTo(px(0.28f), py(0.42f))
                    quadraticTo(px(0.28f), py(0.30f), px(0.42f), py(0.26f))
                    close()
                }
                drawPath(b, primary)
                drawRoundRect(primary.copy(alpha = 0.72f), Offset(px(0.39f), py(0.06f)), Size(w * 0.22f, h * 0.07f), CornerRadius(3f))
                drawCircle(detail, w * 0.06f, Offset(px(0.44f), py(0.72f)))
                drawCircle(detail, w * 0.05f, Offset(px(0.57f), py(0.62f)))
                drawCircle(detail, w * 0.045f, Offset(px(0.48f), py(0.50f)))
            }

            "coconut_straw" -> {
                val straw = Path().apply {
                    moveTo(px(0.54f), py(0.44f))
                    lineTo(px(0.67f), py(0.14f))
                    lineTo(px(0.84f), py(0.14f))
                }
                drawPath(straw, primary.copy(alpha = 0.78f), style = Stroke(lw * 1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                val shell = Path().apply {
                    moveTo(px(0.14f), py(0.46f))
                    cubicTo(px(0.14f), py(0.76f), px(0.30f), py(0.90f), px(0.50f), py(0.90f))
                    cubicTo(px(0.70f), py(0.90f), px(0.86f), py(0.76f), px(0.86f), py(0.46f))
                    close()
                }
                drawPath(shell, primary)
                drawOval(primary.copy(alpha = 0.35f), Offset(px(0.14f), py(0.36f)), Size(w * 0.72f, h * 0.22f))
                drawOval(primary, Offset(px(0.14f), py(0.36f)), Size(w * 0.72f, h * 0.22f), style = stroke)
                drawOval(detail, Offset(px(0.23f), py(0.41f)), Size(w * 0.54f, h * 0.12f))
            }

            "citrus_slice", "citrus" -> {
                drawCircle(primary, w * 0.40f, Offset(px(0.50f), py(0.50f)))
                drawCircle(detail, w * 0.32f, Offset(px(0.50f), py(0.50f)), style = Stroke(lw))
                val cx = px(0.50f)
                val cy = py(0.50f)
                val r = w * 0.31f
                for (i in 0 until 6) {
                    val a = i * (PI / 3.0)
                    drawLine(detail, Offset(cx, cy), Offset(cx + cos(a).toFloat() * r, cy + sin(a).toFloat() * r), strokeWidth = lw * 0.95f, cap = StrokeCap.Round)
                }
                drawCircle(detail, w * 0.06f, Offset(cx, cy))
            }

            "sports_runner" -> {
                drawRoundRect(primary.copy(alpha = 0.75f), Offset(px(0.42f), py(0.07f)), Size(w * 0.16f, h * 0.10f), CornerRadius(3f))
                drawRoundRect(primary, Offset(px(0.32f), py(0.16f)), Size(w * 0.36f, h * 0.10f), CornerRadius(4f))
                val body = Path().apply {
                    moveTo(px(0.30f), py(0.28f))
                    lineTo(px(0.70f), py(0.28f))
                    lineTo(px(0.74f), py(0.44f))
                    lineTo(px(0.68f), py(0.52f))
                    lineTo(px(0.73f), py(0.60f))
                    lineTo(px(0.72f), py(0.90f))
                    lineTo(px(0.28f), py(0.90f))
                    lineTo(px(0.27f), py(0.60f))
                    lineTo(px(0.32f), py(0.52f))
                    lineTo(px(0.26f), py(0.44f))
                    close()
                }
                drawPath(body, primary)
                drawRoundRect(detail, Offset(px(0.36f), py(0.66f)), Size(w * 0.28f, h * 0.07f), CornerRadius(3f))
            }

            "energy_bolt", "bolt" -> {
                drawRoundRect(primary, Offset(px(0.26f), py(0.14f)), Size(w * 0.48f, h * 0.76f), CornerRadius(w * 0.10f))
                drawRoundRect(primary.copy(alpha = 0.68f), Offset(px(0.32f), py(0.08f)), Size(w * 0.36f, h * 0.08f), CornerRadius(3f))
                val bolt = Path().apply {
                    moveTo(px(0.55f), py(0.28f))
                    lineTo(px(0.38f), py(0.54f))
                    lineTo(px(0.50f), py(0.54f))
                    lineTo(px(0.45f), py(0.76f))
                    lineTo(px(0.63f), py(0.48f))
                    lineTo(px(0.51f), py(0.48f))
                    close()
                }
                drawPath(bolt, detail)
            }

            "shaker_bottle" -> {
                drawRoundRect(primary.copy(alpha = 0.75f), Offset(px(0.24f), py(0.16f)), Size(w * 0.52f, h * 0.12f), CornerRadius(5f))
                drawRoundRect(primary, Offset(px(0.36f), py(0.08f)), Size(w * 0.20f, h * 0.10f), CornerRadius(4f))
                val shaker = Path().apply {
                    moveTo(px(0.26f), py(0.30f))
                    lineTo(px(0.74f), py(0.30f))
                    lineTo(px(0.67f), py(0.90f))
                    lineTo(px(0.33f), py(0.90f))
                    close()
                }
                drawPath(shaker, primary)
                listOf(0.46f, 0.58f, 0.70f).forEach { y ->
                    drawLine(detail, Offset(px(0.44f), py(y)), Offset(px(0.60f), py(y)), strokeWidth = lw * 0.9f, cap = StrokeCap.Round)
                }
            }

            "blender_jar", "blender" -> {
                drawLine(primary, Offset(px(0.50f), py(0.32f)), Offset(px(0.62f), py(0.08f)), strokeWidth = lw * 1.4f, cap = StrokeCap.Round)
                drawArc(primary.copy(alpha = 0.48f), 180f, 180f, true, Offset(px(0.24f), py(0.14f)), Size(w * 0.52f, h * 0.44f))
                val cup = Path().apply {
                    moveTo(px(0.24f), py(0.38f))
                    lineTo(px(0.76f), py(0.38f))
                    lineTo(px(0.66f), py(0.90f))
                    lineTo(px(0.34f), py(0.90f))
                    close()
                }
                drawPath(cup, primary)
                val wave = Path().apply {
                    moveTo(px(0.30f), py(0.62f))
                    cubicTo(px(0.42f), py(0.54f), px(0.58f), py(0.70f), px(0.70f), py(0.62f))
                }
                drawPath(wave, detail, style = stroke)
            }

            "milk_bottle", "milk" -> {
                drawRoundRect(primary.copy(alpha = 0.78f), Offset(px(0.34f), py(0.08f)), Size(w * 0.32f, h * 0.08f), CornerRadius(4f))
                val b = Path().apply {
                    moveTo(px(0.38f), py(0.16f))
                    lineTo(px(0.62f), py(0.16f))
                    lineTo(px(0.62f), py(0.30f))
                    cubicTo(px(0.62f), py(0.36f), px(0.74f), py(0.38f), px(0.74f), py(0.46f))
                    lineTo(px(0.74f), py(0.88f))
                    lineTo(px(0.26f), py(0.88f))
                    lineTo(px(0.26f), py(0.46f))
                    cubicTo(px(0.26f), py(0.38f), px(0.38f), py(0.36f), px(0.38f), py(0.30f))
                    close()
                }
                drawPath(b, primary)
                drawCircle(detail, w * 0.09f, Offset(px(0.50f), py(0.64f)))
            }

            "skim_milk_bottle", "plant_carton" -> {
                val roof = Path().apply {
                    moveTo(px(0.30f), py(0.14f))
                    lineTo(px(0.70f), py(0.14f))
                    lineTo(px(0.76f), py(0.32f))
                    lineTo(px(0.24f), py(0.32f))
                    close()
                }
                drawPath(roof, primary.copy(alpha = 0.72f))
                drawRoundRect(primary, Offset(px(0.24f), py(0.32f)), Size(w * 0.52f, h * 0.58f), CornerRadius(5f))
                drawRoundRect(detail, Offset(px(0.30f), py(0.52f)), Size(w * 0.40f, h * 0.14f), CornerRadius(4f))
            }

            "hot_cocoa_mug", "mug" -> {
                drawOval(primary.copy(alpha = 0.48f), Offset(px(0.22f), py(0.18f)), Size(w * 0.48f, h * 0.24f))
                drawRoundRect(primary, Offset(px(0.20f), py(0.34f)), Size(w * 0.52f, h * 0.54f), CornerRadius(w * 0.10f))
                val hdl = Path().apply {
                    moveTo(px(0.72f), py(0.44f))
                    cubicTo(px(0.92f), py(0.44f), px(0.92f), py(0.72f), px(0.72f), py(0.72f))
                }
                drawPath(hdl, primary, style = Stroke(lw * 1.35f, cap = StrokeCap.Round))
                drawRoundRect(detail, Offset(px(0.30f), py(0.44f)), Size(w * 0.12f, h * 0.10f), CornerRadius(3f))
                drawRoundRect(detail, Offset(px(0.48f), py(0.46f)), Size(w * 0.12f, h * 0.10f), CornerRadius(3f))
            }

            "soup_bowl", "bowl" -> {
                drawLine(primary.copy(alpha = 0.78f), Offset(px(0.58f), py(0.46f)), Offset(px(0.84f), py(0.18f)), strokeWidth = lw * 1.4f, cap = StrokeCap.Round)
                val bowl = Path().apply {
                    moveTo(px(0.12f), py(0.46f))
                    lineTo(px(0.88f), py(0.46f))
                    cubicTo(px(0.86f), py(0.74f), px(0.68f), py(0.86f), px(0.50f), py(0.86f))
                    cubicTo(px(0.32f), py(0.86f), px(0.14f), py(0.74f), px(0.12f), py(0.46f))
                    close()
                }
                drawPath(bowl, primary)
                drawRoundRect(primary.copy(alpha = 0.8f), Offset(px(0.34f), py(0.84f)), Size(w * 0.32f, h * 0.08f), CornerRadius(4f))
            }

            "soda_bottle", "can" -> {
                drawRoundRect(primary.copy(alpha = 0.78f), Offset(px(0.41f), py(0.06f)), Size(w * 0.18f, h * 0.07f), CornerRadius(3f))
                val soda = Path().apply {
                    moveTo(px(0.43f), py(0.14f))
                    lineTo(px(0.57f), py(0.14f))
                    cubicTo(px(0.60f), py(0.28f), px(0.74f), py(0.34f), px(0.72f), py(0.46f))
                    lineTo(px(0.66f), py(0.64f))
                    lineTo(px(0.71f), py(0.90f))
                    lineTo(px(0.29f), py(0.90f))
                    lineTo(px(0.34f), py(0.64f))
                    lineTo(px(0.28f), py(0.46f))
                    cubicTo(px(0.26f), py(0.34f), px(0.40f), py(0.28f), px(0.43f), py(0.14f))
                    close()
                }
                drawPath(soda, primary)
                drawRoundRect(detail, Offset(px(0.33f), py(0.52f)), Size(w * 0.34f, h * 0.12f), CornerRadius(3f))
            }

            "beer_stein", "beer" -> {
                drawRoundRect(primary, Offset(px(0.20f), py(0.32f)), Size(w * 0.50f, h * 0.58f), CornerRadius(w * 0.08f))
                val hdl = Path().apply {
                    moveTo(px(0.70f), py(0.42f))
                    cubicTo(px(0.90f), py(0.42f), px(0.90f), py(0.76f), px(0.70f), py(0.76f))
                }
                drawPath(hdl, primary, style = Stroke(lw * 1.35f, cap = StrokeCap.Round))
                drawCircle(primary.copy(alpha = 0.45f), w * 0.11f, Offset(px(0.30f), py(0.28f)))
                drawCircle(primary.copy(alpha = 0.45f), w * 0.13f, Offset(px(0.45f), py(0.22f)))
                drawCircle(primary.copy(alpha = 0.45f), w * 0.11f, Offset(px(0.60f), py(0.27f)))
                drawLine(detail, Offset(px(0.35f), py(0.46f)), Offset(px(0.35f), py(0.78f)), strokeWidth = lw * 0.9f, cap = StrokeCap.Round)
                drawLine(detail, Offset(px(0.53f), py(0.46f)), Offset(px(0.53f), py(0.78f)), strokeWidth = lw * 0.9f, cap = StrokeCap.Round)
            }

            "wine_glass", "wine" -> {
                val bowl = Path().apply {
                    moveTo(px(0.28f), py(0.12f))
                    lineTo(px(0.72f), py(0.12f))
                    cubicTo(px(0.76f), py(0.42f), px(0.65f), py(0.58f), px(0.50f), py(0.58f))
                    cubicTo(px(0.35f), py(0.58f), px(0.24f), py(0.42f), px(0.28f), py(0.12f))
                    close()
                }
                drawPath(bowl, soft)
                drawPath(bowl, primary, style = stroke)
                val wine = Path().apply {
                    moveTo(px(0.31f), py(0.34f))
                    lineTo(px(0.69f), py(0.34f))
                    cubicTo(px(0.70f), py(0.48f), px(0.61f), py(0.57f), px(0.50f), py(0.57f))
                    cubicTo(px(0.39f), py(0.57f), px(0.30f), py(0.48f), px(0.31f), py(0.34f))
                    close()
                }
                drawPath(wine, primary)
                drawLine(primary, Offset(px(0.50f), py(0.58f)), Offset(px(0.50f), py(0.88f)), strokeWidth = lw * 1.3f, cap = StrokeCap.Round)
                drawLine(primary, Offset(px(0.32f), py(0.88f)), Offset(px(0.68f), py(0.88f)), strokeWidth = lw * 1.3f, cap = StrokeCap.Round)
            }

            "liquor_bottle" -> {
                drawRoundRect(primary.copy(alpha = 0.72f), Offset(px(0.42f), py(0.06f)), Size(w * 0.16f, h * 0.10f), CornerRadius(3f))
                val b = Path().apply {
                    moveTo(px(0.43f), py(0.16f))
                    lineTo(px(0.57f), py(0.16f))
                    lineTo(px(0.57f), py(0.30f))
                    lineTo(px(0.76f), py(0.38f))
                    lineTo(px(0.76f), py(0.90f))
                    lineTo(px(0.24f), py(0.90f))
                    lineTo(px(0.24f), py(0.38f))
                    lineTo(px(0.43f), py(0.30f))
                    close()
                }
                drawPath(b, primary)
                val dia = Path().apply {
                    moveTo(px(0.50f), py(0.50f))
                    lineTo(px(0.64f), py(0.64f))
                    lineTo(px(0.50f), py(0.78f))
                    lineTo(px(0.36f), py(0.64f))
                    close()
                }
                drawPath(dia, detail)
            }

            "milk_pitcher" -> {
                val jug = Path().apply {
                    moveTo(px(0.18f), py(0.24f))
                    lineTo(px(0.64f), py(0.24f))
                    lineTo(px(0.70f), py(0.90f))
                    lineTo(px(0.22f), py(0.90f))
                    lineTo(px(0.26f), py(0.38f))
                    close()
                }
                drawPath(jug, primary)
                val hdl = Path().apply {
                    moveTo(px(0.64f), py(0.32f))
                    cubicTo(px(0.90f), py(0.34f), px(0.88f), py(0.66f), px(0.69f), py(0.68f))
                }
                drawPath(hdl, primary, style = Stroke(lw * 1.3f, cap = StrokeCap.Round))
            }

            "kombucha_bottle", "kombucha" -> {
                drawRoundRect(primary.copy(alpha = 0.75f), Offset(px(0.40f), py(0.08f)), Size(w * 0.20f, h * 0.08f), CornerRadius(3f))
                val kb = Path().apply {
                    moveTo(px(0.41f), py(0.16f))
                    lineTo(px(0.59f), py(0.16f))
                    lineTo(px(0.59f), py(0.28f))
                    cubicTo(px(0.68f), py(0.32f), px(0.76f), py(0.38f), px(0.76f), py(0.48f))
                    lineTo(px(0.76f), py(0.88f))
                    lineTo(px(0.24f), py(0.88f))
                    lineTo(px(0.24f), py(0.48f))
                    cubicTo(px(0.24f), py(0.38f), px(0.32f), py(0.32f), px(0.41f), py(0.28f))
                    close()
                }
                drawPath(kb, primary)
                val leaf = Path().apply {
                    moveTo(px(0.50f), py(0.46f))
                    quadraticTo(px(0.66f), py(0.60f), px(0.50f), py(0.78f))
                    quadraticTo(px(0.34f), py(0.60f), px(0.50f), py(0.46f))
                }
                drawPath(leaf, detail)
            }

            "herbal_mug", "leaf" -> {
                val leafL = Path().apply {
                    moveTo(px(0.48f), py(0.38f))
                    quadraticTo(px(0.28f), py(0.30f), px(0.28f), py(0.14f))
                    quadraticTo(px(0.48f), py(0.18f), px(0.48f), py(0.38f))
                }
                drawPath(leafL, primary.copy(alpha = 0.72f))
                val leafR = Path().apply {
                    moveTo(px(0.48f), py(0.38f))
                    quadraticTo(px(0.50f), py(0.18f), px(0.70f), py(0.16f))
                    quadraticTo(px(0.70f), py(0.32f), px(0.48f), py(0.38f))
                }
                drawPath(leafR, primary)
                drawRoundRect(primary, Offset(px(0.20f), py(0.42f)), Size(w * 0.50f, h * 0.46f), CornerRadius(w * 0.12f))
                val hdl = Path().apply {
                    moveTo(px(0.70f), py(0.50f))
                    cubicTo(px(0.88f), py(0.50f), px(0.88f), py(0.74f), px(0.70f), py(0.74f))
                }
                drawPath(hdl, primary, style = Stroke(lw * 1.3f, cap = StrokeCap.Round))
            }

            "cocktail_glass", "cocktail" -> {
                val tri = Path().apply {
                    moveTo(px(0.18f), py(0.24f))
                    lineTo(px(0.82f), py(0.24f))
                    lineTo(px(0.50f), py(0.58f))
                    close()
                }
                drawPath(tri, primary)
                drawLine(primary, Offset(px(0.50f), py(0.58f)), Offset(px(0.50f), py(0.88f)), strokeWidth = lw * 1.3f, cap = StrokeCap.Round)
                drawLine(primary, Offset(px(0.32f), py(0.88f)), Offset(px(0.68f), py(0.88f)), strokeWidth = lw * 1.3f, cap = StrokeCap.Round)
                drawLine(primary.copy(alpha = 0.78f), Offset(px(0.52f), py(0.34f)), Offset(px(0.74f), py(0.12f)), strokeWidth = lw, cap = StrokeCap.Round)
            }

            else -> {
                val glass = Path().apply {
                    moveTo(px(0.20f), py(0.16f))
                    lineTo(px(0.80f), py(0.16f))
                    lineTo(px(0.70f), py(0.90f))
                    lineTo(px(0.30f), py(0.90f))
                    close()
                }
                drawPath(glass, soft)
                drawPath(glass, primary, style = stroke)
                val water = Path().apply {
                    moveTo(px(0.25f), py(0.42f))
                    cubicTo(px(0.40f), py(0.34f), px(0.60f), py(0.50f), px(0.75f), py(0.42f))
                    lineTo(px(0.68f), py(0.88f))
                    lineTo(px(0.32f), py(0.88f))
                    close()
                }
                drawPath(water, primary)
            }
        }
    }
}

private fun DrawScope.drawCoffeeBean(
    center: Offset,
    rx: Float,
    ry: Float,
    angleDeg: Float,
    fill: Color,
    crease: Color,
    lw: Float
) {
    rotate(degrees = angleDeg, pivot = center) {
        drawOval(
            color = fill,
            topLeft = Offset(center.x - rx, center.y - ry),
            size = Size(rx * 2f, ry * 2f)
        )
        val seam = Path().apply {
            moveTo(center.x, center.y - ry * 0.82f)
            cubicTo(
                center.x + rx * 0.42f, center.y - ry * 0.25f,
                center.x - rx * 0.42f, center.y + ry * 0.25f,
                center.x, center.y + ry * 0.82f
            )
        }
        drawPath(seam, crease, style = Stroke(lw * 0.95f, cap = StrokeCap.Round))
    }
}

@Composable
fun DrinkIconBadge(
    iconKey: String,
    tint: Color,
    size: Dp = 36.dp,
    iconSize: Dp = 21.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        OriginalDrinkIcon(iconKey = iconKey, color = tint, size = iconSize)
    }
}

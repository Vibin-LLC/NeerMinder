package com.neerminder.android.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.IconCompat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders crisp adaptive launcher shortcut icons using NeerMinder's original vector drink icons
 * tinted with each beverage's actual color (no generic "+" icon!).
 */
object ShortcutIconRenderer {

    private const val CANVAS_PX = 162 // 108dp adaptive icon @ 1.5x (high-DPI crisp on all launchers)

    fun createDrinkShortcutIcon(iconKey: String, colorHex: Long): IconCompat {
        val primary = colorHex.toInt()
        val bg = ColorUtils.blendARGB(AndroidColor.WHITE, primary, 0.14f)
        val bmp = Bitmap.createBitmap(CANVAS_PX, CANVAS_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(bg)

        // Adaptive icon safe zone is centered ~54% of the 162px canvas
        val iconSize = CANVAS_PX * 0.48f
        val offset = (CANVAS_PX - iconSize) * 0.5f
        canvas.save()
        canvas.translate(offset, offset)
        drawOriginalDrinkVector(canvas, iconKey, iconSize, iconSize, primary)
        canvas.restore()

        return IconCompat.createWithAdaptiveBitmap(bmp)
    }

    fun createVoiceShortcutIcon(accentColorInt: Int): IconCompat {
        val bg = ColorUtils.blendARGB(AndroidColor.WHITE, accentColorInt, 0.14f)
        val bmp = Bitmap.createBitmap(CANVAS_PX, CANVAS_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(bg)

        val s = CANVAS_PX * 0.46f
        val off = (CANVAS_PX - s) * 0.5f
        canvas.save()
        canvas.translate(off, off)

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorInt
            style = Paint.Style.FILL
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColorInt
            style = Paint.Style.STROKE
            strokeWidth = s * 0.085f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        // Mic capsule
        canvas.drawRoundRect(
            RectF(s * 0.35f, s * 0.10f, s * 0.65f, s * 0.58f),
            s * 0.15f, s * 0.15f, fill
        )
        // Cradle arc
        canvas.drawArc(
            RectF(s * 0.22f, s * 0.26f, s * 0.78f, s * 0.72f),
            0f, 180f, false, stroke
        )
        // Stand stem & base
        canvas.drawLine(s * 0.50f, s * 0.72f, s * 0.50f, s * 0.88f, stroke)
        canvas.drawLine(s * 0.34f, s * 0.88f, s * 0.66f, s * 0.88f, stroke)

        canvas.restore()
        return IconCompat.createWithAdaptiveBitmap(bmp)
    }

    private fun drawOriginalDrinkVector(canvas: Canvas, iconKey: String, w: Float, h: Float, primary: Int) {
        val soft = ColorUtils.setAlphaComponent(primary, 68)
        val mid = ColorUtils.setAlphaComponent(primary, 196)
        val detailColor = ColorUtils.setAlphaComponent(AndroidColor.WHITE, 238)
        val lw = (w * 0.07f).coerceAtLeast(3f)

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primary; style = Paint.Style.FILL }
        val softFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = soft; style = Paint.Style.FILL }
        val midFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mid; style = Paint.Style.FILL }
        val detailFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = detailColor; style = Paint.Style.FILL }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primary; style = Paint.Style.STROKE; strokeWidth = lw; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        val detailStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = detailColor; style = Paint.Style.STROKE; strokeWidth = lw; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }

        fun px(x: Float) = x * w
        fun py(y: Float) = y * h

        when (iconKey) {
            "water_drop", "drop" -> {
                val p = Path().apply {
                    moveTo(px(0.50f), py(0.08f))
                    cubicTo(px(0.64f), py(0.28f), px(0.84f), py(0.46f), px(0.82f), py(0.62f))
                    cubicTo(px(0.80f), py(0.82f), px(0.67f), py(0.92f), px(0.50f), py(0.92f))
                    cubicTo(px(0.33f), py(0.92f), px(0.20f), py(0.82f), px(0.18f), py(0.62f))
                    cubicTo(px(0.16f), py(0.46f), px(0.36f), py(0.28f), px(0.50f), py(0.08f))
                    close()
                }
                canvas.drawPath(p, fill)
                val shine = Path().apply {
                    moveTo(px(0.35f), py(0.56f))
                    quadTo(px(0.32f), py(0.72f), px(0.45f), py(0.78f))
                }
                detailStroke.strokeWidth = lw * 1.15f
                canvas.drawPath(shine, detailStroke)
            }

            "coffee_beans", "coffee" -> {
                drawCoffeeBean(canvas, px(0.38f), py(0.44f), w * 0.22f, h * 0.30f, -26f, fill, detailStroke)
                drawCoffeeBean(canvas, px(0.65f), py(0.62f), w * 0.20f, h * 0.27f, 30f, midFill, detailStroke)
            }

            "tea_cup", "tea" -> {
                val cup = Path().apply {
                    moveTo(px(0.16f), py(0.36f))
                    lineTo(px(0.72f), py(0.36f))
                    cubicTo(px(0.72f), py(0.64f), px(0.60f), py(0.78f), px(0.44f), py(0.78f))
                    cubicTo(px(0.28f), py(0.78f), px(0.16f), py(0.64f), px(0.16f), py(0.36f))
                    close()
                }
                canvas.drawPath(cup, fill)
                val hdl = Path().apply {
                    moveTo(px(0.70f), py(0.43f))
                    cubicTo(px(0.90f), py(0.42f), px(0.90f), py(0.65f), px(0.70f), py(0.64f))
                }
                stroke.strokeWidth = lw * 1.25f
                canvas.drawPath(hdl, stroke)
                canvas.drawRoundRect(RectF(px(0.14f), py(0.81f), px(0.76f), py(0.89f)), h * 0.04f, h * 0.04f, midFill)
                detailStroke.strokeWidth = lw * 0.8f
                canvas.drawLine(px(0.46f), py(0.36f), px(0.46f), py(0.50f), detailStroke)
                canvas.drawRoundRect(RectF(px(0.39f), py(0.50f), px(0.53f), py(0.64f)), 3f, 3f, detailFill)
            }

            "sparkling_bottle", "sparkles" -> {
                val b = Path().apply {
                    moveTo(px(0.42f), py(0.12f))
                    lineTo(px(0.58f), py(0.12f))
                    lineTo(px(0.58f), py(0.26f))
                    quadTo(px(0.72f), py(0.30f), px(0.72f), py(0.42f))
                    lineTo(px(0.72f), py(0.86f))
                    quadTo(px(0.72f), py(0.92f), px(0.64f), py(0.92f))
                    lineTo(px(0.36f), py(0.92f))
                    quadTo(px(0.28f), py(0.92f), px(0.28f), py(0.86f))
                    lineTo(px(0.28f), py(0.42f))
                    quadTo(px(0.28f), py(0.30f), px(0.42f), py(0.26f))
                    close()
                }
                canvas.drawPath(b, fill)
                canvas.drawRoundRect(RectF(px(0.39f), py(0.06f), px(0.61f), py(0.13f)), 3f, 3f, midFill)
                canvas.drawCircle(px(0.44f), py(0.72f), w * 0.06f, detailFill)
                canvas.drawCircle(px(0.57f), py(0.62f), w * 0.05f, detailFill)
                canvas.drawCircle(px(0.48f), py(0.50f), w * 0.045f, detailFill)
            }

            "coconut_straw" -> {
                val straw = Path().apply {
                    moveTo(px(0.54f), py(0.44f))
                    lineTo(px(0.67f), py(0.14f))
                    lineTo(px(0.84f), py(0.14f))
                }
                stroke.strokeWidth = lw * 1.4f
                canvas.drawPath(straw, stroke)
                val shell = Path().apply {
                    moveTo(px(0.14f), py(0.46f))
                    cubicTo(px(0.14f), py(0.76f), px(0.30f), py(0.90f), px(0.50f), py(0.90f))
                    cubicTo(px(0.70f), py(0.90f), px(0.86f), py(0.76f), px(0.86f), py(0.46f))
                    close()
                }
                canvas.drawPath(shell, fill)
                canvas.drawOval(RectF(px(0.14f), py(0.36f), px(0.86f), py(0.58f)), softFill)
                canvas.drawOval(RectF(px(0.23f), py(0.41f), px(0.77f), py(0.53f)), detailFill)
            }

            "citrus_slice", "citrus" -> {
                canvas.drawCircle(px(0.50f), py(0.50f), w * 0.40f, fill)
                canvas.drawCircle(px(0.50f), py(0.50f), w * 0.32f, detailStroke)
                val cx = px(0.50f)
                val cy = py(0.50f)
                val r = w * 0.31f
                for (i in 0 until 6) {
                    val a = i * (PI / 3.0)
                    canvas.drawLine(cx, cy, cx + cos(a).toFloat() * r, cy + sin(a).toFloat() * r, detailStroke)
                }
                canvas.drawCircle(cx, cy, w * 0.06f, detailFill)
            }

            "energy_bolt", "bolt" -> {
                canvas.drawRoundRect(RectF(px(0.26f), py(0.14f), px(0.74f), py(0.90f)), w * 0.10f, w * 0.10f, fill)
                canvas.drawRoundRect(RectF(px(0.32f), py(0.08f), px(0.68f), py(0.16f)), 3f, 3f, midFill)
                val bolt = Path().apply {
                    moveTo(px(0.55f), py(0.28f))
                    lineTo(px(0.38f), py(0.54f))
                    lineTo(px(0.50f), py(0.54f))
                    lineTo(px(0.45f), py(0.76f))
                    lineTo(px(0.63f), py(0.48f))
                    lineTo(px(0.51f), py(0.48f))
                    close()
                }
                canvas.drawPath(bolt, detailFill)
            }

            "sports_runner" -> {
                canvas.drawRoundRect(RectF(px(0.42f), py(0.07f), px(0.58f), py(0.17f)), 3f, 3f, midFill)
                canvas.drawRoundRect(RectF(px(0.32f), py(0.16f), px(0.68f), py(0.26f)), 4f, 4f, fill)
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
                canvas.drawPath(body, fill)
                canvas.drawRoundRect(RectF(px(0.36f), py(0.66f), px(0.64f), py(0.73f)), 3f, 3f, detailFill)
            }

            "milk_bottle", "milk" -> {
                canvas.drawRoundRect(RectF(px(0.34f), py(0.08f), px(0.66f), py(0.16f)), 4f, 4f, midFill)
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
                canvas.drawPath(b, fill)
                canvas.drawCircle(px(0.50f), py(0.64f), w * 0.09f, detailFill)
            }

            "beer_stein", "beer" -> {
                canvas.drawRoundRect(RectF(px(0.20f), py(0.32f), px(0.70f), py(0.90f)), w * 0.08f, w * 0.08f, fill)
                val hdl = Path().apply {
                    moveTo(px(0.70f), py(0.42f))
                    cubicTo(px(0.90f), py(0.42f), px(0.90f), py(0.76f), px(0.70f), py(0.76f))
                }
                stroke.strokeWidth = lw * 1.35f
                canvas.drawPath(hdl, stroke)
                canvas.drawCircle(px(0.30f), py(0.28f), w * 0.11f, softFill)
                canvas.drawCircle(px(0.45f), py(0.22f), w * 0.13f, softFill)
                canvas.drawCircle(px(0.60f), py(0.27f), w * 0.11f, softFill)
                canvas.drawLine(px(0.35f), py(0.46f), px(0.35f), py(0.78f), detailStroke)
                canvas.drawLine(px(0.53f), py(0.46f), px(0.53f), py(0.78f), detailStroke)
            }

            "wine_glass", "wine" -> {
                val bowl = Path().apply {
                    moveTo(px(0.28f), py(0.12f))
                    lineTo(px(0.72f), py(0.12f))
                    cubicTo(px(0.76f), py(0.42f), px(0.65f), py(0.58f), px(0.50f), py(0.58f))
                    cubicTo(px(0.35f), py(0.58f), px(0.24f), py(0.42f), px(0.28f), py(0.12f))
                    close()
                }
                canvas.drawPath(bowl, softFill)
                canvas.drawPath(bowl, stroke)
                val wine = Path().apply {
                    moveTo(px(0.31f), py(0.34f))
                    lineTo(px(0.69f), py(0.34f))
                    cubicTo(px(0.70f), py(0.48f), px(0.61f), py(0.57f), px(0.50f), py(0.57f))
                    cubicTo(px(0.39f), py(0.57f), px(0.30f), py(0.48f), px(0.31f), py(0.34f))
                    close()
                }
                canvas.drawPath(wine, fill)
                stroke.strokeWidth = lw * 1.3f
                canvas.drawLine(px(0.50f), py(0.58f), px(0.50f), py(0.88f), stroke)
                canvas.drawLine(px(0.32f), py(0.88f), px(0.68f), py(0.88f), stroke)
            }

            "soda_bottle", "can" -> {
                canvas.drawRoundRect(RectF(px(0.41f), py(0.06f), px(0.59f), py(0.13f)), 3f, 3f, midFill)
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
                canvas.drawPath(soda, fill)
                canvas.drawRoundRect(RectF(px(0.33f), py(0.52f), px(0.67f), py(0.64f)), 3f, 3f, detailFill)
            }

            "hot_cocoa_mug", "mug" -> {
                canvas.drawOval(RectF(px(0.22f), py(0.18f), px(0.70f), py(0.42f)), softFill)
                canvas.drawRoundRect(RectF(px(0.20f), py(0.34f), px(0.72f), py(0.88f)), w * 0.10f, w * 0.10f, fill)
                val hdl = Path().apply {
                    moveTo(px(0.72f), py(0.44f))
                    cubicTo(px(0.92f), py(0.44f), px(0.92f), py(0.72f), px(0.72f), py(0.72f))
                }
                stroke.strokeWidth = lw * 1.35f
                canvas.drawPath(hdl, stroke)
                canvas.drawRoundRect(RectF(px(0.30f), py(0.44f), px(0.42f), py(0.54f)), 3f, 3f, detailFill)
                canvas.drawRoundRect(RectF(px(0.48f), py(0.46f), px(0.60f), py(0.56f)), 3f, 3f, detailFill)
            }

            "blender_jar", "blender" -> {
                stroke.strokeWidth = lw * 1.4f
                canvas.drawLine(px(0.50f), py(0.32f), px(0.62f), py(0.08f), stroke)
                canvas.drawArc(RectF(px(0.24f), py(0.14f), px(0.76f), py(0.58f)), 180f, 180f, true, softFill)
                val cup = Path().apply {
                    moveTo(px(0.24f), py(0.38f))
                    lineTo(px(0.76f), py(0.38f))
                    lineTo(px(0.66f), py(0.90f))
                    lineTo(px(0.34f), py(0.90f))
                    close()
                }
                canvas.drawPath(cup, fill)
            }

            "shaker_bottle" -> {
                canvas.drawRoundRect(RectF(px(0.24f), py(0.16f), px(0.76f), py(0.28f)), 5f, 5f, midFill)
                canvas.drawRoundRect(RectF(px(0.36f), py(0.08f), px(0.56f), py(0.18f)), 4f, 4f, fill)
                val shaker = Path().apply {
                    moveTo(px(0.26f), py(0.30f))
                    lineTo(px(0.74f), py(0.30f))
                    lineTo(px(0.67f), py(0.90f))
                    lineTo(px(0.33f), py(0.90f))
                    close()
                }
                canvas.drawPath(shaker, fill)
            }

            else -> {
                val glass = Path().apply {
                    moveTo(px(0.20f), py(0.16f))
                    lineTo(px(0.80f), py(0.16f))
                    lineTo(px(0.70f), py(0.90f))
                    lineTo(px(0.30f), py(0.90f))
                    close()
                }
                canvas.drawPath(glass, softFill)
                canvas.drawPath(glass, stroke)
                val water = Path().apply {
                    moveTo(px(0.25f), py(0.42f))
                    cubicTo(px(0.40f), py(0.34f), px(0.60f), py(0.50f), px(0.75f), py(0.42f))
                    lineTo(px(0.68f), py(0.88f))
                    lineTo(px(0.32f), py(0.88f))
                    close()
                }
                canvas.drawPath(water, fill)
            }
        }
    }

    private fun drawCoffeeBean(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        angleDeg: Float,
        fill: Paint,
        seamPaint: Paint
    ) {
        canvas.save()
        canvas.rotate(angleDeg, cx, cy)
        canvas.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), fill)
        val seam = Path().apply {
            moveTo(cx, cy - ry * 0.82f)
            cubicTo(cx + rx * 0.42f, cy - ry * 0.25f, cx - rx * 0.42f, cy + ry * 0.25f, cx, cy + ry * 0.82f)
        }
        canvas.drawPath(seam, seamPaint)
        canvas.restore()
    }
}

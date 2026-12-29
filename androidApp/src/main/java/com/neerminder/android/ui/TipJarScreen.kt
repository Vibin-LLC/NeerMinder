package com.neerminder.android.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neerminder.android.R
import com.neerminder.android.billing.PlayTipJarManager
import com.neerminder.shared.model.TipJarCatalog
import com.neerminder.shared.model.TipTier
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TipJarScreen(
    accent: Color,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val manager = remember(context) { PlayTipJarManager(context) }
    val uiState by manager.state.collectAsState()

    var selectedSliceId by remember { mutableStateOf("ai_tokens") }
    val chartReveal = remember { Animatable(0f) }

    DisposableEffect(manager) {
        manager.connectAndQuery()
        onDispose { manager.release() }
    }

    LaunchedEffect(Unit) {
        chartReveal.animateTo(1f, tween(durationMillis = 850, easing = FastOutSlowInEasing))
    }

    val tiers = TipJarCatalog.tiers
    val slices = TipJarCatalog.allocationSlices
    val activeSlice = slices.firstOrNull { it.id == selectedSliceId } ?: slices.first()

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Tip Jar", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Header & AFOSS Forever-Free Promise
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Support our AFOSS project!",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        TipJarCatalog.AFOSS_PROMISE,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text(
                            "You have tipped a total of ${uiState.formattedTotalTipped}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (uiState.isMonthlySupporterActive) {
                            Surface(color = accent, shape = CircleShape) {
                                Text(
                                    "Monthly Supporter",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 2×3 Tip Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
                    tiers.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            pair.forEach { tier ->
                                TipTierTile(
                                    tier = tier,
                                    priceLabel = manager.displayPrice(tier),
                                    accent = accent,
                                    isBusy = uiState.purchasingProductId == tier.productId,
                                    enabled = uiState.purchasingProductId == null,
                                    onClick = { manager.launchPurchase(activity, tier) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Interactive "Where Your Tip Goes" Pie Chart Card
            item {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Where Your Tip Goes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "100% transparent AFOSS breakdown",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(color = accent.copy(alpha = 0.14f), shape = CircleShape) {
                                Text(
                                    "AFOSS",
                                    color = accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Responsive Vertical Stack: Centered Donut Chart + Full-Width Breakdown Rows
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(144.dp)
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                                    var startAngle = -90f
                                    slices.forEach { slice ->
                                        val sweep = (slice.percent / 100f) * 360f * chartReveal.value
                                        val isSelected = slice.id == activeSlice.id
                                        drawArc(
                                            color = Color(slice.colorHex),
                                            startAngle = startAngle,
                                            sweepAngle = (sweep - 2.5f).coerceAtLeast(0f),
                                            useCenter = false,
                                            style = Stroke(
                                                width = if (isSelected) 22.dp.toPx() else 16.dp.toPx(),
                                                cap = StrokeCap.Butt
                                            )
                                        )
                                        startAngle += sweep
                                    }
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "${activeSlice.percent}%",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(activeSlice.colorHex)
                                    )
                                    Text(
                                        when (activeSlice.id) {
                                            "ai_tokens" -> "AI Tokens"
                                            "business" -> "Business"
                                            else -> "Store Fees"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            slices.forEach { slice ->
                                val color = Color(slice.colorHex)
                                val isSelected = slice.id == activeSlice.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isSelected) color.copy(alpha = 0.12f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                        )
                                        .clickable { selectedSliceId = slice.id }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 5.dp)
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(slice.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                            Text("${slice.percent}%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.ExtraBold, color = color)
                                        }
                                        Text(
                                            slice.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider()

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "60% powers our AI coding & creative agents",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AiProviderChip("Gemini", "gemini", Color(0xFF4285F4), Modifier.weight(1f))
                                AiProviderChip("Claude", "claude", Color(0xFFD97757), Modifier.weight(1f))
                                AiProviderChip("OpenAI", "openai", Color(0xFF10A37F), Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Google Play Disclosure + Restore + Privacy/Terms
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                ) {
                    Text(
                        "Payments will be charged to your Google Play account upon confirmation. The optional Tip Jar Subscription automatically renews monthly unless cancelled in your Google Play Subscriptions settings before the renewal date. NeerMinder remains 100% free and ad-free whether or not you tip.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    TextButton(onClick = { manager.restorePurchases() }) {
                        Text("Restore Purchases", color = accent, fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://neerminder.vibin.llc/privacy")))
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Privacy Policy", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://neerminder.vibin.llc/terms")))
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Terms of Use", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    if (uiState.alertTitle != null) {
        AlertDialog(
            onDismissRequest = { manager.dismissAlert() },
            title = { Text(uiState.alertTitle ?: "Tip Jar", fontWeight = FontWeight.Bold) },
            text = { Text(uiState.alertMessage.orEmpty()) },
            confirmButton = {
                TextButton(onClick = { manager.dismissAlert() }) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
private fun TipTierTile(
    tier: TipTier,
    priceLabel: String,
    accent: Color,
    isBusy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TipArtworkCanvas(iconKey = tier.iconKey, accent = accent, modifier = Modifier.size(68.dp))

        Button(
            onClick = onClick,
            enabled = enabled,
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = accent),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.width(124.dp).height(36.dp)
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
            } else {
                Text(priceLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }

        Text(
            tier.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AiProviderChip(
    label: String,
    kind: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val drawableRes = when (kind) {
        "gemini" -> R.drawable.ic_logo_gemini
        "claude" -> R.drawable.ic_logo_claude
        else -> R.drawable.ic_logo_openai
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.12f))
            .border(1.dp, tint.copy(alpha = 0.28f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (kind == "openai") {
            Icon(
                painter = painterResource(drawableRes),
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp)
            )
        } else {
            androidx.compose.foundation.Image(
                painter = painterResource(drawableRes),
                contentDescription = label,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TipArtworkCanvas(
    iconKey: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeColor = accent.copy(alpha = 0.85f)
        val softFill = accent.copy(alpha = 0.16f)
        val midFill = accent.copy(alpha = 0.45f)
        val stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)

        fun heartPath(left: Float, top: Float, width: Float, height: Float): Path = Path().apply {
            moveTo(left + width * 0.5f, top + height)
            cubicTo(left + width * 0.14f, top + height * 0.72f, left, top + height * 0.52f, left, top + height * 0.32f)
            cubicTo(left, top, left + width * 0.42f, top, left + width * 0.5f, top + height * 0.24f)
            cubicTo(left + width * 0.58f, top, left + width, top, left + width, top + height * 0.32f)
            cubicTo(left + width, top + height * 0.52f, left + width * 0.86f, top + height * 0.72f, left + width * 0.5f, top + height)
            close()
        }

        if (iconKey == "hearts") {
            val back = heartPath(w * 0.08f, h * 0.14f, w * 0.58f, h * 0.54f)
            drawPath(back, midFill)
            drawPath(back, strokeColor, style = stroke)
            val front = heartPath(w * 0.34f, h * 0.32f, w * 0.54f, h * 0.50f)
            drawPath(front, softFill)
            drawPath(front, strokeColor, style = stroke)
            return@Canvas
        }

        drawCircle(softFill, radius = w * 0.40f, center = Offset(w * 0.5f, h * 0.5f))
        drawCircle(strokeColor, radius = w * 0.40f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)

        when (iconKey) {
            "cool" -> {
                drawRoundRect(midFill, Offset(w * 0.19f, h * 0.35f), Size(w * 0.26f, h * 0.16f), CornerRadius(5.dp.toPx()))
                drawRoundRect(midFill, Offset(w * 0.55f, h * 0.35f), Size(w * 0.26f, h * 0.16f), CornerRadius(5.dp.toPx()))
                drawRoundRect(strokeColor, Offset(w * 0.19f, h * 0.35f), Size(w * 0.26f, h * 0.16f), CornerRadius(5.dp.toPx()), style = stroke)
                drawRoundRect(strokeColor, Offset(w * 0.55f, h * 0.35f), Size(w * 0.26f, h * 0.16f), CornerRadius(5.dp.toPx()), style = stroke)
                drawLine(strokeColor, Offset(w * 0.45f, h * 0.40f), Offset(w * 0.55f, h * 0.40f), strokeWidth = 2.dp.toPx())
                val smirk = Path().apply {
                    moveTo(w * 0.36f, h * 0.67f)
                    quadraticTo(w * 0.54f, h * 0.72f, w * 0.67f, h * 0.60f)
                }
                drawPath(smirk, strokeColor, style = stroke)
            }
            "smile" -> {
                listOf(w * 0.36f, w * 0.64f).forEach { ex ->
                    drawCircle(strokeColor, radius = 6.dp.toPx(), center = Offset(ex, h * 0.42f), style = stroke)
                    drawCircle(strokeColor, radius = 2.2.dp.toPx(), center = Offset(ex, h * 0.42f))
                }
                val smile = Path().apply {
                    moveTo(w * 0.30f, h * 0.61f)
                    quadraticTo(w * 0.50f, h * 0.78f, w * 0.70f, h * 0.61f)
                }
                drawPath(smile, strokeColor, style = stroke)
            }
            "grin" -> {
                listOf(w * 0.35f, w * 0.65f).forEach { ex ->
                    val eye = Path().apply {
                        moveTo(ex - 7.dp.toPx(), h * 0.44f)
                        quadraticTo(ex, h * 0.33f, ex + 7.dp.toPx(), h * 0.44f)
                    }
                    drawPath(eye, strokeColor, style = stroke)
                }
                val mouth = Path().apply {
                    moveTo(w * 0.30f, h * 0.57f)
                    lineTo(w * 0.70f, h * 0.57f)
                    quadraticTo(w * 0.50f, h * 0.82f, w * 0.30f, h * 0.57f)
                    close()
                }
                drawPath(mouth, midFill)
                drawPath(mouth, strokeColor, style = stroke)
            }
            "heart_eyes" -> {
                val l = heartPath(w * 0.25f, h * 0.34f, w * 0.20f, h * 0.18f)
                val r = heartPath(w * 0.55f, h * 0.34f, w * 0.20f, h * 0.18f)
                drawPath(l, midFill); drawPath(l, strokeColor, style = stroke)
                drawPath(r, midFill); drawPath(r, strokeColor, style = stroke)
                val smile = Path().apply {
                    moveTo(w * 0.28f, h * 0.60f)
                    quadraticTo(w * 0.50f, h * 0.80f, w * 0.72f, h * 0.60f)
                }
                drawPath(smile, strokeColor, style = stroke)
            }
            else -> {
                listOf(w * 0.36f, w * 0.64f).forEach { ex ->
                    drawCircle(strokeColor, radius = 6.dp.toPx(), center = Offset(ex, h * 0.41f), style = stroke)
                    drawCircle(strokeColor, radius = 2.2.dp.toPx(), center = Offset(ex, h * 0.41f))
                }
                drawRoundRect(midFill, Offset(w * 0.39f, h * 0.58f), Size(w * 0.22f, h * 0.16f), CornerRadius(8.dp.toPx()))
                drawRoundRect(strokeColor, Offset(w * 0.39f, h * 0.58f), Size(w * 0.22f, h * 0.16f), CornerRadius(8.dp.toPx()), style = stroke)
            }
        }
    }
}

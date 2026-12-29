package com.neerminder.wear

import android.content.ComponentName
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.*
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.LogSource

class WearMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                WearHydrationApp()
            }
        }
    }
}

@Composable
private fun WearHydrationApp() {
    val context = LocalContext.current
    val store = remember { WearStoreHolder.get(context) }
    val snapshot by store.snapshot.collectAsState()
    val summary = snapshot.todaySummary
    val units = snapshot.profile.unitSystem
    val fmt = { ml: Double -> HydrationCalculator.formatVolume(ml, units) }

    fun refreshComplications() {
        runCatching {
            ComplicationDataSourceUpdateRequester.create(
                context,
                ComponentName(context, HydrationComplicationService::class.java)
            ).requestUpdateAll()
        }
    }

    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Box(
                modifier = Modifier.size(112.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                    val stroke = 10.dp.toPx()
                    drawArc(
                        color = Color(0xFF1E3A5F),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = Color(0xFF38BDF8),
                        startAngle = -90f,
                        sweepAngle = (360f * summary.progressRatio.toFloat().coerceIn(0f, 1f)),
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${summary.progressPercent}%",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = fmt(summary.totalEffectiveHydrationMl),
                        fontSize = 11.sp,
                        color = Color(0xFF93C5FD)
                    )
                }
            }
        }

        item {
            Text(
                text = if (summary.goalMet) "Goal Reached! 💧" else "${fmt(summary.remainingMl)} left",
                fontSize = 12.sp
            )
        }

        items(snapshot.cups, key = { it.id }) { cup ->
            Button(
                onClick = {
                    store.logCup(cup.id, source = LogSource.WATCH)
                    refreshComplications()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("+${fmt(cup.volumeMl)} ${cup.name}")
            }
        }

        if (snapshot.canUndo) {
            item {
                OutlinedButton(
                    onClick = {
                        store.undoLastLog()
                        refreshComplications()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Undo Last")
                }
            }
        }
    }
}

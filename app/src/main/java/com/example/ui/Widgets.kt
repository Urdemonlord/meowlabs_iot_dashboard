package com.example.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.JsonField
import com.example.data.JsonThreshold
import com.example.data.TelemetryEntity
import com.example.ui.theme.AlertCritical
import com.example.ui.theme.AlertNormal
import com.example.ui.theme.AlertWarning
import com.example.ui.theme.TechBlue
import com.example.ui.theme.TechIndigo
import com.example.ui.theme.TechSurfaceHover
import com.example.ui.theme.TechTextMuted
import com.example.ui.theme.TechTextPrimary
import com.example.ui.theme.TechDarkBg
import kotlin.math.cos
import kotlin.math.sin

// ==========================================
// 1. ADAPTIVE WIDGET SWITCH ENGINE
// ==========================================

@Composable
fun AdaptiveWidgetSelector(
    field: JsonField,
    historyList: List<TelemetryEntity>,
    onCommandSent: (Double) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth()
        ) {
            // Widget Title Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = field.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = TechTextMuted,
                    fontWeight = FontWeight.Medium
                )
                // Threshold alarms badge
                field.thresholds?.firstOrNull { thresh ->
                    (thresh.above != null && (field.value ?: 0.0) > thresh.above) ||
                    (thresh.below != null && (field.value ?: 0.0) < thresh.below)
                }?.let { breached ->
                    val badgeColor = if (breached.level == "critical") AlertCritical else AlertWarning
                    Box(
                        modifier = Modifier
                            .background(badgeColor.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                            .border(1.dp, badgeColor, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = breached.level.uppercase(),
                            color = badgeColor,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Choose correct widget by type with fallback
            when (field.widget_type) {
                "gauge" -> GaugeWidget(field)
                "sparkline" -> SparklineWidget(field, historyList)
                "bar" -> ZoneBarWidget(field)
                "toggle" -> ConnectionToggleWidget(field, onCommandSent)
                "map_pin" -> MapPinWidget(field)
                "log_feed" -> LogFeedWidget(field)
                "heatmap" -> HeatmapWidget(field)
                else -> NumericWidget(field) // Fallback rule: Any unrecognized widget_type renders as numeric
            }
        }
    }
}

// ==========================================
// 2. GAUGE WIDGET
// ==========================================

@Composable
fun GaugeWidget(field: JsonField) {
    val value = field.value ?: 0.0
    val min = field.value_range?.min ?: 0.0
    val max = field.value_range?.max ?: 100.0
    val range = max - min

    val progress = ((value - min) / range).coerceIn(0.0, 1.0).toFloat()
    val animatedProgress by animateFloatAsState(targetValue = progress, animationSpec = tween(500))

    // Determine current color matching threshold levels
    var activeColor = AlertNormal
    field.thresholds?.forEach { threshold ->
        if (threshold.above != null && value > threshold.above) {
            activeColor = if (threshold.level == "critical") AlertCritical else AlertWarning
        }
        if (threshold.below != null && value < threshold.below) {
            activeColor = if (threshold.level == "critical") AlertCritical else AlertWarning
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(120.dp)) {
            val strokeWidth = 10.dp.toPx()
            val diameter = size.minDimension - strokeWidth
            val arcSize = Size(diameter, diameter)
            val offset = (size.minDimension - diameter) / 2f

            // Clean dark background arc (180 deg bottom center)
            drawArc(
                color = TechSurfaceHover,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                size = arcSize,
                topLeft = Offset(offset, offset)
            )

            // Overlaid glowing dynamic data progress arc
            drawArc(
                color = activeColor,
                startAngle = 135f,
                sweepAngle = animatedProgress * 270f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                size = arcSize,
                topLeft = Offset(offset, offset)
            )
        }

        // Concentric digital reporting readout
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.offset(y = 4.dp)
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = String.format("%.1f", value),
                    style = MaterialTheme.typography.headlineLarge,
                    color = TechTextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 24.sp
                )
                if (field.unit != null) {
                    Text(
                        text = " " + field.unit,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TechTextMuted,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.offset(y = (-4).dp)
                    )
                }
            }
            Text(
                text = "${min.toInt()} ... ${max.toInt()} range",
                fontSize = 10.sp,
                color = TechTextMuted
            )
        }
    }
}

// ==========================================
// 3. SPARKLINE LINE CHART (CUSTOM CANVAS)
// ==========================================

@Composable
fun SparklineWidget(field: JsonField, telemetry: List<TelemetryEntity>) {
    // Fill up to 30 sample historical line window
    val points = telemetry.takeLast(30)
    val value = field.value ?: 0.0

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(75.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .width(90.dp)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = String.format("%.1f", value),
                style = MaterialTheme.typography.headlineSmall,
                color = TechBlue,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = field.unit ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = TechTextMuted
            )
        }

        if (points.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TechSurfaceHover, RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("Analyzing data feed...", fontSize = 11.sp, color = TechTextMuted)
            }
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .border(0.5.dp, TechSurfaceHover, RoundedCornerShape(4.dp))
                    .background(TechDarkBg.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                    .padding(4.dp)
            ) {
                val width = size.width
                val height = size.height

                val maxVal = points.maxOf { it.value }
                val minVal = points.minOf { it.value }
                val valueSpan = if (maxVal == minVal) 1.0 else (maxVal - minVal)

                val xIncrement = width / (points.size - 1)
                val linePath = Path()
                val areaPath = Path()

                points.forEachIndexed { index, entity ->
                    val relativeX = index * xIncrement
                    val ratioY = (entity.value - minVal) / valueSpan
                    val relativeY = (height - (ratioY * height)).toFloat()

                    if (index == 0) {
                        linePath.moveTo(relativeX, relativeY)
                        areaPath.moveTo(relativeX, height)
                        areaPath.lineTo(relativeX, relativeY)
                    } else {
                        linePath.lineTo(relativeX, relativeY)
                        areaPath.lineTo(relativeX, relativeY)
                    }

                    if (index == points.size - 1) {
                        areaPath.lineTo(relativeX, height)
                        areaPath.close()
                    }
                }

                // Draw beautiful neon glow under vector curve
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(TechBlue.copy(alpha = 0.25f), Color.Transparent)
                    )
                )

                // Main neon sparkline path
                drawPath(
                    path = linePath,
                    color = TechBlue,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )

                // Overlay target warning threshold horizontal indicator if configured
                field.thresholds?.forEach { threshold ->
                    val valLimit = threshold.above ?: threshold.below
                    if (valLimit != null && valLimit >= minVal && valLimit <= maxVal) {
                        val threshRatioY = (valLimit - minVal) / valueSpan
                        val threshY = (height - (threshRatioY * height)).toFloat()
                        val colorAlert = if (threshold.level == "critical") AlertCritical else AlertWarning

                        drawLine(
                            color = colorAlert.copy(alpha = 0.60f),
                            start = Offset(0f, threshY),
                            end = Offset(width, threshY),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = null
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// 4. HORIZONTAL ZONE BAR CHART
// ==========================================

@Composable
fun ZoneBarWidget(field: JsonField) {
    val value = field.value ?: 0.0
    val min = field.value_range?.min ?: 0.0
    val max = field.value_range?.max ?: 100.0
    val range = max - min
    val fillPercent = ((value - min) / range).coerceIn(0.0, 1.0).toFloat()
    val animatedProgress by animateFloatAsState(targetValue = fillPercent, animationSpec = tween(600))

    val colorZone = when {
        fillPercent < 0.2 -> AlertWarning  // low fuel warn
        fillPercent > 0.85 -> AlertCritical // high critical bound
        else -> AlertNormal
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${String.format("%.1f", value)}${field.unit ?: ""}",
                style = MaterialTheme.typography.bodyLarge,
                color = colorZone,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "Target optimal range: 20-80%",
                style = MaterialTheme.typography.bodySmall,
                color = TechTextMuted
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Progress track bars
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .background(TechSurfaceHover, RoundedCornerShape(7.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedProgress)
                    .background(colorZone, RoundedCornerShape(7.dp))
            )
        }
    }
}

// ==========================================
// 5. CONNECTION TOGGLE COMMAND WIDGET
// ==========================================

@Composable
fun ConnectionToggleWidget(field: JsonField, onCommandSent: (Double) -> Unit) {
    val isToggledOn = (field.value ?: 0.0) == 1.0
    var isAwaitingSync by remember(field.value) { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(55.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = if (isToggledOn) "VALVE CLOSED / PASSIVE" else "VALVE OPENED / FLUSHING",
                style = MaterialTheme.typography.bodyMedium,
                color = if (isToggledOn) AlertCritical else TechTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (isAwaitingSync) "QUEUED: Awaiting cellular sweep..." else "STATE: Confirmed offline database cached",
                style = MaterialTheme.typography.bodySmall,
                color = if (isAwaitingSync) AlertWarning else TechTextMuted
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isAwaitingSync) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(20.dp)
                        .padding(end = 4.dp),
                    strokeWidth = 2.dp,
                    color = TechBlue
                )
            }
            Switch(
                checked = isToggledOn,
                onCheckedChange = { checkState ->
                    isAwaitingSync = true
                    onCommandSent(if (checkState) 1.0 else 0.0)
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = AlertCritical,
                    checkedTrackColor = AlertCritical.copy(alpha = 0.2f),
                    uncheckedThumbColor = TechTextMuted,
                    uncheckedTrackColor = TechSurfaceHover
                )
            )
        }
    }
}

// ==========================================
// 6. MAP PIN RADAR VIEW
// ==========================================

@Composable
fun MapPinWidget(field: JsonField) {
    val lat = field.map_lat ?: 0.0
    val lng = field.map_lng ?: 0.0
    val desc = field.string_value ?: "Route Tracking Active"

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(95.dp)
                .background(TechDarkBg, RoundedCornerShape(6.dp))
                .border(0.5.dp, TechSurfaceHover, RoundedCornerShape(6.dp))
        ) {
            val width = size.width
            val height = size.height

            // Render modern grid lines to resemble a radar telemetry interface
            val cols = 8
            val colWidth = width / cols
            for (i in 1..cols) {
                drawLine(
                    color = TechSurfaceHover.copy(alpha = 0.4f),
                    start = Offset(i * colWidth, 0f),
                    end = Offset(i * colWidth, height),
                    strokeWidth = 1f
                )
            }

            val rows = 4
            val rowHeight = height / rows
            for (i in 1..rows) {
                drawLine(
                    color = TechSurfaceHover.copy(alpha = 0.4f),
                    start = Offset(0f, i * rowHeight),
                    end = Offset(width, i * rowHeight),
                    strokeWidth = 1f
                )
            }

            // Draw abstract topography rivers/lines for aesthetic richness
            val mapPath = Path().apply {
                moveTo(0f, height * 0.7f)
                quadraticTo(width * 0.3f, height * 0.8f, width * 0.5f, height * 0.4f)
                quadraticTo(width * 0.7f, height * 0.1f, width, height * 0.2f)
            }
            drawPath(
                path = mapPath,
                color = TechIndigo.copy(alpha = 0.25f),
                style = Stroke(width = 4.dp.toPx())
            )

            // Dynamic oscillating vehicle center pinpoint
            val centerLat = width / 2.0f + (sin(System.currentTimeMillis() * 0.001f) * 40f).toFloat()
            val centerLng = height / 2.0f + (cos(System.currentTimeMillis() * 0.001f) * 15f).toFloat()

            // Glowing GPS radar circles
            val radius = 18.dp.toPx()
            val flashRadius = radius * (1.0f + (System.currentTimeMillis() % 1000) / 1000f)
            drawCircle(
                color = TechBlue.copy(alpha = 0.15f * (1.0f - (System.currentTimeMillis() % 1000) / 1000f)),
                radius = flashRadius,
                center = Offset(centerLat, centerLng)
            )

            drawCircle(
                color = TechBlue,
                radius = 6.dp.toPx(),
                center = Offset(centerLat, centerLng)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.LocationOn,
                contentDescription = "GPS Location",
                tint = TechBlue,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "$desc (Lat: ${String.format("%.4f", lat)}, Lng: ${String.format("%.4f", lng)})",
                fontSize = 11.sp,
                color = TechTextPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

// ==========================================
// 7. DIAGNOSTIC LOG FEED WIDGET
// ==========================================

@Composable
fun LogFeedWidget(field: JsonField) {
    val logs = (field.string_value ?: "System online;Climate loops active").split(";")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .background(TechDarkBg, RoundedCornerShape(6.dp))
            .border(1.dp, TechSurfaceHover, RoundedCornerShape(6.dp))
            .padding(8.dp)
    ) {
        Text(
            text = "EVENT STREAM RECORDER",
            style = MaterialTheme.typography.bodySmall,
            color = TechBlue,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp
        )
        Spacer(modifier = Modifier.height(4.dp))

        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(logs) { log ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .background(TechBlue, RoundedCornerShape(50))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = log,
                            fontSize = 10.sp,
                            color = TechTextPrimary,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 13.sp
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// 8. 2D THERMAL HEATMAP WIDGET
// ==========================================

@Composable
fun HeatmapWidget(field: JsonField) {
    // Generate static/dynamic visual array indices
    val blockRows = 4
    val blockCols = 6

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Cabinet Thermal Load Grid",
            style = MaterialTheme.typography.bodySmall,
            color = TechTextMuted,
            modifier = Modifier.padding(bottom = 6.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (c in 0 until blockCols) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (r in 0 until blockRows) {
                        // Vary simulated colors across grids beautifully
                        val heatFactor = (c * r + (System.currentTimeMillis() % 6000) / 1500f) % 6f
                        val blockColor = when {
                            heatFactor < 1.5 -> AlertNormal
                            heatFactor < 3.5 -> AlertWarning
                            else -> AlertCritical
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(blockColor.copy(alpha = 0.85f), RoundedCornerShape(2.dp))
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// 9. SIMPLE NUMERIC VALUE TEXT WIDGET
// ==========================================

@Composable
fun NumericWidget(field: JsonField) {
    val value = field.value ?: 0.0

    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = String.format("%.1f", value),
                style = MaterialTheme.typography.displaySmall,
                color = TechTextPrimary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 28.sp,
                fontFamily = FontFamily.Monospace
            )
            if (field.unit != null) {
                Text(
                    text = " " + field.unit,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TechTextMuted,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.offset(y = (-4).dp)
                )
            }
        }

        // Beautiful visual trends mock pointer
        val isCriticalSec = (field.thresholds?.any { (it.above != null && value > it.above) } == true)
        if (isCriticalSec) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = "Alert Breach High",
                tint = AlertCritical,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = "Nominal",
                tint = AlertNormal,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

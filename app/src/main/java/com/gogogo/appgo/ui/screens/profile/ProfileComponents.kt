package com.gogogo.appgo.ui.screens.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

internal enum class ProfileIconKind {
    MAP,
    HEART,
    MAIL,
    LOCK,
    CLOUD,
    SHIELD,
    CONTRAST,
    BARS,
    INFO,
    ACTIVITY,
}

@Composable
internal fun SettingsGroupSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = com.gogogo.appgo.ui.theme.AppShapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
            elevation = CardDefaults.cardElevation(defaultElevation = com.gogogo.appgo.ui.theme.AppDimensions.TonalCard),
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
internal fun ProfileRowDivider() {
    androidx.compose.material3.HorizontalDivider(
        modifier = Modifier.padding(start = 54.dp, end = 14.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
internal fun SettingsDrawerRow(
    icon: ProfileIconKind,
    iconTint: Color,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    badgeFg: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    badgeBg: Color = MaterialTheme.colorScheme.primaryContainer,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileIconBadge(icon = icon, tint = iconTint)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeBg,
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = badgeFg,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = if (expanded) "▾" else "›",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }
}

@Composable
internal fun ProfileIconBadge(icon: ProfileIconKind, tint: Color) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(16.dp)) {
            val w = size.width
            val h = size.height
            val sw = w * 0.12f
            val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (icon) {
                ProfileIconKind.MAP -> {
                    val p = Path().apply {
                        moveTo(w * 0.08f, h * 0.25f)
                        lineTo(w * 0.36f, h * 0.12f)
                        lineTo(w * 0.64f, h * 0.26f)
                        lineTo(w * 0.92f, h * 0.12f)
                        lineTo(w * 0.92f, h * 0.76f)
                        lineTo(w * 0.64f, h * 0.90f)
                        lineTo(w * 0.36f, h * 0.76f)
                        lineTo(w * 0.08f, h * 0.90f)
                        close()
                    }
                    drawPath(p, color = tint, style = stroke)
                    drawLine(tint, Offset(w * 0.36f, h * 0.12f), Offset(w * 0.36f, h * 0.76f), strokeWidth = sw)
                    drawLine(tint, Offset(w * 0.64f, h * 0.26f), Offset(w * 0.64f, h * 0.90f), strokeWidth = sw)
                }
                ProfileIconKind.HEART -> {
                    val p = Path().apply {
                        moveTo(w * 0.50f, h * 0.86f)
                        cubicTo(w * 0.10f, h * 0.62f, w * 0.06f, h * 0.24f, w * 0.32f, h * 0.18f)
                        cubicTo(w * 0.42f, h * 0.16f, w * 0.48f, h * 0.24f, w * 0.50f, h * 0.30f)
                        cubicTo(w * 0.52f, h * 0.24f, w * 0.58f, h * 0.16f, w * 0.68f, h * 0.18f)
                        cubicTo(w * 0.94f, h * 0.24f, w * 0.90f, h * 0.62f, w * 0.50f, h * 0.86f)
                        close()
                    }
                    drawPath(p, color = tint, style = stroke)
                }
                ProfileIconKind.MAIL -> {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(w * 0.08f, h * 0.20f),
                        size = Size(w * 0.84f, h * 0.60f),
                        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                        style = stroke,
                    )
                    val p = Path().apply {
                        moveTo(w * 0.10f, h * 0.24f)
                        lineTo(w * 0.50f, h * 0.56f)
                        lineTo(w * 0.90f, h * 0.24f)
                    }
                    drawPath(p, color = tint, style = stroke)
                }
                ProfileIconKind.LOCK -> {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(w * 0.18f, h * 0.46f),
                        size = Size(w * 0.64f, h * 0.44f),
                        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                        style = stroke,
                    )
                    val p = Path().apply {
                        moveTo(w * 0.32f, h * 0.46f)
                        lineTo(w * 0.32f, h * 0.30f)
                        cubicTo(w * 0.32f, h * 0.10f, w * 0.68f, h * 0.10f, w * 0.68f, h * 0.30f)
                        lineTo(w * 0.68f, h * 0.46f)
                    }
                    drawPath(p, color = tint, style = stroke)
                }
                ProfileIconKind.CLOUD -> {
                    val p = Path().apply {
                        moveTo(w * 0.28f, h * 0.74f)
                        lineTo(w * 0.76f, h * 0.74f)
                        cubicTo(w * 0.92f, h * 0.74f, w * 0.94f, h * 0.50f, w * 0.78f, h * 0.46f)
                        cubicTo(w * 0.78f, h * 0.24f, w * 0.48f, h * 0.16f, w * 0.36f, h * 0.36f)
                        cubicTo(w * 0.14f, h * 0.34f, w * 0.08f, h * 0.74f, w * 0.28f, h * 0.74f)
                        close()
                    }
                    drawPath(p, color = tint, style = stroke)
                }
                ProfileIconKind.SHIELD -> {
                    val p = Path().apply {
                        moveTo(w * 0.50f, h * 0.08f)
                        lineTo(w * 0.86f, h * 0.22f)
                        lineTo(w * 0.86f, h * 0.50f)
                        cubicTo(w * 0.86f, h * 0.72f, w * 0.68f, h * 0.86f, w * 0.50f, h * 0.94f)
                        cubicTo(w * 0.32f, h * 0.86f, w * 0.14f, h * 0.72f, w * 0.14f, h * 0.50f)
                        lineTo(w * 0.14f, h * 0.22f)
                        close()
                    }
                    drawPath(p, color = tint, style = stroke)
                }
                ProfileIconKind.CONTRAST -> {
                    drawCircle(color = tint, radius = w * 0.40f, style = stroke)
                    drawArc(
                        color = tint,
                        startAngle = 90f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset(w * 0.14f, h * 0.14f),
                        size = Size(w * 0.72f, h * 0.72f),
                    )
                }
                ProfileIconKind.BARS -> {
                    drawLine(tint, Offset(w * 0.14f, h * 0.26f), Offset(w * 0.86f, h * 0.26f), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.14f, h * 0.50f), Offset(w * 0.86f, h * 0.50f), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(tint, Offset(w * 0.14f, h * 0.74f), Offset(w * 0.86f, h * 0.74f), strokeWidth = sw, cap = StrokeCap.Round)
                }
                ProfileIconKind.INFO -> {
                    drawCircle(color = tint, radius = w * 0.40f, style = stroke)
                    drawLine(tint, Offset(w * 0.50f, h * 0.46f), Offset(w * 0.50f, h * 0.72f), strokeWidth = sw, cap = StrokeCap.Round)
                    drawCircle(color = tint, radius = sw * 0.7f, center = Offset(w * 0.50f, h * 0.29f))
                }
                ProfileIconKind.ACTIVITY -> {
                    val p = Path().apply {
                        moveTo(w * 0.08f, h * 0.54f)
                        lineTo(w * 0.28f, h * 0.54f)
                        lineTo(w * 0.40f, h * 0.20f)
                        lineTo(w * 0.58f, h * 0.80f)
                        lineTo(w * 0.70f, h * 0.54f)
                        lineTo(w * 0.92f, h * 0.54f)
                    }
                    drawPath(p, color = tint, style = stroke)
                }
            }
        }
    }
}

@Composable
internal fun OverviewMetricTile(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    accentColor: Color,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = if (active) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun DraggableNavOrderList(
    order: List<String>,
    onOrderCommitted: (List<String>) -> Unit,
) {
    var localOrder by remember(order) { mutableStateOf(order) }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowHeightPx = with(LocalDensity.current) { 52.dp.toPx() }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        localOrder.forEachIndexed { index, key ->
            val label = when (key) {
                "PANEL" -> "数据面板"
                "NAV" -> "导航"
                "WEATHER" -> "天气"
                "HOME" -> "记录"
                "RECORD" -> "历史"
                "PROFILE" -> "我的"
                else -> key
            }
            val isDragging = draggingKey == key
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (isDragging) dragOffsetY else 0f
                        scaleX = if (isDragging) 1.02f else 1f
                        scaleY = if (isDragging) 1.02f else 1f
                    },
                shape = RoundedCornerShape(10.dp),
                color = if (isDragging) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                border = if (isDragging) {
                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                } else null,
                shadowElevation = if (isDragging) 6.dp else 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                    Text(
                        text = "≡",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .pointerInput(key, rowHeightPx) {
                                detectDragGestures(
                                    onDragStart = {
                                        draggingKey = key
                                        dragOffsetY = 0f
                                    },
                                    onDragEnd = {
                                        draggingKey = null
                                        dragOffsetY = 0f
                                        onOrderCommitted(localOrder)
                                    },
                                    onDragCancel = {
                                        draggingKey = null
                                        dragOffsetY = 0f
                                        localOrder = order
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetY += dragAmount.y
                                        val currentIdx = localOrder.indexOf(key)
                                        if (currentIdx == -1) return@detectDragGestures
                                        if (dragOffsetY > rowHeightPx * 0.6f && currentIdx < localOrder.lastIndex) {
                                            val next = localOrder.toMutableList()
                                            next[currentIdx] = next[currentIdx + 1]
                                            next[currentIdx + 1] = key
                                            localOrder = next
                                            dragOffsetY -= rowHeightPx
                                        } else if (dragOffsetY < -rowHeightPx * 0.6f && currentIdx > 0) {
                                            val next = localOrder.toMutableList()
                                            next[currentIdx] = next[currentIdx - 1]
                                            next[currentIdx - 1] = key
                                            localOrder = next
                                            dragOffsetY += rowHeightPx
                                        }
                                    },
                                )
                            },
                    )
                }
            }
        }
    }
}

internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} MB"
    bytes >= 1024 -> "${"%.0f".format(bytes / 1024.0)} KB"
    else -> "$bytes B"
}

/**
 * Unified compact action button (`38.dp` height, `10.dp` radius, crisp `labelMedium` 13sp font)
 * preventing oversized empty pill buttons with tiny text across Profile & settings cards.
 */
@Composable
internal fun CompactActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(com.gogogo.appgo.ui.theme.AppDimensions.CompactButtonHeight),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.Control),
        contentPadding = PaddingValues(horizontal = com.gogogo.appgo.ui.theme.AppSpacing.MD, vertical = com.gogogo.appgo.ui.theme.AppSpacing.None),
        content = content,
    )
}

@Composable
internal fun CompactOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(com.gogogo.appgo.ui.theme.AppDimensions.CompactButtonHeight),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(com.gogogo.appgo.ui.theme.AppRadii.Control),
        contentPadding = PaddingValues(horizontal = com.gogogo.appgo.ui.theme.AppSpacing.MD, vertical = com.gogogo.appgo.ui.theme.AppSpacing.None),
        content = content,
    )
}

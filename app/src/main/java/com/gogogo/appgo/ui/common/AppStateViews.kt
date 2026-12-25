package com.gogogo.appgo.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gogogo.appgo.ui.theme.AppDimensions
import com.gogogo.appgo.ui.theme.AppShapes
import com.gogogo.appgo.ui.theme.AppSpacing
import com.gogogo.appgo.ui.theme.appSemanticColors

/**
 * Unified 4-State UI Components (`Loading` / `Empty` / `Error` / `Success`).
 * Design intent: every screen communicates async status using BOTH icon/symbol AND text
 * (never color alone), announces changes to screen readers via LiveRegion, and offers clear
 * recovery / primary CTAs.
 */
@Composable
fun AppLoadingState(
    message: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = AppShapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = AppDimensions.TonalCard,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.LG),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.SM),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 3.dp,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun AppEmptyState(
    iconSymbol: String,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = AppShapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = AppDimensions.TonalCard,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.LG),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.XS),
        ) {
            Text(
                text = iconSymbol,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(AppSpacing.XS))
                Button(
                    onClick = onAction,
                    shape = AppShapes.small,
                    modifier = Modifier.heightIn(min = AppDimensions.CompactButtonHeight),
                    contentPadding = PaddingValues(horizontal = AppSpacing.LG, vertical = AppSpacing.XS),
                ) {
                    Text(actionLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun AppErrorState(
    title: String,
    reasonAndSuggestion: String,
    modifier: Modifier = Modifier,
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null,
) {
    val sem = appSemanticColors()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Assertive },
        shape = AppShapes.medium,
        color = sem.dangerBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.MD),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.XS),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.SM),
            ) {
                Text(
                    text = "⚠",
                    style = MaterialTheme.typography.titleMedium,
                    color = sem.danger,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = sem.danger,
                )
            }
            Text(
                text = reasonAndSuggestion,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (retryLabel != null && onRetry != null) {
                Spacer(modifier = Modifier.height(AppSpacing.XS))
                Button(
                    onClick = onRetry,
                    shape = AppShapes.small,
                    modifier = Modifier.heightIn(min = AppDimensions.CompactButtonHeight),
                    contentPadding = PaddingValues(horizontal = AppSpacing.MD, vertical = AppSpacing.XS),
                ) {
                    Text(retryLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun AppSuccessBanner(
    message: String,
    modifier: Modifier = Modifier,
) {
    val sem = appSemanticColors()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = AppShapes.small,
        color = sem.safeBg,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.MD, vertical = AppSpacing.SM),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.SM),
        ) {
            Text(
                text = "✓",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = sem.safe,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

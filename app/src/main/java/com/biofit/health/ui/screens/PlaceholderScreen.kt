package com.biofit.health.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.biofit.health.ui.components.BiofitEmptyState
import com.biofit.health.ui.navigation.AppDestination
import com.biofit.health.ui.theme.BiofitSpacing

@Composable
fun PlaceholderScreen(
    destination: AppDestination,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(BiofitSpacing.md),
        contentAlignment = Alignment.TopCenter,
    ) {
        BiofitEmptyState(
            title = destination.title,
            description = destination.subtitle,
            iconRes = destination.iconRes,
            modifier = Modifier.widthIn(max = 560.dp),
        )
    }
}

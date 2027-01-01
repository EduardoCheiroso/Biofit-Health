package com.biofit.health.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.biofit.health.ui.theme.BiofitSpacing
import com.biofit.health.ui.theme.LocalBiofitExtendedColors

/**
 * Cartão padrão do Design System Biofit-Health.
 * Cantos bem arredondados (24.dp), sombra leve adaptada ao tema e espaçamento em múltiplos de 8.dp.
 */
@Composable
fun BiofitCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = BiofitSpacing.sm,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    val extendedColors = LocalBiofitExtendedColors.current
    val elevation = if (extendedColors.isDark) 2.dp else 6.dp
    val cardModifier = modifier
        .fillMaxWidth()
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = extendedColors.cardShadow,
            spotColor = extendedColors.cardShadow,
        )

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = cardModifier,
            shape = shape,
            color = containerColor,
            border = BorderStroke(0.5.dp, borderColor),
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = cardModifier,
            shape = shape,
            color = containerColor,
            border = BorderStroke(0.5.dp, borderColor),
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                content = content,
            )
        }
    }
}

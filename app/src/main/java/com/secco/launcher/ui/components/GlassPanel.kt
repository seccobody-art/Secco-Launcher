package com.secco.launcher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.secco.launcher.ui.theme.GlassBorder
import com.secco.launcher.ui.theme.GlassFill
import com.secco.launcher.ui.theme.GlassFillStrong

/**
 * Cam panel: yarı saydam dolgu + üstten gelen ışık gradyanı + ince kenarlık.
 * Tüm kartlar, sidebar ve diyaloglar bunun üzerine kurulur.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    strong: Boolean = false,
    borderWidth: Dp = 1.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val base = if (strong) GlassFillStrong else GlassFill

    Column(
        modifier = modifier
            .clip(shape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        base,
                        base.copy(alpha = base.alpha * 0.22f)
                    )
                ),
                shape = shape
            )
            .border(
                width = borderWidth,
                brush = Brush.linearGradient(
                    colors = listOf(
                        GlassBorder,
                        GlassBorder.copy(alpha = 0.06f),
                        Color.Transparent
                    )
                ),
                shape = shape
            )
            .padding(contentPadding),
        content = content
    )
}

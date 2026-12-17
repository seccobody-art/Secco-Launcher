/*
 * Secco Launcher
 * This file is part of Secco Launcher, a modified version based on
 * Zalith Launcher 2 (Copyright (C) 2025-2026 MovTery and contributors).
 * Distributed under the GNU General Public License, version 3 or later.
 */

package com.movtery.zalithlauncher.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.setting.enums.SeccoPaletteType

/** Colors used by the Secco glass panels. */
@Immutable
class SeccoGlassPalette(
    val accentStart: Color,
    val accentEnd: Color,
    val glassTop: Color,
    val glassBottom: Color,
    val flat: Color,
    val borderStart: Color,
    val borderEnd: Color
)

object SeccoPalettes {
    /** Secco Default: violet, matches the logo. */
    val Default = SeccoGlassPalette(
        accentStart = Color(0xFF7C5CE6),
        accentEnd = Color(0xFFB57CFF),
        glassTop = Color(0x2EFFFFFF),
        glassBottom = Color(0x14FFFFFF),
        flat = Color(0x1AFFFFFF),
        borderStart = Color(0x66FFFFFF),
        borderEnd = Color(0x4DB57CFF)
    )

    /** Secco Volcanic: warm red to amber. */
    val Volcanic = SeccoGlassPalette(
        accentStart = Color(0xFFE5484D),
        accentEnd = Color(0xFFFF9F40),
        glassTop = Color(0x2EFFFFFF),
        glassBottom = Color(0x14FFFFFF),
        flat = Color(0x1AFFFFFF),
        borderStart = Color(0x66FFFFFF),
        borderEnd = Color(0x4DFF9F40)
    )
}

/** The palette currently used by the glass panels. */
val LocalSeccoPalette = staticCompositionLocalOf { SeccoPalettes.Default }

/** Liquid Glass on/off, connected to a setting in the launcher settings. */
val LocalSeccoLiquidGlass = staticCompositionLocalOf { true }

/**
 * Glass look: translucent gradient fill and a thin shiny border.
 * No blur is used here on purpose, so it stays fast on low-end phones.
 *
 * @param tint optional dark layer drawn under the glass (for panels that need more contrast)
 */
@Composable
fun Modifier.seccoGlass(
    shape: Shape,
    tint: Color = Color.Transparent
): Modifier {
    val palette = LocalSeccoPalette.current
    val liquid = LocalSeccoLiquidGlass.current

    var result = this
    if (tint != Color.Transparent) {
        result = result.background(tint, shape)
    }

    return if (liquid) {
        result
            .background(
                brush = Brush.verticalGradient(listOf(palette.glassTop, palette.glassBottom)),
                shape = shape
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(listOf(palette.borderStart, palette.borderEnd)),
                shape = shape
            )
    } else {
        result
            .background(palette.flat, shape)
            .border(width = 0.5.dp, color = palette.borderEnd, shape = shape)
    }
}

/** Turns the saved palette setting into its colors. */
fun SeccoPaletteType.toPalette(): SeccoGlassPalette = when (this) {
    SeccoPaletteType.DEFAULT -> SeccoPalettes.Default
    SeccoPaletteType.VOLCANIC -> SeccoPalettes.Volcanic
}

/** Accent gradient fill for the main action buttons. */
@Composable
fun Modifier.seccoAccentFill(shape: Shape): Modifier {
    val palette = LocalSeccoPalette.current
    return this.background(
        brush = Brush.horizontalGradient(listOf(palette.accentStart, palette.accentEnd)),
        shape = shape
    )
}

/**
 * Glass card used by the settings pages.
 * With [onClick] the whole card can be tapped.
 */
@Composable
fun SeccoGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val cardModifier = modifier
        .alpha(if (enabled) 1f else 0.5f)
        .seccoGlass(shape)

    if (onClick != null) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = cardModifier,
            shape = shape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(content = content)
        }
    } else {
        Surface(
            modifier = cardModifier,
            shape = shape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(content = content)
        }
    }
}

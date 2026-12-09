package com.secco.launcher.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * Arayüzün kullandığı renk kısayolları.
 * Hepsi seçili temanın paletinden okunur; tema değişince bütün ekranlar
 * yeniden çizilir. Ekran kodlarının değişmesi gerekmez.
 */

// Arka plan (üst -> alt gradyan)
val SeccoBackgroundTop: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.backgroundTop

val SeccoBackgroundBottom: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.backgroundBottom

// Vurgu renkleri
val SeccoAccent: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.accent

val SeccoAccentSecondary: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.accentSecondary

// Metin
val SeccoOnSurface: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.onSurface

val SeccoOnSurfaceMuted: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.onSurfaceMuted

// Liquid Glass yüzeyleri
val GlassFill: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.glassFill

val GlassFillStrong: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.glassFillStrong

val GlassBorder: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.glassBorder

val GlassShadow: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.glassShadow

// Durum renkleri
val SeccoSuccess: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.success

val SeccoWarning: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.warning

val SeccoError: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.error
// v3 gradyan (turuncu -> sarı)
val SeccoGradientStart: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.gradientStart

val SeccoGradientEnd: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.gradientEnd

// HUD / Düzenle vurgusu (açık mavi)
val SeccoHud: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.hud

// Koyu cam panel dolgusu ve turuncu kenarlık
val SeccoPanel: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.panelFill

val SeccoPanelBorder: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.panelBorder

// Hesap türü renkleri
val SeccoMicrosoft: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.microsoft

val SeccoOffline: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.offline

val SeccoEly: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.ely

// Pembe-kırmızı uyarı yazısı
val SeccoWarningText: Color
    @Composable @ReadOnlyComposable get() = LocalSeccoPalette.current.warningText

package com.example.pathaudiotranscriber.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import android.app.Activity
import android.content.ContextWrapper

// 1. Hematoksilen & Eozin (Klasik Laboratuvar Koyu Tema)
private val HECColorScheme = darkColorScheme(
    primary = Color(0xFFFF6B8B),      // Canlı Eozin Pembesi
    secondary = Color(0xFFBC5D7D),
    tertiary = Color(0xFF2C123D),
    background = Color(0xFF1A0826),   // Derin Hematoksilen Moru
    surface = Color(0xFF2C123D),      // Koyu Menekşe
    onPrimary = Color(0xFF1A0826), // Beyaz 2,7:1 kalıyordu; koyu zemin rengi 7:1
    onBackground = Color.White,
    onSurface = Color.White,
    primaryContainer = Color(0xFF3D1B4D),
    onPrimaryContainer = Color.White
)

// 2. Prusya Mavisi (Demir Birikimi Koyu Tema)
private val PrussianBlueColorScheme = darkColorScheme(
    primary = Color(0xFF30A2FF),      // Parlak Demir Mavisi
    secondary = Color(0xFF1E88E5),
    tertiary = Color(0xFF172A45),
    background = Color(0xFF0A192F),   // Derin Prusya Mavisi
    surface = Color(0xFF172A45),      // Koyu Lacivert
    onPrimary = Color(0xFF0A192F), // Beyaz 2,7:1 kalıyordu; koyu zemin rengi 6,5:1
    onBackground = Color(0xFFF1F5F9), // Açık Gri-Beyaz
    onSurface = Color(0xFFF1F5F9),
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color.White
)

// 3. Kongo Kırmızısı & Amiloid (Polarize Işıma Koyu Tema)
private val CongoRedColorScheme = darkColorScheme(
    primary = Color(0xFF4EFE31),      // Elma Yeşili (Amiloid ışıması)
    secondary = Color(0xFF2D1414),
    tertiary = Color(0xFF1A0A0A),
    background = Color(0xFF1A0A0A),   // Koyu Amiloid Kırmızısı
    surface = Color(0xFF2D1414),      // Kiremit Kırmızısı
    onPrimary = Color.Black,
    onBackground = Color(0xFFFCE7E7), // Açık Pembe-Beyaz
    onSurface = Color(0xFFFCE7E7),
    primaryContainer = Color(0xFF3D1A1A),
    onPrimaryContainer = Color.White
)

// 4. Karbon Antrakozu (Akciğer Pigmenti Derin Siyah Tema)
private val AnthracosisColorScheme = darkColorScheme(
    primary = Color(0xFFD1D5DB),      // Gümüş/Platin Gri
    secondary = Color(0xFF9CA3AF),
    tertiary = Color(0xFF1A1A1A),
    background = Color(0xFF0C0C0C),   // Kömür Karası Antrakoz
    surface = Color(0xFF1A1A1A),      // Koyu Grafit
    onPrimary = Color.Black,
    onBackground = Color(0xFFF5F5F5), // Açık Gri-Beyaz
    onSurface = Color(0xFFF5F5F5),
    primaryContainer = Color(0xFF262626),
    onPrimaryContainer = Color.White
)

// 5. Lam & Lamel (Klinik Temiz Açık Tema)
private val ClinicalLightColorScheme = lightColorScheme(
    primary = Color(0xFF007878),      // Lamel Kenarı Cam Mavisi
    secondary = Color(0xFF006666),
    tertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF4F7F6),   // Cam Yeşili-Beyazı
    surface = Color(0xFFFFFFFF),      // Kristal Cam Berraklığı
    onPrimary = Color.White,
    onBackground = Color(0xFF111827), // Koyu Füme/Siyah
    onSurface = Color(0xFF111827),
    primaryContainer = Color(0xFFE0F2F2),
    onPrimaryContainer = Color(0xFF004D4D),
    secondaryContainer = Color(0xFFD9ECEB),
    onSecondaryContainer = Color(0xFF0B3F3F),
    surfaceVariant = Color(0xFFE3ECEA),
    onSurfaceVariant = Color(0xFF43534F),
    outline = Color(0xFF647570)
)

// 6. PAS Pembesi (Periyodik Asit-Schiff Açık Tema) — magenta/füşya tonları, krem zemin
private val PasPinkLightColorScheme = lightColorScheme(
    primary = Color(0xFFC2185B),      // PAS Magentası
    secondary = Color(0xFF8E244F),
    tertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFDF5F8),   // Pembemsi krem
    surface = Color(0xFFFFFFFF),
    onPrimary = Color.White,
    onBackground = Color(0xFF3D1024), // Koyu bordo-füme
    onSurface = Color(0xFF3D1024),
    primaryContainer = Color(0xFFF8DCE8),
    onPrimaryContainer = Color(0xFF7A1240),
    secondaryContainer = Color(0xFFF3E0E9),
    onSecondaryContainer = Color(0xFF5C1735),
    surfaceVariant = Color(0xFFF3E4EB),
    onSurfaceVariant = Color(0xFF5C4350),
    outline = Color(0xFF836774)
)

// 7. Alcian Mavisi (Musin Boyası Açık Tema) — turkuaz-mavi, buz beyazı zemin
private val AlcianBlueLightColorScheme = lightColorScheme(
    primary = Color(0xFF0E7490),      // Alcian Turkuazı
    secondary = Color(0xFF155E75),
    tertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF0F8FA),   // Buz mavisi-beyaz
    surface = Color(0xFFFFFFFF),
    onPrimary = Color.White,
    onBackground = Color(0xFF0C2A33), // Koyu petrol
    onSurface = Color(0xFF0C2A33),
    primaryContainer = Color(0xFFD2EDF4),
    onPrimaryContainer = Color(0xFF075064),
    secondaryContainer = Color(0xFFDCEBF0),
    onSecondaryContainer = Color(0xFF123F4E),
    surfaceVariant = Color(0xFFE2EEF2),
    onSurfaceVariant = Color(0xFF41565E),
    outline = Color(0xFF5B727B)
)

// 8. Kolloid Ambarı (Tiroid Folikülü Açık Tema) — sıcak amber/bal tonları, fildişi zemin
private val ColloidAmberLightColorScheme = lightColorScheme(
    primary = Color(0xFFA16207),      // Kolloid Ambarı
    secondary = Color(0xFF854D0E),
    tertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFBF0),   // Fildişi-bal köpüğü
    surface = Color(0xFFFFFFFF),
    onPrimary = Color.White,
    onBackground = Color(0xFF3B2A08), // Koyu kahve
    onSurface = Color(0xFF3B2A08),
    primaryContainer = Color(0xFFF9EBC8),
    onPrimaryContainer = Color(0xFF6B4405),
    secondaryContainer = Color(0xFFF4E8D0),
    onSecondaryContainer = Color(0xFF54390B),
    surfaceVariant = Color(0xFFF2EADA),
    onSurfaceVariant = Color(0xFF57503F),
    outline = Color(0xFF736A56)
)

/**
 * Temalarda tanımlanmamış yüzey renklerini temanın kendi tonlarından türetir.
 * Bu yapılmazsa Material 3; kart, diyalog, alt panel ve seçili sekmelerde varsayılan morumsu gri kullanır.
 */
private fun ColorScheme.completeDark(): ColorScheme = copy(
    surfaceTint = primary,
    surfaceContainerLowest = background,
    surfaceContainerLow = lerp(background, surface, 0.7f),
    surfaceContainer = surface,
    surfaceContainerHigh = lerp(surface, onSurface, 0.04f),
    surfaceContainerHighest = lerp(surface, onSurface, 0.06f),
    surfaceBright = lerp(surface, onSurface, 0.12f),
    surfaceDim = background,
    surfaceVariant = lerp(surface, onSurface, 0.14f),
    onSurfaceVariant = lerp(onSurface, surface, 0.22f),
    outline = lerp(onSurface, surface, 0.36f),
    outlineVariant = lerp(surface, onSurface, 0.22f),
    secondaryContainer = lerp(surface, primary, 0.24f),
    onSecondaryContainer = onSurface
)

private fun ColorScheme.completeLight(): ColorScheme = copy(
    surfaceTint = primary,
    surfaceContainerLowest = surface,
    surfaceContainerLow = lerp(surface, primary, 0.02f),
    surfaceContainer = lerp(surface, primary, 0.03f),
    surfaceContainerHigh = lerp(surface, primary, 0.04f),
    surfaceContainerHighest = lerp(surface, primary, 0.05f),
    surfaceBright = surface,
    surfaceDim = lerp(background, onSurface, 0.1f),
    outlineVariant = lerp(surfaceVariant, outline, 0.3f)
)

private val PathAudioSchemes: List<ColorScheme> =
    listOf(HECColorScheme, PrussianBlueColorScheme, CongoRedColorScheme, AnthracosisColorScheme).map { it.completeDark() } +
        listOf(ClinicalLightColorScheme, PasPinkLightColorScheme, AlcianBlueLightColorScheme, ColloidAmberLightColorScheme).map { it.completeLight() }

@Composable
fun PathAudioTranscriberTheme(
    themeSelection: Int = 0,
    content: @Composable () -> Unit
) {
    val colorScheme = PathAudioSchemes.getOrElse(themeSelection) { PathAudioSchemes[0] }

    // Durum çubuğu simgeleri telefonun değil, seçilen temanın açık/koyu olmasına göre renklenir.
    val view = LocalView.current
    if (!view.isInEditMode) {
        val context = LocalContext.current
        SideEffect {
            val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()
            activity?.window?.let { window ->
                val light = colorScheme.background.luminance() > 0.5f
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = light
                    isAppearanceLightNavigationBars = light
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

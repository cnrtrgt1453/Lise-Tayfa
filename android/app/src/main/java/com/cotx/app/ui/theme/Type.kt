package com.cotx.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.cotx.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Uygulamanın tek yazı ailesi: Plus Jakarta Sans (SIL OFL 1.1, lisans: assets/licenses/PlusJakartaSans-OFL.txt).
 * Black (900) istenen yerlerde en yakın kalınlık olan ExtraBold kullanılır.
 */
val AppFontFamily: FontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semi_bold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_extra_bold, FontWeight.ExtraBold)
)

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp
)

/**
 * Yazı ölçeği. Ekranlarda elle fontSize yazmak yerine bu stiller kullanılır:
 * - headline*: ekran ve bölüm başlıkları, büyük rakamlar
 * - title*: kart ve liste başlıkları
 * - body*: metin
 * - label*: buton, chip, etiket ve küçük açıklamalar (en küçük 11 sp)
 */
val Typography = Typography(
    displaySmall = style(32, 40, FontWeight.ExtraBold),
    headlineLarge = style(28, 34, FontWeight.Bold),
    headlineMedium = style(24, 30, FontWeight.Bold),
    headlineSmall = style(22, 28, FontWeight.Bold),
    titleLarge = style(20, 26, FontWeight.Bold),
    titleMedium = style(18, 24, FontWeight.Bold),
    titleSmall = style(15, 20, FontWeight.SemiBold),
    bodyLarge = style(16, 24, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(13, 18, FontWeight.Normal),
    labelLarge = style(14, 20, FontWeight.SemiBold),
    labelMedium = style(12, 16, FontWeight.Medium),
    labelSmall = style(11, 16, FontWeight.Medium, 0.2)
)

/**
 * Köşe yarıçapları: 8 (etiket, chip), 12 (buton, alan), 16 (kart), 20 (öne çıkan kart), 28 (alt sayfa).
 */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppFont

// Set of Material typography styles to start with
val Typography =
  Typography(
    bodyLarge =
      TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp,
      )
  )

/** Cairo ships as one variable font file; each weight is a setting of that file. */
@OptIn(ExperimentalTextApi::class)
val CairoFontFamily: FontFamily = FontFamily(
  listOf(
    FontWeight.Normal to 400,
    FontWeight.Medium to 500,
    FontWeight.SemiBold to 600,
    FontWeight.Bold to 700,
    FontWeight.ExtraBold to 800
  ).map { (weight, value) ->
    Font(
      resId = R.font.cairo,
      weight = weight,
      variationSettings = FontVariation.Settings(FontVariation.weight(value))
    )
  }
)

fun AppFont.family(): FontFamily = when (this) {
  AppFont.SYSTEM -> FontFamily.Default
  AppFont.CAIRO -> CairoFontFamily
  AppFont.SERIF -> FontFamily.Serif
}

/** The app's text styles, all set in the chosen typeface. */
fun typographyFor(font: AppFont): Typography {
  val family = font.family()
  val base: Typography = Typography
  return base.copy(
    displayLarge = base.displayLarge.copy(fontFamily = family),
    displayMedium = base.displayMedium.copy(fontFamily = family),
    displaySmall = base.displaySmall.copy(fontFamily = family),
    headlineLarge = base.headlineLarge.copy(fontFamily = family),
    headlineMedium = base.headlineMedium.copy(fontFamily = family),
    headlineSmall = base.headlineSmall.copy(fontFamily = family),
    titleLarge = base.titleLarge.copy(fontFamily = family),
    titleMedium = base.titleMedium.copy(fontFamily = family),
    titleSmall = base.titleSmall.copy(fontFamily = family),
    bodyLarge = base.bodyLarge.copy(fontFamily = family),
    bodyMedium = base.bodyMedium.copy(fontFamily = family),
    bodySmall = base.bodySmall.copy(fontFamily = family),
    labelLarge = base.labelLarge.copy(fontFamily = family),
    labelMedium = base.labelMedium.copy(fontFamily = family),
    labelSmall = base.labelSmall.copy(fontFamily = family)
  )
}

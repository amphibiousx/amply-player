package dev.amply.player.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import dev.amply.player.R

private val interGoogleFontProvider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs
)

private val interGoogleFont = GoogleFont("Inter")

val InterFontFamily: FontFamily = runCatching {
    FontFamily(
        Font(googleFont = interGoogleFont, fontProvider = interGoogleFontProvider, weight = FontWeight.Normal),
        Font(googleFont = interGoogleFont, fontProvider = interGoogleFontProvider, weight = FontWeight.Medium),
        Font(googleFont = interGoogleFont, fontProvider = interGoogleFontProvider, weight = FontWeight.SemiBold),
        Font(googleFont = interGoogleFont, fontProvider = interGoogleFontProvider, weight = FontWeight.Bold)
    )
}.getOrDefault(FontFamily.SansSerif)

private val BaseTypography = Typography()

fun amplyTypography(): Typography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = InterFontFamily),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = InterFontFamily),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = InterFontFamily),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = InterFontFamily),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = InterFontFamily),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = InterFontFamily),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = InterFontFamily),
    titleMedium = BaseTypography.titleMedium.copy(fontFamily = InterFontFamily),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = InterFontFamily),
    bodyLarge = BaseTypography.bodyLarge.copy(fontFamily = InterFontFamily),
    bodyMedium = BaseTypography.bodyMedium.copy(fontFamily = InterFontFamily),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = InterFontFamily),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = InterFontFamily),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = InterFontFamily),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = InterFontFamily)
)

fun amplyDisplayStyle(
    fontSize: Int = 28,
    fontWeight: FontWeight = FontWeight.Bold
): TextStyle = TextStyle(
    fontFamily = InterFontFamily,
    fontSize = fontSize.sp,
    fontWeight = fontWeight
)

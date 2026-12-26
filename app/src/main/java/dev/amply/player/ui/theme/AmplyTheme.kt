package dev.amply.player.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext

object OrangeSeed {
    val Primary = Color(0xFFFF5500)
    val Secondary = Color(0xFFFF8A50)
    val Tertiary = Color(0xFFFFB74D)
}

object PurpleSeed {
    val Primary = Color(0xFF9C27B0)
    val Secondary = Color(0xFFBA68C8)
    val Tertiary = Color(0xFFFF80AB)
}

object MintSeed {
    val Primary = Color(0xFF00BFA5)
    val Secondary = Color(0xFF64DFC6)
    val Tertiary = Color(0xFFFFD166)
}

object OceanSeed {
    val Primary = Color(0xFF2979FF)
    val Secondary = Color(0xFF82B1FF)
    val Tertiary = Color(0xFFFF6E40)
}

object MonochromeSeed {
    val Primary = Color(0xFFF2F2F2)
    val Secondary = Color(0xFFC4C4C4)
    val Tertiary = Color(0xFF9E9E9E)
}

enum class AppColorTheme(
    val displayName: String,
    val seedPrimary: Color,
    val seedSecondary: Color,
    val seedTertiary: Color
) {
    ORANGE("SoundCloud Orange", OrangeSeed.Primary, OrangeSeed.Secondary, OrangeSeed.Tertiary),
    PURPLE("Ultraviolet", PurpleSeed.Primary, PurpleSeed.Secondary, PurpleSeed.Tertiary),
    MINT("Mint", MintSeed.Primary, MintSeed.Secondary, MintSeed.Tertiary),
    OCEAN("Ocean", OceanSeed.Primary, OceanSeed.Secondary, OceanSeed.Tertiary),
    MONOCHROME("Monochrome (OLED)", MonochromeSeed.Primary, MonochromeSeed.Secondary, MonochromeSeed.Tertiary),
    DYNAMIC("System (Material You)", OrangeSeed.Primary, OrangeSeed.Secondary, OrangeSeed.Tertiary)
}

val AmplyOledBg = Color(0xFF000000)
private val AmplyDarkBaseBg = Color(0xFF121212)

/**
 * Isolated Monochrome (OLED) dark palette.
 * Pure OLED black background paired with strictly neutral gray tonal surfaces (R == G == B).
 * Applied ONLY when the user explicitly selects [AppColorTheme.MONOCHROME].
 */
val AmplyMonochromeScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFF5F5F5),
    onPrimary = Color(0xFF0F0F0F),
    primaryContainer = Color(0xFF333333),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFFCFCFCF),
    onSecondary = Color(0xFF121212),
    secondaryContainer = Color(0xFF2B2B2B),
    onSecondaryContainer = Color(0xFFEAEAEA),
    tertiary = Color(0xFFA8A8A8),
    onTertiary = Color(0xFF121212),
    tertiaryContainer = Color(0xFF282828),
    onTertiaryContainer = Color(0xFFDFDFDF),
    background = AmplyOledBg,
    onBackground = Color(0xFFF2F2F2),
    surface = AmplyOledBg,
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF292929),
    onSurfaceVariant = Color(0xFFB3B3B3),
    surfaceContainerLowest = AmplyOledBg,
    surfaceContainerLow = Color(0xFF1C1C1C),
    surfaceContainer = Color(0xFF222222),
    surfaceContainerHigh = Color(0xFF292929),
    surfaceContainerHighest = Color(0xFF333333),
    outline = Color(0xFF525252),
    outlineVariant = Color(0xFF383838),
    error = Color(0xFFE57373),
    onError = Color(0xFF1C0909),
    errorContainer = Color(0xFF3B1B1B),
    onErrorContainer = Color(0xFFF5C2C2)
)

/**
 * Isolated Monochrome light palette (used if user chooses Light mode with Monochrome selected).
 */
val AmplyMonochromeLightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF3A3A3A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE5E5E5),
    onPrimaryContainer = Color(0xFF1F1F1F),
    secondary = Color(0xFF5A5A5A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFECECEC),
    onSecondaryContainer = Color(0xFF262626),
    tertiary = Color(0xFF6E6E6E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF0F0F0),
    onTertiaryContainer = Color(0xFF323232),
    background = Color(0xFFF7F7F7),
    onBackground = Color(0xFF1A1A1A),
    surface = Color(0xFFF7F7F7),
    onSurface = Color(0xFF1A1A1A),
    surfaceVariant = Color(0xFFECECEC),
    onSurfaceVariant = Color(0xFF616161),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F1F1),
    surfaceContainer = Color(0xFFEBEBEB),
    surfaceContainerHigh = Color(0xFFE5E5E5),
    surfaceContainerHighest = Color(0xFFDDDDDD),
    outline = Color(0xFF8F8F8F),
    outlineVariant = Color(0xFFD6D6D6)
)

private fun Color.tone(amount: Float, towards: Color): Color = lerp(this, towards, amount)

fun buildResonaLightScheme(theme: AppColorTheme, customAccent: Color? = null): ColorScheme {
    if (theme == AppColorTheme.MONOCHROME) return AmplyMonochromeLightScheme
    val primary = customAccent ?: theme.seedPrimary
    val secondary = theme.seedSecondary
    val tertiary = theme.seedTertiary
    val bg = primary.tone(0.95f, Color.White)
    return lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = primary.tone(0.80f, Color.White),
        onPrimaryContainer = primary.tone(0.72f, Color.Black),
        secondary = secondary,
        onSecondary = Color.White,
        secondaryContainer = secondary.tone(0.82f, Color.White),
        onSecondaryContainer = secondary.tone(0.70f, Color.Black),
        tertiary = tertiary,
        onTertiary = Color.White,
        tertiaryContainer = tertiary.tone(0.82f, Color.White),
        onTertiaryContainer = tertiary.tone(0.70f, Color.Black),
        background = bg,
        surface = bg,
        onBackground = Color(0xFF17181B),
        onSurface = Color(0xFF17181B),
        surfaceVariant = primary.tone(0.86f, Color.White),
        onSurfaceVariant = primary.tone(0.64f, Color(0xFF2B2D33)),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = primary.tone(0.91f, Color.White),
        surfaceContainer = primary.tone(0.87f, Color.White),
        surfaceContainerHigh = primary.tone(0.83f, Color.White),
        surfaceContainerHighest = primary.tone(0.78f, Color.White),
        outline = primary.tone(0.70f, Color(0xFF777B84)),
        outlineVariant = primary.tone(0.80f, Color(0xFFC8CCD4))
    )
}

fun buildResonaDarkScheme(
    theme: AppColorTheme,
    oledBlack: Boolean = false,
    customAccent: Color? = null
): ColorScheme {
    if (theme == AppColorTheme.MONOCHROME) {
        return if (oledBlack) {
            AmplyMonochromeScheme
        } else {
            AmplyMonochromeScheme.copy(
                background = AmplyDarkBaseBg,
                surface = AmplyDarkBaseBg,
                surfaceContainerLowest = AmplyDarkBaseBg,
                surfaceContainerLow = Color(0xFF1C1C1C),
                surfaceContainer = Color(0xFF232323),
                surfaceContainerHigh = Color(0xFF2B2B2B),
                surfaceContainerHighest = Color(0xFF353535)
            )
        }
    }
    val primarySeed = customAccent ?: theme.seedPrimary
    val secondarySeed = theme.seedSecondary
    val tertiarySeed = theme.seedTertiary
    val bg = if (oledBlack) AmplyOledBg else primarySeed.tone(0.88f, Color(0xFF0E0F12))
    // Expressive seed-tinted container ladder so Orange/Ultraviolet/Mint/Ocean visibly
    // tint background, cards, top bar, buttons, badges, mini-player, and progress across screens.
    val low = primarySeed.tone(if (oledBlack) 0.87f else 0.84f, Color(0xFF141519))
    val mid = primarySeed.tone(if (oledBlack) 0.83f else 0.80f, Color(0xFF1A1C21))
    val high = primarySeed.tone(if (oledBlack) 0.78f else 0.75f, Color(0xFF22252C))
    val highest = primarySeed.tone(if (oledBlack) 0.73f else 0.70f, Color(0xFF2B2F38))
    return darkColorScheme(
        primary = primarySeed.tone(0.28f, Color.White),
        onPrimary = primarySeed.tone(0.84f, Color.Black),
        primaryContainer = primarySeed.tone(0.50f, Color.Black),
        onPrimaryContainer = primarySeed.tone(0.90f, Color.White),
        secondary = secondarySeed.tone(0.28f, Color.White),
        onSecondary = secondarySeed.tone(0.84f, Color.Black),
        secondaryContainer = secondarySeed.tone(0.58f, Color.Black),
        onSecondaryContainer = secondarySeed.tone(0.90f, Color.White),
        tertiary = tertiarySeed.tone(0.28f, Color.White),
        onTertiary = tertiarySeed.tone(0.84f, Color.Black),
        tertiaryContainer = tertiarySeed.tone(0.58f, Color.Black),
        onTertiaryContainer = tertiarySeed.tone(0.90f, Color.White),
        background = bg,
        surface = bg,
        onBackground = Color(0xFFECEEF2),
        onSurface = Color(0xFFECEEF2),
        surfaceVariant = high,
        onSurfaceVariant = Color(0xFFB7BCC7),
        surfaceContainerLowest = bg,
        surfaceContainerLow = low,
        surfaceContainer = mid,
        surfaceContainerHigh = high,
        surfaceContainerHighest = highest,
        outline = primarySeed.tone(0.68f, Color(0xFF424650)),
        outlineVariant = primarySeed.tone(0.76f, Color(0xFF282B33))
    )
}

@Composable
fun rememberResonaColorScheme(
    theme: AppColorTheme,
    darkTheme: Boolean,
    oledBlack: Boolean,
    dynamicColorEnabled: Boolean,
    customAccent: Color? = null
): ColorScheme {
    val context = LocalContext.current
    val useDynamic = dynamicColorEnabled || theme == AppColorTheme.DYNAMIC
    if (useDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        // Return pure system Material You palette with zero background/surface override.
        return if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    return if (darkTheme) {
        buildResonaDarkScheme(theme = theme, oledBlack = oledBlack, customAccent = customAccent)
    } else {
        buildResonaLightScheme(theme = theme, customAccent = customAccent)
    }
}

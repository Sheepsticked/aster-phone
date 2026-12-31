package app.asterphone.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Only for what a call hangs on: call and answer, decline and hang up. */
val CallGreen = Color(0xFF2FAC46)
val CallRed = Color(0xFFF0453E)

/** The call green where small white text stands on it. */
val CallGreenDeep = Color(0xFF23833A)

/** Space between the screen edge and what is on it. */
val ScreenPadding = 16.dp

/** Colours the Material scheme has no place for. */
data class ExtraColors(
    val dark: Boolean,
    /** Titles and icons in the accent colour; small text uses the scheme's darker primary. */
    val accent: Color,
    /** Keys, fields and other plain surfaces on the page. */
    val key: Color,
    val keyPressed: Color,
    /** Bars that float over the page, and their shadow. */
    val floating: Color,
    val shadow: Color,
    /** The page behind cards, and the cards. */
    val groupedPage: Color,
    val card: Color,
    /** The page of a call from top to bottom, and the cards on it. */
    val callPage: List<Color>,
    val callCard: Color,
    val ok: Color,
    val wait: Color,
)

/** What people and accounts are told apart by, each from the top of the circle to its bottom; white letters go on them. */
val PeopleColors = listOf(
    listOf(Color(0xFFFF885E), Color(0xFFFF516A)),
    listOf(Color(0xFFFFC45E), Color(0xFFFB9A4B)),
    listOf(Color(0xFF8AB0FF), Color(0xFF6A66F5)),
    listOf(Color(0xFF93D673), Color(0xFF4CC262)),
    listOf(Color(0xFF4FDCC9), Color(0xFF25BDAE)),
    listOf(Color(0xFF6CCBFA), Color(0xFF2A97EC)),
    listOf(Color(0xFFE29BEF), Color(0xFFCB62E2)),
)
val BlueColors = PeopleColors[5]
val OrangeColors = PeopleColors[1]
val GreenColors = PeopleColors[3]

/** For numbers without a name and for what is turned off. */
val NobodyColors = listOf(Color(0xFFB4BEC6), Color(0xFF929DA7))

private val LightExtras = ExtraColors(
    dark = false,
    accent = Color(0xFF1C93E3),
    key = Color(0xFFF1F3F6),
    keyPressed = Color(0xFFD5DCE3),
    floating = Color(0xFFFFFFFF),
    shadow = Color(0x24000000),
    groupedPage = Color(0xFFF0F2F5),
    card = Color(0xFFFFFFFF),
    callPage = listOf(Color(0xFF429CDF), Color(0xFF2C78C3), Color(0xFF2862A6)),
    callCard = Color(0x2E001B33),
    ok = Color(0xFF23873A),
    wait = Color(0xFF9A5B00),
)

private val DarkExtras = ExtraColors(
    dark = true,
    accent = Color(0xFF62B5F5),
    key = Color(0xFF232F3C),
    keyPressed = Color(0xFF3B4C5E),
    floating = Color(0xFF212D3A),
    shadow = Color(0x59000000),
    groupedPage = Color(0xFF111A22),
    card = Color(0xFF1C2733),
    callPage = listOf(Color(0xFF2F6A9B), Color(0xFF214B72), Color(0xFF17324E)),
    callCard = Color(0x33000F1F),
    ok = Color(0xFF4CC262),
    wait = Color(0xFFFFBE63),
)

private val LocalExtras = staticCompositionLocalOf { LightExtras }

val extras: ExtraColors
    @Composable @ReadOnlyComposable get() = LocalExtras.current

/** Green for small text, marks and icons, readable on both themes' cards. */
val okColor: Color
    @Composable @ReadOnlyComposable get() = extras.ok

private val LightColors = lightColorScheme(
    primary = Color(0xFF0A78C8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4F2FD),
    onPrimaryContainer = Color(0xFF0A5C99),
    secondary = Color(0xFF66727D),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4F2FD),
    onSecondaryContainer = Color(0xFF0F1419),
    tertiary = Color(0xFF66727D),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF1F3F6),
    onTertiaryContainer = Color(0xFF0F1419),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0F1419),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F1419),
    surfaceVariant = Color(0xFFF1F3F6),
    onSurfaceVariant = Color(0xFF66727D),
    surfaceTint = Color(0xFFFFFFFF),
    outline = Color(0xFF8A959E),
    outlineVariant = Color(0xFFE3E7EB),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFF0F2F5),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFE3E8ED),
    error = Color(0xFFC62828),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFBE3E3),
    onErrorContainer = Color(0xFF6B1010),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6EBBF6),
    onPrimary = Color(0xFF0B2237),
    primaryContainer = Color(0xFF28415A),
    onPrimaryContainer = Color(0xFFD6EBFD),
    secondary = Color(0xFFA3B4C4),
    onSecondary = Color(0xFF17212B),
    secondaryContainer = Color(0xFF28415A),
    onSecondaryContainer = Color(0xFFF5F7F9),
    tertiary = Color(0xFFA3B4C4),
    onTertiary = Color(0xFF17212B),
    tertiaryContainer = Color(0xFF232F3C),
    onTertiaryContainer = Color(0xFFF5F7F9),
    background = Color(0xFF17212B),
    onBackground = Color(0xFFF5F7F9),
    surface = Color(0xFF17212B),
    onSurface = Color(0xFFF5F7F9),
    surfaceVariant = Color(0xFF232F3C),
    onSurfaceVariant = Color(0xFFA3B4C4),
    surfaceTint = Color(0xFF17212B),
    outline = Color(0xFF7A8B9B),
    outlineVariant = Color(0xFF2B3947),
    surfaceBright = Color(0xFF212D3A),
    surfaceDim = Color(0xFF111A22),
    surfaceContainerLowest = Color(0xFF111A22),
    surfaceContainerLow = Color(0xFF1C2733),
    surfaceContainer = Color(0xFF212D3A),
    surfaceContainerHigh = Color(0xFF232F3C),
    surfaceContainerHighest = Color(0xFF34434F),
    error = Color(0xFFFF8A85),
    onError = Color(0xFF4A0B0B),
    errorContainer = Color(0xFF4A2328),
    onErrorContainer = Color(0xFFFFDAD8),
)

/** The phone's own typeface, in few sizes; the heavier weight is only for titles. */
private val AppTypography = Typography().run {
    fun TextStyle.with(weight: FontWeight, size: TextUnit = fontSize, line: TextUnit = lineHeight) =
        copy(fontWeight = weight, fontSize = size, lineHeight = line, letterSpacing = 0.sp)
    copy(
        displaySmall = displaySmall.with(FontWeight.Normal, 40.sp, 48.sp),
        headlineLarge = headlineLarge.with(FontWeight.SemiBold, 30.sp, 36.sp),
        headlineMedium = headlineMedium.with(FontWeight.Normal, 28.sp, 36.sp),
        headlineSmall = headlineSmall.with(FontWeight.SemiBold, 24.sp, 30.sp),
        titleLarge = titleLarge.with(FontWeight.SemiBold, 20.sp, 26.sp),
        titleMedium = titleMedium.with(FontWeight.Medium, 17.sp, 22.sp),
        titleSmall = titleSmall.with(FontWeight.Medium, 14.sp, 20.sp),
        bodyLarge = bodyLarge.with(FontWeight.Normal, 16.sp, 24.sp),
        bodyMedium = bodyMedium.with(FontWeight.Normal, 14.sp, 20.sp),
        bodySmall = bodySmall.with(FontWeight.Normal, 14.sp, 19.sp),
        labelLarge = labelLarge.with(FontWeight.Medium, 15.sp, 20.sp),
        labelMedium = labelMedium.with(FontWeight.Medium, 13.sp, 17.sp),
        labelSmall = labelSmall.with(FontWeight.Medium, 12.sp, 16.sp),
    )
}

/** Small corners for fields and menus, larger ones for cards and sheets; buttons and bars are round. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AsterPhoneTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalExtras provides if (dark) DarkExtras else LightExtras) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, shapes = AppShapes, typography = AppTypography) {
            // Pages draw their own background, so the text colour on it is set here.
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, content = content)
        }
    }
}

/** The colours of a call: white on the blue page, in both themes. */
@Composable
fun CallTheme(content: @Composable () -> Unit) {
    val extras = extras.copy(
        key = Color.White.copy(alpha = 0.17f),
        keyPressed = Color.White.copy(alpha = 0.42f),
        wait = Color(0xFFFFE2A6),
    )
    val scheme = MaterialTheme.colorScheme.copy(
        surface = extras.callPage[1],
        onSurface = Color.White,
        onSurfaceVariant = Color.White.copy(alpha = 0.86f),
        outline = Color.White.copy(alpha = 0.5f),
        error = Color(0xFFFFDAD7),
    )
    CompositionLocalProvider(LocalExtras provides extras) {
        MaterialTheme(colorScheme = scheme, shapes = AppShapes, typography = AppTypography) {
            CompositionLocalProvider(LocalContentColor provides Color.White, content = content)
        }
    }
}

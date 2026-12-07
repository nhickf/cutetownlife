package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.creativegrpcx.cutetownlife.core.designsystem.resources.Res
import com.creativegrpcx.cutetownlife.core.designsystem.resources.jersey10_regular
import com.creativegrpcx.cutetownlife.core.designsystem.resources.micro5_regular
import kotlin.math.floor
import org.jetbrains.compose.resources.Font

/** The colour modes: Light by day, Dusk from 18:00, High contrast when the High-contrast HUD setting is on. */
enum class ThemeMode {
    Light,
    Dusk,
    HighContrast,
    ;

    /** This mode's semantic colours (tokens.json). */
    val colors: CtlColors
        get() = when (this) {
            Light -> LightColors
            Dusk -> DuskColors
            HighContrast -> HighContrastColors
        }

    companion object {
        /**
         * The mode the UI is drawn in (CTL-818): High contrast whenever [highContrast] is on, whatever the time of day;
         * else [timeOfDay] (Light or Dusk). The world's own tint (day, dusk, typhoon) is drawn by the world either way.
         */
        fun of(timeOfDay: ThemeMode, highContrast: Boolean): ThemeMode = if (highContrast) HighContrast else timeOfDay
    }
}

/**
 * How many dp one art pixel takes. Art and UI are laid out in art pixels and drawn at this whole-number scale,
 * with no smoothing.
 */
@Immutable
data class PixelScale(val dpPerArtPx: Int) {
    init {
        require(dpPerArtPx >= 1) { "dpPerArtPx must be at least 1, was $dpPerArtPx" }
    }

    /** [artPx] art pixels in dp. */
    fun dp(artPx: Int): Dp = (artPx * dpPerArtPx).dp

    /** [artPx] art pixels in dp, for fractional sizes (text). */
    fun dp(artPx: Float): Dp = (artPx * dpPerArtPx).dp

    /** One art pixel in screen pixels. */
    fun px(density: Density): Float = dpPerArtPx * density.density

    companion object {
        /** Phones and tablets: 2 dp per art pixel. */
        val Phone = PixelScale(ScaleTokens.PHONE_DP_PER_ART_PX)

        /** Desktop: floor(window height in dp / 270), at least 2 (a setting later). */
        fun desktop(windowHeight: Dp): PixelScale =
            PixelScale(maxOf(ScaleTokens.PHONE_DP_PER_ART_PX, floor(windowHeight.value / 270f).toInt()))
    }
}

/** The pixel fonts: Jersey 10 for display and titles, Micro 5 for body and labels. */
@Immutable
data class PixelFonts(val display: FontFamily, val body: FontFamily) {
    companion object {
        /**
         * The bundled fonts (docs/design/fonts, SIL Open Font License 1.1; the licences ship as
         * files/licenses/jersey10-OFL.txt and micro5-OFL.txt).
         */
        @Composable
        fun bundled(): PixelFonts {
            val display = FontFamily(Font(Res.font.jersey10_regular))
            val body = FontFamily(Font(Res.font.micro5_regular))
            return remember(display, body) { PixelFonts(display = display, body = body) }
        }
    }
}

/**
 * The type scale (tokens.json "type") at the current pixel scale. [text] is panel text (CTL-874: what a sheet, card,
 * talk box or toast says, sentence case, never below ScaleTokens.MIN_TEXT_ART_PX) and [paragraph] the same size with
 * more line spacing for long rules text ([PixelParagraph]). [body] and [label] (upper case) are for buttons, chips,
 * tabs and the HUD only.
 */
@Immutable
data class CtlTypography(
    val display: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val label: TextStyle,
    val text: TextStyle,
    val paragraph: TextStyle,
)

/** One row of the type scale, in art pixels. */
internal data class TypeToken(
    val family: String,
    val size: Float,
    val lineHeight: Float,
    val letterSpacing: Float,
    val uppercase: Boolean,
)

/**
 * Text sizes follow the pixel scale, not the system font size: a pixel font is only crisp at whole art pixels.
 * So a size in art px becomes sp with the font scale divided out.
 */
internal fun typography(scale: PixelScale, fonts: PixelFonts, density: Density): CtlTypography {
    fun artSp(artPx: Float): TextUnit = (artPx * scale.dpPerArtPx / density.fontScale).sp
    fun style(token: TypeToken) = TextStyle(
        fontFamily = if (token.family.startsWith("Jersey")) fonts.display else fonts.body,
        fontSize = artSp(token.size),
        lineHeight = artSp(token.lineHeight),
        letterSpacing = artSp(token.letterSpacing),
    )
    return CtlTypography(
        display = style(TypeTokens.Display),
        title = style(TypeTokens.Title),
        body = style(TypeTokens.Body),
        label = style(TypeTokens.Label),
        text = style(TypeTokens.Text),
        paragraph = style(TypeTokens.Paragraph),
    )
}

private val LocalCtlColors = staticCompositionLocalOf { LightColors }
private val LocalCtlTypography = staticCompositionLocalOf<CtlTypography?> { null }
private val LocalPixelScale = staticCompositionLocalOf { PixelScale.Phone }
private val LocalThemeMode = staticCompositionLocalOf { ThemeMode.Light }

/** The game's theme: colours of [mode], the type scale and the pixel scale for everything inside. */
@Composable
fun CuteTownTheme(
    mode: ThemeMode = ThemeMode.Light,
    scale: PixelScale = PixelScale.Phone,
    fonts: PixelFonts = PixelFonts.bundled(),
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val type = remember(scale, fonts, density) { typography(scale, fonts, density) }
    CompositionLocalProvider(
        LocalCtlColors provides mode.colors,
        LocalCtlTypography provides type,
        LocalPixelScale provides scale,
        LocalThemeMode provides mode,
        content = content,
    )
}

/** Reads the current theme: `CuteTown.colors.panelFill`, `CuteTown.type.body`, `CuteTown.scale.dp(4)`. */
object CuteTown {
    val colors: CtlColors
        @Composable @ReadOnlyComposable
        get() = LocalCtlColors.current

    val type: CtlTypography
        @Composable @ReadOnlyComposable
        get() = LocalCtlTypography.current ?: error("CuteTown.type read outside CuteTownTheme")

    val scale: PixelScale
        @Composable @ReadOnlyComposable
        get() = LocalPixelScale.current

    val mode: ThemeMode
        @Composable @ReadOnlyComposable
        get() = LocalThemeMode.current
}

package io.github.gcbond.openhc.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.gcbond.openhc.settings.Appearance
import io.github.gcbond.openhc.settings.CardStyle

/** 明暗决定配色和车图，材质决定卡片、轨道、描边和阴影。缩略图也使用这一套。 */
@Immutable
internal class CarPalette(val appearance: Appearance) {
    val dark = appearance.dark
    val glass = appearance.style == CardStyle.GLASS
    val soft = appearance.style == CardStyle.SOFT

    private fun pick(light: Long, night: Long) = Color(if (dark) night else light)

    val Background = when (appearance.style) {
        CardStyle.GLASS -> pick(0xFFD8EAFF, 0xFF1C3559)
        CardStyle.SOFT -> pick(0xFFE5EBF3, 0xFF202938)
        CardStyle.FLAT -> pick(0xFFF2F5F9, 0xFF0B111E)
    }
    val Card = when (appearance.style) {
        CardStyle.GLASS -> pick(0x95FFFFFF, 0xA6172741)
        CardStyle.SOFT -> Background
        CardStyle.FLAT -> pick(0xFFFFFFFF, 0xFF161F2E)
    }
    val Divider = when (appearance.style) {
        CardStyle.GLASS -> pick(0x213F6699, 0x2BBBDCFF)
        CardStyle.SOFT -> pick(0x21354E76, 0x18FFFFFF)
        CardStyle.FLAT -> pick(0xFFDCE3EE, 0x1CFFFFFF)
    }
    val CardBorder = when (appearance.style) {
        CardStyle.GLASS -> pick(0xD0FFFFFF, 0x30D5EAFF)
        CardStyle.SOFT -> Color.Transparent
        CardStyle.FLAT -> Divider
    }
    val Track = when (appearance.style) {
        CardStyle.GLASS -> pick(0x287FABE4, 0x66040E28)
        CardStyle.SOFT -> Background
        CardStyle.FLAT -> pick(0xFFE9EFF7, 0xFF0B1424)
    }
    val NavSelected = when (appearance.style) {
        CardStyle.GLASS -> pick(0xDBF6FBFF, 0xB838547F)
        CardStyle.SOFT -> Background
        CardStyle.FLAT -> pick(0xFFE4EFFF, 0xFF233859)
    }
    val Radius = if (glass) 33.dp else 31.dp
    val Hero = pick(0xFFE3EEFC, 0xFF07182E)
    val Text = pick(0xFF101C33, 0xFFF2F6FF)
    val Text2 = pick(0xFF455976, 0xFFC8D5E8)
    val Muted = pick(0xFF586C85, 0xFFA8BBD3)
    val Accent = pick(0xFF145DE2, 0xFF90BFFF)
    val On = pick(0xFF1768F2, 0xFF2972ED)
    val SwitchOff = if (soft) Track else pick(0xFFA4B2C6, 0xFF51637D)
    val Knob = if (soft) Background else pick(0xFFFFFFFF, 0xFF354768)
    val Raised = if (soft) Background else pick(0xFFFFFFFF, 0xFF1C273B)
    val Warn = pick(0xFF8A4906, 0xFFFFC081)
    val Blue = pick(0xFF2268EF, 0xFF80AEFF)
    val Violet = pick(0xFF7955DF, 0xFFB09BFF)
    val Teal = pick(0xFF008F93, 0xFF5DE0D4)
    val Orange = pick(0xFFDE7517, 0xFFFFB36F)
}

private val LocalPalette = staticCompositionLocalOf { CarPalette(Appearance()) }
internal val Palette: CarPalette @Composable get() = LocalPalette.current

internal fun carText(
    size: Int,
    weight: FontWeight = FontWeight.Normal,
    line: Int = size * 5 / 4,
    spacing: Float = 0f,
) = TextStyle(fontSize = size.sp, fontWeight = weight, lineHeight = line.sp, letterSpacing = spacing.sp)

@Composable
internal fun OpenHcTheme(appearance: Appearance, content: @Composable () -> Unit) {
    val palette = remember(appearance) { CarPalette(appearance) }
    val colors = remember(palette) {
        (if (palette.dark) darkColorScheme() else lightColorScheme()).copy(
            primary = palette.On,
            onPrimary = Color.White,
            background = palette.Background,
            onBackground = palette.Text,
            surface = palette.Raised,
            onSurface = palette.Text,
            onSurfaceVariant = palette.Text2,
            outline = palette.Muted,
            error = palette.Warn,
        )
    }
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}

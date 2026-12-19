package io.github.gcbond.openhc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.gcbond.openhc.BuildConfig
import io.github.gcbond.openhc.R
import io.github.gcbond.openhc.connection.ScreenSpec
import io.github.gcbond.openhc.settings.AppSettings
import io.github.gcbond.openhc.settings.AudioPreferences

@Composable
internal fun resolution(screen: ScreenSpec) = stringResource(R.string.screen_size, screen.width, screen.height)

@Composable
internal fun Shortcuts(settings: AppSettings, screen: ScreenSpec, layout: CarLayout, open: (SettingsCategory) -> Unit) {
    val context = LocalContext.current
    val audio = remember(context) { AudioPreferences(context) }
    val colors = Palette
    val fps = settings.fps
    val appearance = colors.appearance
    val frameRate = if (fps == 0) stringResource(R.string.auto_fps) else stringResource(R.string.settings_fps_fixed, fps)
    val cards = listOf(
        SettingsCategory.PICTURE to (resolution(screen) + " · " + frameRate),
        SettingsCategory.AUDIO to if (audio.enabled) {
            stringResource(R.string.audio_summary, audio.codec.name)
        } else stringResource(R.string.audio_phone),
        SettingsCategory.APPEARANCE to stringResource(
            R.string.appearance_summary, stringResource(appearance.style.label), stringResource(appearance.modeLabel),
        ),
        SettingsCategory.ABOUT to stringResource(R.string.home_version, BuildConfig.VERSION_NAME),
    )
    Column {
        Row(Modifier.fillMaxWidth().height(53.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.shortcuts), style = carText(28, FontWeight.Bold), color = colors.Text)
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.clip(RoundedCornerShape(17.dp)).clickable(role = Role.Button) { open(SettingsCategory.PICTURE) }
                    .height(53.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CarIcon(R.drawable.ic_gear_six, colors.Text2, Modifier.size(29.dp))
                Text(stringResource(R.string.all_settings), style = carText(21, FontWeight.Medium), color = colors.Text2)
                CarIcon(R.drawable.ic_caret_right, colors.Text2, Modifier.size(19.dp))
            }
        }
        cards.chunked(if (layout.portrait) 2 else 4).forEach { row ->
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(if (layout.compact) 18.dp else 26.dp)) {
                for ((category, summary) in row) {
                    val tint = when (category) {
                        SettingsCategory.AUDIO -> colors.Violet
                        SettingsCategory.APPEARANCE -> colors.Teal
                        SettingsCategory.ABOUT -> colors.Orange
                        else -> colors.Blue
                    }
                    val compact = layout.compact
                    val inset = if (compact) 17.dp else 28.dp
                    Row(
                        Modifier.weight(1f).height(if (compact) 116.dp else 130.dp).panel(colors)
                            .clickable(role = Role.Button) { open(category) }.padding(horizontal = inset),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconTile(category.icon, tint, colors, small = compact)
                        Spacer(Modifier.width(if (compact) 12.dp else 20.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                stringResource(category.label), style = carText(if (compact) 23 else 26, FontWeight.SemiBold),
                                color = colors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                summary, style = carText(if (compact) 17 else 20), color = colors.Text2,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        CarIcon(R.drawable.ic_caret_right, colors.Muted, Modifier.size(if (compact) 20.dp else 24.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun IconTile(icon: Int, tint: Color, colors: CarPalette, small: Boolean = false) {
    val radius = if (small) 16.dp else 20.dp
    Box(
        Modifier.size(if (small) 52.dp else 64.dp)
            .then(if (colors.soft) Modifier.relief(colors, radius, small = true) else Modifier)
            .background(if (colors.soft) colors.Background else tint.copy(alpha = .13f), RoundedCornerShape(radius)),
        contentAlignment = Alignment.Center,
    ) {
        CarIcon(icon, tint, Modifier.size(if (small) 32.dp else 38.dp))
    }
}

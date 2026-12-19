package io.github.gcbond.openhc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.gcbond.openhc.R
import io.github.gcbond.openhc.connection.ScreenSpec
import io.github.gcbond.openhc.settings.Appearance
import io.github.gcbond.openhc.settings.CardStyle

internal val CardStyle.label: Int
    get() = when (this) {
        CardStyle.GLASS -> R.string.skin_glass
        CardStyle.SOFT -> R.string.skin_soft
        CardStyle.FLAT -> R.string.skin_flat
    }

internal val Appearance.modeLabel: Int get() = if (dark) R.string.theme_dark else R.string.theme_light

@Composable
internal fun AppearanceSection(screen: ScreenSpec, onChange: (Appearance) -> Unit) {
    val colors = Palette
    val current = colors.appearance
    Spacer(Modifier.height(15.dp))
    RowHeader(stringResource(R.string.card_style))
    Spacer(Modifier.height(24.dp))
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        for (style in CardStyle.entries) {
            val selected = current.style == style
            val appearance = current.copy(style = style)
            val preview = remember(appearance) { CarPalette(appearance) }
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(21.dp))
                    .selectable(selected, role = Role.RadioButton) { onChange(appearance) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val edge = if (selected) colors.Accent else Color.Transparent
                Box(
                    Modifier.fillMaxWidth().height(200.dp).clearAndSetSemantics { }.clip(RoundedCornerShape(21.dp))
                        .background(preview.Background).border(2.dp, edge, RoundedCornerShape(21.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Wallpaper(preview, sample = true)
                    Row(
                        Modifier.fillMaxWidth(.83f).panel(preview, 20.dp, sample = true).padding(horizontal = 19.dp, vertical = 23.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!LocalCarLayout.current.portrait) {
                            IconTile(R.drawable.ic_monitor, preview.Blue, preview, small = true)
                            Spacer(Modifier.width(14.dp))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(R.string.settings_group_picture), style = carText(20, FontWeight.SemiBold), color = preview.Text)
                            Text(resolution(screen), style = carText(17), color = preview.Text2)
                        }
                    }
                }
                Row(
                    Modifier.padding(top = 16.dp, bottom = 15.dp).height(31.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Text(
                        stringResource(style.label),
                        style = carText(20, if (selected) FontWeight.SemiBold else FontWeight.Medium),
                        color = if (selected) colors.Accent else colors.Text,
                    )
                    if (selected) CarIcon(R.drawable.ic_check_circle, colors.Accent, Modifier.size(28.dp))
                }
            }
        }
    }
    HorizontalDivider(color = colors.Divider)
    ChoiceRow(
        stringResource(R.string.mode), stringResource(R.string.mode_summary),
        listOf(stringResource(R.string.theme_light), stringResource(R.string.theme_dark)),
        selected = if (current.dark) 1 else 0,
        icons = listOf(R.drawable.ic_sun, R.drawable.ic_moon),
    ) { onChange(current.copy(dark = it == 1)) }
}

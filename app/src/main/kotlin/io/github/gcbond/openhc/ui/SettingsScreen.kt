package io.github.gcbond.openhc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.gcbond.openhc.R
import io.github.gcbond.openhc.connection.Phase
import io.github.gcbond.openhc.connection.ScreenSpec
import io.github.gcbond.openhc.settings.AppSettings
import io.github.gcbond.openhc.settings.Appearance

internal enum class SettingsCategory(val label: Int, val icon: Int, val hint: Int? = R.string.apply_next) {
    PICTURE(R.string.settings_group_picture, R.drawable.ic_monitor),
    AUDIO(R.string.settings_audio, R.drawable.ic_speaker_high),
    APPEARANCE(R.string.appearance, R.drawable.ic_palette, R.string.apply_now),
    CONNECTION(R.string.settings_group_connection, R.drawable.ic_usb, R.string.apply_now),
    KEYS(R.string.settings_media_keys, R.drawable.ic_steering_wheel),
    STARTUP(R.string.settings_boot_title, R.drawable.ic_power, R.string.apply_boot),
    DIAGNOSTICS(R.string.settings_group_diagnostics, R.drawable.ic_file_text, null),
    ABOUT(R.string.about, R.drawable.ic_info, null),
}

@Composable
internal fun ColumnScope.SettingsScreen(
    settings: AppSettings,
    screen: ScreenSpec,
    phase: Phase,
    initialCategory: SettingsCategory,
    onAppearance: (Appearance) -> Unit,
    status: VehicleStatus,
) {
    var selected by rememberSaveable(initialCategory) { mutableStateOf(initialCategory) }
    val layout = LocalCarLayout.current
    val colors = Palette
    val details: @Composable (Modifier) -> Unit = { modifier ->
        key(selected) {
            Details(selected, modifier.panel(colors)) { advanced ->
                when (selected) {
                    SettingsCategory.PICTURE -> PictureSettingsSection(settings, screen)
                    SettingsCategory.AUDIO -> AudioSettingsSection(advanced)
                    SettingsCategory.APPEARANCE -> AppearanceSection(screen, onAppearance)
                    SettingsCategory.CONNECTION -> UsbAutoConnectSettingsSection()
                    SettingsCategory.KEYS -> MediaKeySettingsSection()
                    SettingsCategory.STARTUP -> BootStartSettingsSection()
                    SettingsCategory.DIAGNOSTICS -> DiagnosticsSettingsSection()
                    SettingsCategory.ABOUT -> AboutSection(screen, phase, status)
                }
            }
        }
    }
    if (layout.portrait) {
        Row(
            Modifier.fillMaxWidth().panel(colors).horizontalScroll(rememberScrollState()).padding(12.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            SettingsCategory.entries.forEach { category ->
                NavItem(category, selected == category, Modifier.height(60.dp)) { selected = category }
            }
        }
        details(Modifier.fillMaxWidth().weight(1f))
    } else {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(if (layout.compact) 22.dp else 30.dp)) {
            BoxWithConstraints(Modifier.width(if (layout.compact) 252.dp else 320.dp).fillMaxHeight().panel(colors).padding(18.dp)) {
                val gap = 7.dp
                val count = SettingsCategory.entries.size
                val itemHeight = ((maxHeight - gap * (count - 1)) / count).coerceAtLeast(53.dp)
                Column(
                    Modifier.verticalScroll(rememberScrollState()).selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    SettingsCategory.entries.forEach { category ->
                        NavItem(category, selected == category, Modifier.fillMaxWidth().height(itemHeight)) { selected = category }
                    }
                }
            }
            details(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun NavItem(category: SettingsCategory, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = Palette
    val color = if (selected) colors.Accent else colors.Text2
    val radius = 17.dp
    // 从快捷卡直达靠后的分类时，窄屏的横向导航和低屏的纵向导航都应看得见选中项。
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) {
        if (selected) requester.bringIntoView()
    }
    Row(
        modifier.bringIntoViewRequester(requester).clip(RoundedCornerShape(radius))
            .then(if (selected) Modifier.background(colors.NavSelected).relief(colors, radius, inset = true) else Modifier)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = if (LocalCarLayout.current.compact) 14.dp else 21.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(17.dp),
    ) {
        CarIcon(category.icon, color, Modifier.size(30.dp))
        Text(
            stringResource(category.label),
            style = carText(22, if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = color,
        )
    }
}

@Composable
private fun Details(category: SettingsCategory, modifier: Modifier, content: @Composable (advanced: Boolean) -> Unit) {
    val colors = Palette
    val side = if (LocalCarLayout.current.compact) 28.dp else 40.dp
    var advanced by rememberSaveable { mutableStateOf(false) }
    Column(modifier.padding(start = side, end = side, bottom = 20.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 80.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(stringResource(category.label), style = carText(28, FontWeight.Bold), color = colors.Text)
            Spacer(Modifier.weight(1f))
            if (category == SettingsCategory.AUDIO) {
                ActionButton(
                    stringResource(if (advanced) R.string.audio_basic else R.string.audio_advanced),
                    { advanced = !advanced }, plain = true,
                    icon = if (advanced) R.drawable.ic_arrow_left else R.drawable.ic_gear_six,
                )
            }
            category.hint?.let { RowDescription(stringResource(it)) }
        }
        HorizontalDivider(color = colors.Divider)
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val minHeight = when (category) {
                SettingsCategory.PICTURE -> maxHeight / 5
                SettingsCategory.AUDIO -> maxHeight / 6
                else -> 94.dp
            }.coerceAtLeast(76.dp)
            CompositionLocalProvider(LocalRowHeight provides minHeight) {
                key(advanced) {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        content(advanced)
                    }
                }
            }
        }
    }
}

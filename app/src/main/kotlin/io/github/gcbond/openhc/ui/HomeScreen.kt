package io.github.gcbond.openhc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.gcbond.openhc.R
import io.github.gcbond.openhc.connection.ConnectionUiState
import io.github.gcbond.openhc.connection.Notice
import io.github.gcbond.openhc.connection.Phase
import io.github.gcbond.openhc.connection.ScreenSpec
import io.github.gcbond.openhc.connection.Step
import io.github.gcbond.openhc.settings.AppSettings

internal class HomeActions(
    val onStart: () -> Unit,
    val onStop: () -> Unit,
    val onRetryNow: () -> Unit,
    val onGrantVpn: () -> Unit,
    val onResetTrustStore: () -> Unit,
)

@Composable
internal fun ColumnScope.HomeScreen(
    wired: ConnectionUiState,
    identityProblem: String?,
    settings: AppSettings,
    screen: ScreenSpec,
    actions: HomeActions,
    onShowProjection: () -> Unit,
    onOpenSettings: (SettingsCategory) -> Unit,
) {
    CarScene(Modifier.fillMaxWidth().weight(1f).panel(Palette, 37.dp, Palette.Hero)) {
        // 切换连接阶段时只重置操作区和弹窗，保留已解码的日夜主图。
        key(wired.phase, wired.attempt, wired.pinCode != null, wired.notice) {
            ConnectionContent(
                wired.withoutIdentityNotice(), identityProblem, actions, onShowProjection,
                Modifier.align(Alignment.CenterStart),
            )
        }
    }
    Shortcuts(settings, screen, LocalCarLayout.current, onOpenSettings)
}

private enum class PopUp { HELP, CONFIGURATION, RESET }

@Composable
private fun ConnectionContent(
    state: ConnectionUiState,
    problem: String?,
    actions: HomeActions,
    showProjection: () -> Unit,
    modifier: Modifier,
) {
    var popUp by remember { mutableStateOf<PopUp?>(null) }
    val dismiss = { popUp = null }
    val phase = state.phase
    val notice = state.notice
    val vpn = notice == Notice.VpnConsentRequired
    val reset = notice is Notice.TrustStoreCorrupt
    val pin = state.pinCode?.takeIf { phase == Phase.PAIRING }
    val compact = LocalCarLayout.current.compact
    val portrait = LocalCarLayout.current.portrait
    val title = when {
        vpn -> stringResource(R.string.vpn_required_title)
        reset -> stringResource(R.string.reset_title)
        phase == Phase.PROJECTING -> state.phoneName ?: stringResource(R.string.projecting_title)
        else -> phaseTitle(phase)
    }
    val hint = when {
        vpn -> stringResource(R.string.notice_vpn_required)
        phase == Phase.REPLUG_REQUIRED && notice != null -> noticeText(notice) + "。" + phaseHint(state)
        notice != null -> noticeText(notice)
        else -> phaseHint(state)
    }
    BoxWithConstraints(
        modifier
            .fillMaxWidth(if (portrait) 1f else if (compact) .56f else .6f)
            .padding(start = if (compact) 48.dp else 76.dp, end = 20.dp),
    ) {
        val dense = pin != null || maxHeight < 335.dp || hint.length > 42
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(state)
                if (problem != null) {
                    Spacer(Modifier.width(16.dp))
                    Text(
                        stringResource(R.string.home_identity_title), color = Palette.Warn,
                        style = carText(19, FontWeight.Medium),
                        modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) { popUp = PopUp.CONFIGURATION }
                            .padding(8.dp),
                    )
                }
            }
            Spacer(Modifier.height(if (dense) 11.dp else 22.dp))
            val titleSize = if (dense) 40 else if (compact) 49 else 57
            Text(
                title, color = Palette.Text, style = carText(titleSize, FontWeight.Bold, spacing = -titleSize * .025f),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(if (dense) 4.dp else 15.dp))
            Text(hint, style = carText(if (compact) 21 else 23, line = if (dense) 30 else 35), color = Palette.Text2)
            if (pin != null) PinCode(pin)
            Spacer(Modifier.height(if (dense) 19.dp else 40.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(30.dp), verticalAlignment = Alignment.CenterVertically) {
                when {
                    phase == Phase.PROJECTING -> ActionButton(
                        stringResource(R.string.action_show_projection), showProjection,
                        primary = true, large = true, icon = R.drawable.ic_monitor_play,
                    )
                    vpn -> ActionButton(
                        stringResource(R.string.action_grant_vpn), actions.onGrantVpn,
                        primary = true, large = true, icon = R.drawable.ic_shield_check,
                    )
                    phase == Phase.REPLUG_REQUIRED -> ActionButton(
                        stringResource(R.string.action_retry_now), actions.onRetryNow,
                        primary = true, large = true, icon = R.drawable.ic_arrow_clockwise,
                    )
                    reset -> ActionButton(
                        stringResource(R.string.action_reset_trust), { popUp = PopUp.RESET },
                        primary = true, large = true, icon = R.drawable.ic_arrow_clockwise,
                    )
                    phase == Phase.IDLE -> ActionButton(
                        stringResource(if (notice != null) R.string.action_retry_now else R.string.action_start),
                        { if (problem == null) actions.onStart() else popUp = PopUp.CONFIGURATION },
                        primary = true, large = true,
                        icon = if (notice != null) R.drawable.ic_arrow_clockwise else R.drawable.ic_plugs_connected,
                    )
                    else -> ActionButton(
                        stringResource(R.string.connection_help), { popUp = PopUp.HELP },
                        primary = true, large = true, icon = R.drawable.ic_question,
                    )
                }
                if (phase == Phase.IDLE && !vpn) {
                    ActionButton(
                        stringResource(R.string.connection_help), { popUp = PopUp.HELP },
                        icon = R.drawable.ic_question, plain = true, large = true,
                    )
                } else {
                    ActionButton(
                        stringResource(if (phase == Phase.PROJECTING) R.string.disconnect else R.string.action_stop),
                        actions.onStop, enabled = phase != Phase.STOPPING, large = true,
                    )
                }
            }
        }
    }
    when (popUp) {
        PopUp.HELP -> ConnectionHelp(dismiss)
        PopUp.CONFIGURATION -> if (problem != null) {
            CarDialog(stringResource(R.string.home_identity_title), dismiss) { RowDescription(problem) }
        }
        PopUp.RESET -> if (reset) {
            CarDialog(stringResource(R.string.reset_title), dismiss, stringResource(R.string.action_reset_trust), {
                dismiss()
                actions.onResetTrustStore()
            }) { RowDescription(hint) }
        }
        null -> Unit
    }
}

@Composable
private fun StatusPill(state: ConnectionUiState) {
    val colors = Palette
    val warning = state.notice != null || state.phase == Phase.USB_DEBUGGING_ON ||
        state.phase == Phase.REPLUG_REQUIRED || state.step == Step.PHONE_SWITCH_SLOW
    val dot = when {
        warning -> colors.Orange
        state.phase == Phase.IDLE -> Color(0xFF8595AE)
        state.phase == Phase.PROJECTING -> Color(0xFF0AB689)
        else -> colors.Blue
    }
    Row(
        Modifier.background(if (colors.dark) Color(0x1A94BCFF) else Color(0xA8FFFFFF), CircleShape)
            .border(1.dp, if (colors.dark) Color(0x20CEE4FF) else Color(0x96FFFFFF), CircleShape)
            .padding(horizontal = 18.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Box(Modifier.size(11.dp).background(dot, CircleShape))
        Text(stringResource(statusLabel(state)), style = carText(19, FontWeight.Medium), color = colors.Text2)
    }
}

@Composable
private fun PinCode(pin: String) {
    val label = stringResource(R.string.home_pin_description, pin)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 15.dp)) {
        val (box, gap) = PinLayout.pinRow(maxWidth.value, pin.length, PinLayout.PIN_BOX_COMPACT)
        Row(
            Modifier.clearAndSetSemantics { contentDescription = label },
            horizontalArrangement = Arrangement.spacedBy(minOf(11.dp, gap.dp * 2)),
        ) {
            pin.forEach { digit ->
                Box(
                    Modifier.size(box.dp).background(Palette.Card, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(digit.toString(), style = carText((box * .64f).toInt(), FontWeight.Bold), color = Palette.Text)
                }
            }
        }
    }
}

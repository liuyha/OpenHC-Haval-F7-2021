package io.github.gcbond.openhc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.gcbond.openhc.BuildConfig
import io.github.gcbond.openhc.IdentityLoader
import io.github.gcbond.openhc.R
import io.github.gcbond.openhc.connection.ConnectionUiState
import io.github.gcbond.openhc.connection.Notice
import io.github.gcbond.openhc.connection.Phase
import io.github.gcbond.openhc.connection.Step

/** 首页上和有线连接有关的操作。 */
internal class HomeActions(
    val onStart: () -> Unit,
    val onStop: () -> Unit,
    val onRetryNow: () -> Unit,
    val onGrantVpn: () -> Unit,
    val onResetTrustStore: () -> Unit,
)

/** 插线时由 MainActivity 发起连接，首页也可以手动开始、重试或返回投屏。 */
@Composable
internal fun HomeScreen(
    wired: ConnectionUiState,
    identity: IdentityLoader.Result,
    actions: HomeActions,
    onShowProjection: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Palette.Background)
            .systemBarsPadding(),
    ) {
        val compact = maxHeight < Dimens.CompactHeight
        val side = if (maxWidth >= Dimens.WIDE_PAGE_MIN) Dimens.PageSide else Dimens.PageSideNarrow
        val gap = if (compact) 12.dp else 20.dp
        CompositionLocalProvider(LocalCompact provides compact) {
            Column(Modifier.fillMaxSize().padding(horizontal = side)) {
                TopBar(
                    start = { TopBarButton(stringResource(R.string.action_settings), onOpenSettings, glyph = Glyphs.Gear) },
                    end = {
                        AppMark()
                        PageTitle(stringResource(R.string.app_name))
                    },
                    modifier = Modifier.padding(top = if (compact) 10.dp else 18.dp),
                )
                CardBox(Modifier.weight(1f).fillMaxWidth().padding(top = gap, bottom = if (compact) 8.dp else 12.dp)) {
                    // 内容居中。屏幕较矮时只滚动卡片内的状态和按钮，保留顶栏和页脚。
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically),
                        ) {
                            IdentityHomeNotice(identity)
                            if (identity is IdentityLoader.Result.Loaded) {
                                ConnectionContent(wired.withoutIdentityNotice(), actions, onShowProjection)
                            }
                        }
                    }
                }
                HomeFooter()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionContent(state: ConnectionUiState, actions: HomeActions, onShowProjection: () -> Unit) {
    val compact = LocalCompact.current
    val warning = state.phase == Phase.USB_DEBUGGING_ON || state.phase == Phase.REPLUG_REQUIRED ||
        state.step == Step.PHONE_SWITCH_SLOW
    IconTile(Glyphs.Plug)
    Text(
        phaseTitle(state.phase),
        style = UiType.cardTitle(compact),
        color = if (warning) Palette.Warn else Palette.Text,
        textAlign = TextAlign.Center,
    )
    Text(
        phaseHint(state),
        style = UiType.cardText(compact),
        color = if (warning) Palette.Warn else Palette.Text2,
        textAlign = TextAlign.Center,
    )
    val pin = state.pinCode
    if (state.phase == Phase.PAIRING && pin != null) {
        BoxWithConstraints(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
            val (box, gap) = PinLayout.pinRow(
                maxWidth.value,
                pin.length,
                if (compact) PinLayout.PIN_BOX_COMPACT else PinLayout.PIN_BOX,
            )
            PinBoxes(pin, box.dp, gap.dp, Modifier.fillMaxWidth(), description = stringResource(R.string.home_pin_description, pin))
        }
    }
    state.notice?.let { WarnBanner(noticeText(it)) }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.phase == Phase.IDLE) {
            when (state.notice) {
                Notice.VpnConsentRequired -> PillButton(stringResource(R.string.action_grant_vpn), actions.onGrantVpn, wide = true)
                is Notice.TrustStoreCorrupt -> PillButton(stringResource(R.string.action_reset_trust), actions.onResetTrustStore, wide = true)
                else -> PillButton(stringResource(R.string.action_start), actions.onStart, wide = true)
            }
        } else {
            if (state.phase == Phase.PROJECTING) {
                PillButton(stringResource(R.string.action_show_projection), onShowProjection)
            }
            if (state.phase == Phase.REPLUG_REQUIRED) {
                PillButton(stringResource(R.string.action_retry_now), actions.onRetryNow, primary = false)
            }
            PillButton(
                stringResource(R.string.action_stop),
                actions.onStop,
                primary = false,
                enabled = state.phase != Phase.STOPPING,
            )
        }
    }
}

@Composable
private fun HomeFooter() {
    val style = UiType.footer(LocalCompact.current)
    Row(
        Modifier.fillMaxWidth().padding(bottom = if (LocalCompact.current) 8.dp else 14.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(stringResource(R.string.home_vehicle), style = style, color = Palette.Muted, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.home_version, BuildConfig.VERSION_NAME), style = style, color = Palette.Muted)
    }
}

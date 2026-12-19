package io.github.gcbond.openhc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.gcbond.openhc.R
import kotlin.math.min

/** 设计稿以 1920 × 720 像素为基准。较窄的横屏减小留白，竖屏改用两列快捷卡。 */
internal data class CarLayout(val density: Float, val compact: Boolean, val portrait: Boolean) {
    companion object {
        fun forWindow(width: Int, height: Int): CarLayout {
            val w = width.coerceAtLeast(1).toFloat()
            val h = height.coerceAtLeast(1).toFloat()
            val portrait = w < h * 1.25f
            val scale = if (portrait) w / 880f else min(w / 1440f, h / 720f).coerceAtLeast(w / 2200f)
            return CarLayout(scale, w / scale < 1700f || h / scale < 675f, portrait)
        }
    }
}

internal val LocalCarLayout = staticCompositionLocalOf { CarLayout(1f, false, false) }

/** 只对车机控件换算设计尺寸。解码画面、输入坐标以及声明给手机的 DPI 使用各自原有的物理尺寸。 */
@Composable
internal fun CarViewport(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().displayCutoutPadding()) {
        val layout = CarLayout.forWindow(constraints.maxWidth, constraints.maxHeight)
        val density = Density(layout.density, LocalDensity.current.fontScale)
        CompositionLocalProvider(
            LocalDensity provides density, LocalCarLayout provides layout, content = content,
        )
    }
}

@Composable
internal fun CarShell(
    onBack: (() -> Unit)?,
    content: @Composable ColumnScope.(VehicleStatus) -> Unit,
) {
    val colors = Palette
    val compact = LocalCarLayout.current.compact
    val status = rememberVehicleStatus()
    CompositionLocalProvider(LocalGlass provides rememberGlass()) {
        Box(Modifier.fillMaxSize().background(colors.Background)) {
            Wallpaper(colors)
            Column(
                Modifier.fillMaxSize().padding(
                    start = if (compact) 34.dp else 52.dp,
                    end = if (compact) 34.dp else 52.dp,
                    top = if (compact) 18.dp else 22.dp,
                    bottom = if (compact) 26.dp else 34.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 20.dp),
            ) {
                Row(Modifier.fillMaxWidth().height(62.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack == null) Brand() else {
                        BackButton(stringResource(R.string.action_back), onBack)
                        Spacer(Modifier.width(20.dp))
                        Text(stringResource(R.string.settings_title), style = carText(33, FontWeight.Bold), color = colors.Text)
                    }
                    Spacer(Modifier.weight(1f))
                    StatusBar(status)
                }
                content(status)
            }
        }
    }
}

@Composable
private fun Brand() {
    val colors = Palette
    val shape = RoundedCornerShape(17.dp)
    Box(
        Modifier.size(57.dp).shadow(9.dp, shape, ambientColor = colors.On, spotColor = colors.On).background(colors.On),
        contentAlignment = Alignment.Center,
    ) {
        CarIcon(R.drawable.ic_devices, Color.White, Modifier.size(39.dp))
    }
    Spacer(Modifier.width(14.dp))
    Text(stringResource(R.string.app_name), style = carText(35, FontWeight.Bold, spacing = -1.6f), color = colors.Text)
    Spacer(Modifier.width(28.dp))
    Spacer(Modifier.width(2.dp).height(32.dp).background(colors.Muted.copy(alpha = .55f)))
    Spacer(Modifier.width(28.dp))
    Text(stringResource(R.string.home_vehicle), style = carText(26, FontWeight.Medium, spacing = -.5f), color = colors.Text)
}

@Composable
internal fun BackButton(text: String, onBack: () -> Unit, modifier: Modifier = Modifier, floating: Boolean = false) {
    Row(
        modifier.clip(RoundedCornerShape(17.dp)).clickable(role = Role.Button, onClick = onBack)
            .height(if (floating) 68.dp else 60.dp)
            .padding(start = if (floating) 20.dp else 4.dp, end = if (floating) 34.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        CarIcon(R.drawable.ic_arrow_left, Palette.Text, Modifier.size(32.dp))
        Text(text, style = carText(23, FontWeight.Medium), color = Palette.Text)
    }
}

@Composable
private fun StatusBar(status: VehicleStatus) {
    val colors = Palette
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(23.dp)) {
        StatusIcon(R.drawable.ic_bluetooth, stringResource(R.string.bluetooth), status.bluetooth)
        StatusIcon(R.drawable.ic_wifi_high, stringResource(R.string.wifi), status.wifi)
        Spacer(Modifier.width(1.dp).height(32.dp).background(colors.Text2.copy(alpha = .3f)))
        if (!LocalCarLayout.current.portrait) {
            Text(status.date, style = carText(22, FontWeight.Medium), color = colors.Text2)
        }
        Text(status.time, style = carText(32, FontWeight.SemiBold, spacing = -.6f), color = colors.Text)
    }
}

@Composable
private fun StatusIcon(icon: Int, label: String, state: RadioState) {
    val on = state == RadioState.CONNECTED || state == RadioState.ON
    CarIcon(
        icon, if (on) Palette.Text else Palette.Muted.copy(alpha = .6f),
        Modifier.size(32.dp), description = label + stringResource(state.label),
    )
}

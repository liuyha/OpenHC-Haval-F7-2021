package io.github.gcbond.openhc.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.gcbond.openhc.BuildConfig
import io.github.gcbond.openhc.R
import io.github.gcbond.openhc.connection.Phase
import io.github.gcbond.openhc.connection.ScreenSpec

@Composable
internal fun AboutSection(screen: ScreenSpec, phase: Phase, status: VehicleStatus) {
    val colors = Palette
    Spacer(Modifier.height(22.dp))
    CarScene(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(23.dp)), banner = true) {
        Column(Modifier.align(Alignment.CenterStart).padding(start = 43.dp)) {
            Text(stringResource(R.string.home_vehicle), style = carText(38, FontWeight.Bold, spacing = -1.3f), color = colors.Text)
            Spacer(Modifier.height(10.dp))
            RowDescription(stringResource(R.string.version_build, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
            RowDescription(stringResource(R.string.fork_source))
        }
    }
    Spacer(Modifier.height(13.dp))
    val facts = listOf(
        R.string.settings_resolution to resolution(screen),
        R.string.projection_method to stringResource(R.string.usb_projection),
        R.string.projection_status to stringResource(if (phase == Phase.PROJECTING) R.string.phase_projecting else R.string.not_projecting),
        R.string.system_release to "Android ${Build.VERSION.RELEASE}",
        R.string.bluetooth to stringResource(status.bluetooth.label),
        R.string.wifi to stringResource(status.wifi.label),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(if (LocalCarLayout.current.compact) 44.dp else 80.dp)) {
        facts.chunked(3).forEach { column ->
            Column(Modifier.weight(1f)) {
                column.forEachIndexed { index, (label, value) ->
                    if (index > 0) HorizontalDivider(color = colors.Divider)
                    Row(
                        Modifier.fillMaxWidth().height(79.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(label), style = carText(22), color = colors.Text2)
                        Text(value, style = carText(23, FontWeight.Medium), color = colors.Text)
                    }
                }
            }
        }
    }
}

package io.github.gcbond.openhc.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import io.github.gcbond.openhc.R
import io.github.gcbond.openhc.projection.SystemBars

@Composable
internal fun CarDialog(
    title: String,
    onDismiss: () -> Unit,
    confirm: String = stringResource(R.string.reconnect_reminder_ok),
    onConfirm: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Dialog 使用独立窗口，默认会恢复系统密度和导航栏。保持车机画布的换算比例。
    val density = LocalDensity.current
    Dialog(onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) {
            if (window != null) {
                window.setDimAmount(.46f)
                SystemBars.hide(window, window.decorView)
            }
        }
        CompositionLocalProvider(LocalDensity provides density) {
            val colors = Palette
            Column(
                Modifier.padding(20.dp).widthIn(max = 820.dp).heightIn(max = 660.dp).fillMaxWidth()
                    .panel(colors, fill = colors.Raised).padding(horizontal = 40.dp, vertical = 32.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = carText(28, FontWeight.Bold), color = colors.Text, modifier = Modifier.weight(1f))
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        CarIcon(R.drawable.ic_x, colors.Text, Modifier.size(28.dp), stringResource(R.string.close))
                    }
                }
                Spacer(Modifier.height(20.dp))
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), content = content)
                Spacer(Modifier.height(24.dp))
                Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    if (onConfirm != null) ActionButton(stringResource(R.string.cancel), onDismiss)
                    ActionButton(confirm, onConfirm ?: onDismiss, primary = true)
                }
            }
        }
    }
}

@Composable
internal fun ConnectionHelp(onDismiss: () -> Unit) {
    CarDialog(stringResource(R.string.connection_help), onDismiss) {
        val items = listOf(
            R.string.help_prepare to R.string.help_prepare_text,
            R.string.help_connect to R.string.help_connect_text,
            R.string.help_pair to R.string.help_pair_text,
        )
        items.forEachIndexed { index, (title, body) ->
            Row(Modifier.padding(vertical = 9.dp)) {
                Text("${index + 1}.", style = carText(21, FontWeight.Bold), color = Palette.Accent, modifier = Modifier.width(34.dp))
                Column {
                    Text(stringResource(title), style = carText(21, FontWeight.Bold), color = Palette.Text)
                    RowDescription(stringResource(body), Modifier.padding(top = 4.dp))
                }
            }
        }
        Note(stringResource(R.string.help_replug))
    }
}

package io.github.gcbond.openhc.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.gcbond.openhc.R
import io.github.gcbond.openhc.platform.net.VpnConsent
import io.github.gcbond.openhc.startup.BootOutcome
import io.github.gcbond.openhc.startup.BootRecord
import io.github.gcbond.openhc.startup.BootStart
import io.github.gcbond.openhc.startup.BootStartPolicy
import java.text.DateFormat
import java.util.Date

/** 开机时打开应用并等插线。开启后显示系统自启动和悬浮窗授权提示。 */
@Composable
internal fun BootStartSettingsSection() {
    val context = LocalContext.current
    var enabled by remember(context) { mutableStateOf(BootStart.isEnabled(context)) }
    var silent by remember(context) { mutableStateOf(BootStart.isSilent(context)) }
    var notifications by remember(context) { mutableStateOf(notificationsGranted(context)) }
    val vpnGranted = remember(context) { VpnConsent.isGranted(context) }
    var overlay by remember(context) { mutableStateOf(BootStart.canDrawOverlays(context)) }
    val record = remember(context) { BootStart.lastRecord(context) }
    val installedAt = remember(context) { BootStart.installedAtMillis(context) }
    // 从系统设置页回来时重查悬浮窗权限。
    val settingsPage = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        overlay = BootStart.canDrawOverlays(context)
        notifications = notificationsGranted(context)
    }
    // 静默时等待的常驻通知要通知权限（安卓 13 起）：打开静默时没有就问一次，之后在这一行提示、点提示去系统设置开。
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifications = notificationsGranted(context)
    }
    val noSettingsPage = stringResource(R.string.settings_boot_no_settings_page)
    val openFirstAvailable = { intents: List<Intent> ->
        val opened = intents.any { intent ->
            try {
                settingsPage.launch(intent)
                true
            } catch (e: ActivityNotFoundException) {
                false
            }
        }
        if (!opened) Toast.makeText(context, noSettingsPage, Toast.LENGTH_LONG).show()
    }
    val afterBoot = if (silent) R.string.settings_boot_silent_wired else R.string.settings_boot_wired
    val silentNote = when {
        !enabled -> stringResource(R.string.settings_boot_silent_needs_boot)
        !silent -> null
        !vpnGranted -> stringResource(R.string.settings_boot_silent_needs_vpn)
        !notifications -> stringResource(R.string.settings_boot_silent_needs_notifications)
        else -> null
    }

    SettingsGroup(stringResource(R.string.settings_boot_title)) {
        SwitchRow(
            title = stringResource(R.string.settings_boot),
            summary = stringResource(R.string.settings_boot_summary),
            checked = enabled,
            description = stringResource(R.string.settings_boot_hint),
            note = if (enabled) stringResource(afterBoot) else null,
            noteWarn = false,
        ) {
            BootStart.setEnabled(context, it)
            // 以系统里的实际状态为准（切换失败时开关弹回去）。
            enabled = BootStart.isEnabled(context)
        }
        // 开机静默连接还没在车上验证过，暂时不显示（见 BootStart.SILENT_AVAILABLE）。
        if (BootStart.SILENT_AVAILABLE) SwitchRow(
            title = stringResource(R.string.settings_boot_silent),
            summary = stringResource(R.string.settings_boot_silent_summary),
            checked = silent,
            description = stringResource(R.string.settings_boot_silent_hint),
            note = silentNote,
            onNoteClick = if (enabled && silent && !notifications) {
                { openFirstAvailable(listOf(notificationSettingsIntent(context), BootStart.appDetailsIntent(context))) }
            } else {
                null
            },
            enabled = enabled,
        ) {
            BootStart.setSilent(context, it)
            silent = it
            if (it && !notifications) {
                try {
                    notificationPermission.launch(POST_NOTIFICATIONS)
                } catch (e: ActivityNotFoundException) {
                    // 系统没有权限申请页：这一行的提示会让车主去系统设置里开。
                }
            }
        }
        if (!enabled) return@SettingsGroup

        // 悬浮窗权限
        when {
            !BootStartPolicy.overlayRequired(Build.VERSION.SDK_INT) -> GroupRow {
                RowDescription(stringResource(R.string.settings_boot_overlay_not_needed, Build.VERSION.RELEASE))
            }
            overlay -> GroupRow { RowDescription(stringResource(R.string.settings_boot_overlay_granted)) }
            else -> GroupRow(
                Modifier.clickable(role = Role.Button) {
                    openFirstAvailable(listOf(BootStart.overlaySettingsIntent(context), BootStart.appDetailsIntent(context)))
                },
            ) {
                RowNote(stringResource(if (silent) R.string.settings_boot_overlay_missing_silent else R.string.settings_boot_overlay_missing))
            }
        }
        GroupRow(spacing = 8.dp) {
            RowHeader(stringResource(R.string.settings_boot_autostart_title), stringResource(R.string.settings_boot_autostart_note))
            ActionButton(
                stringResource(R.string.settings_boot_open_app_settings),
                onClick = { openFirstAvailable(listOf(BootStart.appDetailsIntent(context))) },
            )
        }
        // 上次开机的结果
        val seen = BootStartPolicy.bootSeenSinceInstall(record, installStamp = installedAt)
        if (record != null || !seen) {
            GroupRow(spacing = 4.dp) {
                if (record != null) RowDescription(lastBootText(record), color = Palette.Text)
                if (!seen) RowDescription(stringResource(R.string.settings_boot_not_seen))
            }
        }
    }
}

@Composable
private fun lastBootText(record: BootRecord): String {
    val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(record.atMillis))
    val kind = if (BootStartPolicy.isFreshBoot(record.sinceBootMillis)) {
        stringResource(R.string.settings_boot_fresh)
    } else {
        stringResource(R.string.settings_boot_resent, record.sinceBootMillis / 60_000)
    }
    val outcome = stringResource(
        when (record.outcome) {
            BootOutcome.PENDING -> R.string.settings_boot_outcome_pending
            BootOutcome.OPENED -> R.string.settings_boot_outcome_opened
            BootOutcome.COVERED -> R.string.settings_boot_outcome_covered
            BootOutcome.BLOCKED_NO_OVERLAY -> R.string.settings_boot_outcome_no_overlay
            BootOutcome.NOT_SHOWN -> R.string.settings_boot_outcome_not_shown
            BootOutcome.FAILED -> R.string.settings_boot_outcome_failed
            BootOutcome.SILENT_WIRED -> R.string.settings_boot_outcome_silent_wired
        },
    )
    return stringResource(R.string.settings_boot_last, time, kind, outcome)
}

/** 能显示通知：安卓 13 以前不用申请。 */
private fun notificationsGranted(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

/**
 * 本应用的通知设置页（安卓 8.0 起有；车机没有这一页时退到应用详情页）。只在安卓 13 起缺通知权限时用到；
 * 动作名、参数名直接写字符串：常量只在新版本 SDK 里有，值本身只是字符串。
 */
private fun notificationSettingsIntent(context: Context): Intent =
    Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", context.packageName)

/** 直接写权限名：常量只在新版本 SDK 里有，值本身只是字符串。 */
private const val POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"

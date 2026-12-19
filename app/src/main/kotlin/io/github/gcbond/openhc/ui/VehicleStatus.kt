package io.github.gcbond.openhc.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.gcbond.openhc.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal enum class RadioState(val label: Int) {
    ABSENT(R.string.radio_absent),
    UNKNOWN(R.string.radio_unknown),
    OFF(R.string.radio_off),
    ON(R.string.radio_on),
    CONNECTED(R.string.radio_connected),
}

internal data class VehicleStatus(
    val bluetooth: RadioState,
    val wifi: RadioState,
    val date: String,
    val time: String,
)

/** 只读适配器开关，受车机权限限制时显示未知，不因顶栏主动请求附近设备权限。 */
@SuppressLint("MissingPermission")
private fun bluetooth(context: Context): RadioState {
    val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return RadioState.ABSENT
    return if (adapter.isEnabled) RadioState.ON else RadioState.OFF
}

@Suppress("DEPRECATION")
private fun wifi(context: Context): RadioState {
    if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI)) return RadioState.ABSENT
    val manager = context.applicationContext.getSystemService(WifiManager::class.java) ?: return RadioState.ABSENT
    if (!manager.isWifiEnabled) return RadioState.OFF
    val network = context.getSystemService(ConnectivityManager::class.java) ?: return RadioState.ON
    // HiCar 的 VPN 可能是默认网络，不能用默认网络的类型判断 Wi-Fi 是否已连接。
    return if (network.allNetworks.any {
            network.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
    ) RadioState.CONNECTED else RadioState.ON
}

private fun readStatus(context: Context): VehicleStatus {
    val now = Date()
    return VehicleStatus(
        bluetooth = try { bluetooth(context) } catch (_: RuntimeException) { RadioState.UNKNOWN },
        wifi = try { wifi(context) } catch (_: RuntimeException) { RadioState.UNKNOWN },
        date = SimpleDateFormat("yyyy年M月d日　EEEE", Locale.CHINA).format(now),
        time = SimpleDateFormat("HH:mm", Locale.CHINA).format(now),
    )
}

/** 顶栏与关于本机共用一份状态。用系统分钟广播校时，退到后台或进入投屏后停止监听。 */
@Composable
internal fun rememberVehicleStatus(): VehicleStatus {
    val context = LocalContext.current
    var status by remember(context) { mutableStateOf(readStatus(context)) }
    LifecycleResumeEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                status = readStatus(context)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION)
        }
        status = readStatus(context)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onPauseOrDispose { context.unregisterReceiver(receiver) }
    }
    return status
}

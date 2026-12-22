package com.dmusic.app.core.network

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dmusic.app.MainActivity
import com.dmusic.app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong

data class NetworkStatus(
    val isOnline: Boolean = true,
    val isMetered: Boolean = false,
    val isWifi: Boolean = true,
    val networkGeneration: Long = 0L,
    val lastLostAtMs: Long = 0L,
    val lastRestoredAtMs: Long = 0L,
)

/**
 * Real-time Android ConnectivityManager monitor:
 * - Tracks online/offline transitions AND network handoffs (Wi-Fi <-> 4G/5G / cell tower IP change)
 * - Triggers OkHttp pool eviction & PlayerController instant stream recovery on handoff/reconnect
 * - Posts a clean, quiet Android system notification when internet disconnects and auto-dismisses it
 *   the moment connectivity returns.
 */
class NetworkMonitor(private val context: Context) {
    private val appCtx = context.applicationContext
    private val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val generation = AtomicLong(0L)
    private val listeners = CopyOnWriteArrayList<(prev: NetworkStatus, cur: NetworkStatus) -> Unit>()
    @Volatile private var activeNetworkHandle: Long = -1L

    private val _status = MutableStateFlow(readCurrentStatus())
    val status: StateFlow<NetworkStatus> = _status.asStateFlow()

    val isOnline: Boolean
        get() = _status.value.isOnline

    val isMetered: Boolean
        get() = _status.value.isMetered

    fun registerListener(cb: (prev: NetworkStatus, cur: NetworkStatus) -> Unit) {
        listeners.add(cb)
    }

    private fun readCurrentStatus(): NetworkStatus {
        val mgr = cm ?: return NetworkStatus(isOnline = true)
        val active = mgr.activeNetwork ?: return NetworkStatus(isOnline = false, isMetered = false, isWifi = false, lastLostAtMs = System.currentTimeMillis())
        val caps = mgr.getNetworkCapabilities(active)
        val online = caps != null &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) || Build.VERSION.SDK_INT < Build.VERSION_CODES.M)
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val metered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true
        activeNetworkHandle = active.networkHandle
        return NetworkStatus(isOnline = online, isMetered = metered, isWifi = isWifi, networkGeneration = generation.get())
    }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val handleChanged = activeNetworkHandle != -1L && activeNetworkHandle != network.networkHandle
            activeNetworkHandle = network.networkHandle
            val caps = cm?.getNetworkCapabilities(network)
            val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
            val online = if (caps == null) _status.value.isOnline else (hasInternet && validated)
            val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            val metered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true
            updateState(online = online, metered = metered, isWifi = isWifi, bumpGen = handleChanged || (online && !_status.value.isOnline))
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            val handleChanged = activeNetworkHandle != -1L && activeNetworkHandle != network.networkHandle
            if (network == cm?.activeNetwork || activeNetworkHandle == -1L || activeNetworkHandle == network.networkHandle) {
                activeNetworkHandle = network.networkHandle
                val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                val online = hasInternet && validated
                val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                val metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                updateState(
                    online = online,
                    metered = metered,
                    isWifi = isWifi,
                    bumpGen = handleChanged || (online && !_status.value.isOnline),
                )
            }
        }

        override fun onLost(network: Network) {
            val currentActive = cm?.activeNetwork
            if (currentActive != null && currentActive != network) {
                // Already failed over to another active network (e.g. Wi-Fi -> 5G): avoid double-bumping if onAvailable already switched!
                val alreadySwitched = activeNetworkHandle == currentActive.networkHandle
                activeNetworkHandle = currentActive.networkHandle
                val caps = cm.getNetworkCapabilities(currentActive)
                val online = caps != null &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                val metered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true
                updateState(online = online, metered = metered, isWifi = isWifi, bumpGen = !alreadySwitched)
            } else {
                activeNetworkHandle = -1L
                updateState(online = false, metered = _status.value.isMetered, isWifi = false, bumpGen = false)
            }
        }

        override fun onUnavailable() {
            activeNetworkHandle = -1L
            updateState(online = false, metered = _status.value.isMetered, isWifi = false, bumpGen = false)
        }
    }

    init {
        runCatching {
            cm?.registerDefaultNetworkCallback(callback)
        }.onFailure { err ->
            runCatching { Log.w(TAG, "registerDefaultNetworkCallback failed: ${err.message}") }
        }
    }

    private fun updateState(online: Boolean, metered: Boolean, isWifi: Boolean, bumpGen: Boolean) {
        val prev = _status.value
        val nextGen = if (bumpGen) generation.incrementAndGet() else prev.networkGeneration
        val now = System.currentTimeMillis()
        val next = NetworkStatus(
            isOnline = online,
            isMetered = metered,
            isWifi = isWifi,
            networkGeneration = nextGen,
            lastLostAtMs = if (!online && prev.isOnline) now else prev.lastLostAtMs,
            lastRestoredAtMs = if (online && !prev.isOnline) now else prev.lastRestoredAtMs,
        )
        if (prev.isOnline == next.isOnline &&
            prev.isMetered == next.isMetered &&
            prev.isWifi == next.isWifi &&
            prev.networkGeneration == next.networkGeneration
        ) {
            return
        }
        _status.value = next
        runCatching {
            Log.i(TAG, "Network changed: online=${prev.isOnline}->${next.isOnline}, gen=${next.networkGeneration}, wifi=${next.isWifi}, metered=${next.isMetered}")
        }
        listeners.forEach { cb -> runCatching { cb(prev, next) } }
    }

    fun showOfflineSystemNotification(isRecoveringPlayback: Boolean, trackTitle: String? = null) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        ensureChannel()
        val openIntent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            appCtx,
            701,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = when {
            isRecoveringPlayback && !trackTitle.isNullOrBlank() ->
                "Menunggu koneksi untuk melanjutkan \"$trackTitle\" otomatis..."
            isRecoveringPlayback ->
                "Menunggu koneksi kembali — musik akan otomatis dilanjutkan."
            else ->
                "Tidak tersambung internet. Lagu offline tetap dapat diputar."
        }
        val notif = NotificationCompat.Builder(appCtx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Tidak ada koneksi internet")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOnlyAlertOnce(true)
            .setOngoing(isRecoveringPlayback)
            .setAutoCancel(!isRecoveringPlayback)
            .setContentIntent(pi)
            .build()
        runCatching {
            NotificationManagerCompat.from(appCtx).notify(OFFLINE_NOTIF_ID, notif)
        }
    }

    fun dismissOfflineSystemNotification() {
        runCatching {
            NotificationManagerCompat.from(appCtx).cancel(OFFLINE_NOTIF_ID)
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Status Koneksi Internet",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Memberi tahu saat koneksi internet terputus dan pemutaran menunggu sambungan kembali"
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        nm.createNotificationChannel(ch)
    }

    companion object {
        private const val TAG = "DMusicNetMon"
        private const val CHANNEL_ID = "dmusic_network_status"
        private const val OFFLINE_NOTIF_ID = 4092
    }
}

package com.margelo.nitro.munimwifi

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import androidx.core.content.ContextCompat
import com.margelo.nitro.NitroModules

/** Pieces shared by the Wi-Fi Aware and Wi-Fi Direct modules. */
internal object WifiSupport {
  val context: Context
    get() = NitroModules.applicationContext
      ?: throw IllegalStateException("munim-wifi: React Native application context is unavailable")

  /** Peer-to-peer callbacks arrive here; both modules keep their state on this thread. */
  val handler: Handler by lazy {
    Handler(HandlerThread("munim-wifi-p2p").apply { start() }.looper)
  }

  /**
   * Whether the app may discover and connect to nearby devices: Nearby Wi-Fi
   * Devices on Android 13+, precise location below.
   */
  fun hasNearbyAccess(context: Context): Boolean {
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      Manifest.permission.NEARBY_WIFI_DEVICES
    } else {
      Manifest.permission.ACCESS_FINE_LOCATION
    }
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
  }

  /** Major and minor SDK version as Build.VERSION.SDK_INT_FULL encodes it (37.2 = 3700002). */
  fun isAtLeast(fullVersion: Int): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && Build.VERSION.SDK_INT_FULL >= fullVersion

  fun success(id: String? = null): WifiOperationOutcome =
    WifiOperationOutcome(WifiOperationStatus.SUCCESS, id, null)

  fun failure(
    message: String,
    status: WifiOperationStatus = WifiOperationStatus.FAILED,
  ): WifiOperationOutcome = WifiOperationOutcome(status, null, "munim-wifi: $message")

  fun unsupported(message: String): WifiOperationOutcome = failure(message, WifiOperationStatus.UNSUPPORTED)

  const val PERMISSION_MESSAGE =
    "the Nearby Wi-Fi Devices permission (Android 13+) or precise location (Android 12 and below) is required; " +
      "call requestWifiPermission() first"

  fun permissionDenied(error: SecurityException? = null): WifiOperationOutcome = failure(
    PERMISSION_MESSAGE + (error?.message?.let { " ($it)" } ?: ""),
    WifiOperationStatus.PERMISSIONDENIED,
  )

  /** Build.VERSION_CODES_FULL for Android 16 QPR2. */
  const val API_36_1 = 3_600_001
  /** Build.VERSION_CODES_FULL for Android 17 QPR2. */
  const val API_37_2 = 3_700_002
}

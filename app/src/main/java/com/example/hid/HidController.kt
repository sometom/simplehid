package com.example.hid

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class DeviceType {
  COMPUTER,
  PHONE,
  MEDIA,
  GENERIC,
}

data class PairedHostDevice(
  val name: String,
  val address: String,
  val deviceType: DeviceType,
  val isLastUsed: Boolean,
  val bluetoothDevice: BluetoothDevice? = null,
)

sealed interface HidConnectionState {
  data object Disconnected : HidConnectionState

  data class Connecting(val deviceName: String, val address: String) : HidConnectionState

  data class Connected(val deviceName: String, val address: String) : HidConnectionState
}

sealed interface HidNotice {
  data class TimedOut(val deviceName: String) : HidNotice

  data class Failed(val deviceName: String) : HidNotice

  data object BluetoothDisabled : HidNotice
}

/**
 * Pure sorting helper for paired host devices so last-used device is always first,
 * followed by remaining devices sorted alphabetically by display name.
 */
internal fun sortPairedDevices(
  devices: List<PairedHostDevice>,
  lastUsedAddress: String?,
): List<PairedHostDevice> {
  return devices
    .map { it.copy(isLastUsed = lastUsedAddress != null && it.address == lastUsedAddress) }
    .sortedWith(
      compareByDescending<PairedHostDevice> { it.isLastUsed }
        .thenBy { it.name.lowercase() }
        .thenBy { it.address }
    )
}

@SuppressLint("MissingPermission")
class HidController private constructor(private val appContext: Context) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val hidExecutor = Executors.newSingleThreadExecutor()
  private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val bluetoothManager: BluetoothManager? =
    appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
  private val bluetoothAdapter: BluetoothAdapter?
    get() = bluetoothManager?.adapter

  private var hidDevice: BluetoothHidDevice? = null
  private var connectedDevice: BluetoothDevice? = null
  private var connectingTarget: BluetoothDevice? = null
  private var queuedDevice: BluetoothDevice? = null
  private var connectTimeoutJob: Job? = null
  private var proxyRequested = false
  private var isRegistered = false
  private var userCancelledConnect = false

  @Volatile private var currentButtons = 0
  @Volatile private var currentConsumerMask = 0

  private val _connectionState = MutableStateFlow<HidConnectionState>(HidConnectionState.Disconnected)
  val connectionState: StateFlow<HidConnectionState> = _connectionState.asStateFlow()

  private val _pairedDevices = MutableStateFlow<List<PairedHostDevice>>(emptyList())
  val pairedDevices: StateFlow<List<PairedHostDevice>> = _pairedDevices.asStateFlow()

  private val _isHidReady = MutableStateFlow(false)
  val isHidReady: StateFlow<Boolean> = _isHidReady.asStateFlow()

  private val _isBluetoothOn = MutableStateFlow(checkBluetoothEnabled())
  val isBluetoothOn: StateFlow<Boolean> = _isBluetoothOn.asStateFlow()

  private val _notices = MutableSharedFlow<HidNotice>(extraBufferCapacity = 4)
  val notices: SharedFlow<HidNotice> = _notices.asSharedFlow()

  private val bluetoothStateReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
          val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
          val enabled = state == BluetoothAdapter.STATE_ON
          _isBluetoothOn.value = enabled
          if (state == BluetoothAdapter.STATE_TURNING_OFF || state == BluetoothAdapter.STATE_OFF) {
            handleBluetoothTurnedOff()
          } else if (enabled) {
            refreshPairedDevices()
            ensureReadiness()
          }
        } else if (intent?.action == BluetoothDevice.ACTION_BOND_STATE_CHANGED) {
          refreshPairedDevices()
        }
      }
    }

  init {
    val filter =
      IntentFilter().apply {
        addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
      }
    ContextCompat.registerReceiver(
      appContext,
      bluetoothStateReceiver,
      filter,
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
  }

  fun checkBluetoothEnabled(): Boolean {
    val adapter = bluetoothAdapter ?: return false
    return try {
      adapter.isEnabled
    } catch (_: SecurityException) {
      false
    }
  }

  fun isHidSupported(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && bluetoothAdapter != null

  fun hasConnectPermission(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED

  fun refreshPairedDevices() {
    val adapter = bluetoothAdapter
    if (adapter == null || !checkBluetoothEnabled() || !hasConnectPermission()) {
      _pairedDevices.value = emptyList()
      return
    }
    val lastUsed = prefs.getString(KEY_LAST_USED_ADDRESS, null)
    val bonded =
      try {
        adapter.bondedDevices.orEmpty()
      } catch (_: SecurityException) {
        emptySet()
      }

    val mapped =
      bonded.map { device ->
        val safeName =
          try {
            device.name?.takeIf { it.isNotBlank() } ?: device.address
          } catch (_: SecurityException) {
            device.address
          }
        PairedHostDevice(
          name = safeName,
          address = device.address,
          deviceType = classifyDevice(device),
          isLastUsed = device.address == lastUsed,
          bluetoothDevice = device,
        )
      }
    _pairedDevices.value = sortPairedDevices(mapped, lastUsed)
  }

  fun ensureReadiness() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    val adapter = bluetoothAdapter ?: return
    if (!checkBluetoothEnabled() || !hasConnectPermission()) return

    val currentProxy = hidDevice
    if (currentProxy != null) {
      if (!isRegistered) {
        registerHidApp(currentProxy)
      }
      return
    }

    if (proxyRequested) return
    proxyRequested = true
    try {
      val accepted =
        adapter.getProfileProxy(appContext, profileListener, BluetoothProfile.HID_DEVICE)
      if (!accepted) {
        proxyRequested = false
      }
    } catch (_: SecurityException) {
      proxyRequested = false
    }
  }

  fun pauseReadiness() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    connectTimeoutJob?.cancel()
    connectTimeoutJob = null
    queuedDevice = null
    connectingTarget = null
    currentButtons = 0
    currentConsumerMask = 0

    val proxy = hidDevice
    if (proxy != null) {
      try {
        if (isRegistered) {
          proxy.unregisterApp()
        }
      } catch (_: Exception) {
      }
      try {
        bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, proxy)
      } catch (_: Exception) {
      }
    }
    hidDevice = null
    connectedDevice = null
    isRegistered = false
    proxyRequested = false
    _isHidReady.value = false
    _connectionState.value = HidConnectionState.Disconnected
    HidForegroundService.stop(appContext)
  }

  fun connect(host: PairedHostDevice) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    val device = host.bluetoothDevice ?: return
    if (!checkBluetoothEnabled() || !hasConnectPermission()) return

    userCancelledConnect = false
    connectTimeoutJob?.cancel()
    connectingTarget = device
    _connectionState.value = HidConnectionState.Connecting(host.name, host.address)

    connectTimeoutJob =
      scope.launch {
        delay(CONNECT_TIMEOUT_MS)
        if (_connectionState.value is HidConnectionState.Connecting) {
          cancelConnectInternal(emitTimeout = true, timedOutName = host.name)
        }
      }

    val proxy = hidDevice
    if (proxy != null && isRegistered) {
      initiateConnect(proxy, device, host.name)
    } else {
      queuedDevice = device
      ensureReadiness()
    }
  }

  fun cancelConnect() {
    if (_connectionState.value !is HidConnectionState.Connecting) return
    userCancelledConnect = true
    cancelConnectInternal(emitTimeout = false, timedOutName = "")
  }

  fun disconnect() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    connectTimeoutJob?.cancel()
    connectTimeoutJob = null
    queuedDevice = null
    userCancelledConnect = true

    releaseAllInputs()

    val target = connectedDevice ?: connectingTarget
    val proxy = hidDevice
    if (target != null && proxy != null && hasConnectPermission()) {
      try {
        proxy.disconnect(target)
      } catch (_: Exception) {
      }
    }
    connectedDevice = null
    connectingTarget = null
    _connectionState.value = HidConnectionState.Disconnected
    HidForegroundService.stop(appContext)
  }

  fun onAppClosing() {
    if (_connectionState.value !is HidConnectionState.Disconnected) {
      disconnect()
    }
    pauseReadiness()
  }

  fun isConnected(): Boolean = _connectionState.value is HidConnectionState.Connected

  // --- Mouse & Media HID Report Actions ---

  fun sendMouseMove(dx: Int, dy: Int) {
    if (dx == 0 && dy == 0) return
    sendMouseReport(buttons = currentButtons, dx = dx, dy = dy, wheelV = 0, wheelH = 0)
  }

  fun sendScroll(wheelV: Int, wheelH: Int) {
    if (wheelV == 0 && wheelH == 0) return
    sendMouseReport(buttons = currentButtons, dx = 0, dy = 0, wheelV = wheelV, wheelH = wheelH)
  }

  fun setLeftButton(down: Boolean) {
    val updated =
      if (down) currentButtons or HidDescriptors.BUTTON_LEFT
      else currentButtons and HidDescriptors.BUTTON_LEFT.inv()
    if (updated != currentButtons) {
      currentButtons = updated
      sendMouseReport(buttons = currentButtons, dx = 0, dy = 0, wheelV = 0, wheelH = 0)
    }
  }

  fun setRightButton(down: Boolean) {
    val updated =
      if (down) currentButtons or HidDescriptors.BUTTON_RIGHT
      else currentButtons and HidDescriptors.BUTTON_RIGHT.inv()
    if (updated != currentButtons) {
      currentButtons = updated
      sendMouseReport(buttons = currentButtons, dx = 0, dy = 0, wheelV = 0, wheelH = 0)
    }
  }

  fun clickLeft() {
    scope.launch {
      setLeftButton(true)
      delay(CLICK_HOLD_MS)
      setLeftButton(false)
    }
  }

  fun clickRight() {
    scope.launch {
      setRightButton(true)
      delay(CLICK_HOLD_MS)
      setRightButton(false)
    }
  }

  fun sendPlayPause() {
    scope.launch {
      sendConsumerMask(HidDescriptors.CONSUMER_PLAY_PAUSE)
      delay(MEDIA_HOLD_MS)
      sendConsumerMask(0)
    }
  }

  fun setVolumeUp(down: Boolean) {
    val updated =
      if (down) currentConsumerMask or HidDescriptors.CONSUMER_VOLUME_UP
      else currentConsumerMask and HidDescriptors.CONSUMER_VOLUME_UP.inv()
    if (updated != currentConsumerMask) {
      currentConsumerMask = updated
      sendConsumerMask(currentConsumerMask)
    }
  }

  fun setVolumeDown(down: Boolean) {
    val updated =
      if (down) currentConsumerMask or HidDescriptors.CONSUMER_VOLUME_DOWN
      else currentConsumerMask and HidDescriptors.CONSUMER_VOLUME_DOWN.inv()
    if (updated != currentConsumerMask) {
      currentConsumerMask = updated
      sendConsumerMask(currentConsumerMask)
    }
  }

  fun releaseAllInputs() {
    if (currentButtons != 0) {
      currentButtons = 0
      sendMouseReport(0, 0, 0, 0, 0)
    }
    if (currentConsumerMask != 0) {
      currentConsumerMask = 0
      sendConsumerMask(0)
    }
  }

  private fun sendMouseReport(buttons: Int, dx: Int, dy: Int, wheelV: Int, wheelH: Int) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    val host = connectedDevice ?: return
    val proxy = hidDevice ?: return
    if (!hasConnectPermission()) return
    val payload = HidDescriptors.mouseReport(buttons, dx, dy, wheelV, wheelH)
    try {
      proxy.sendReport(host, HidDescriptors.REPORT_ID_MOUSE, payload)
    } catch (_: Exception) {
    }
  }

  private fun sendConsumerMask(mask: Int) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    val host = connectedDevice ?: return
    val proxy = hidDevice ?: return
    if (!hasConnectPermission()) return
    val payload = HidDescriptors.consumerReport(mask)
    try {
      proxy.sendReport(host, HidDescriptors.REPORT_ID_CONSUMER, payload)
    } catch (_: Exception) {
    }
  }

  @RequiresApi(Build.VERSION_CODES.P)
  private fun initiateConnect(proxy: BluetoothHidDevice, device: BluetoothDevice, name: String) {
    val started =
      try {
        proxy.connect(device)
      } catch (_: SecurityException) {
        false
      }
    if (!started) {
      connectTimeoutJob?.cancel()
      connectTimeoutJob = null
      connectingTarget = null
      _connectionState.value = HidConnectionState.Disconnected
      _notices.tryEmit(HidNotice.Failed(name))
    }
  }

  private fun cancelConnectInternal(emitTimeout: Boolean, timedOutName: String) {
    connectTimeoutJob?.cancel()
    connectTimeoutJob = null
    queuedDevice = null
    val target = connectingTarget
    connectingTarget = null

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && target != null && hasConnectPermission()) {
      try {
        hidDevice?.disconnect(target)
      } catch (_: Exception) {
      }
    }
    _connectionState.value = HidConnectionState.Disconnected
    if (emitTimeout && timedOutName.isNotBlank()) {
      _notices.tryEmit(HidNotice.TimedOut(timedOutName))
    }
  }

  private fun handleBluetoothTurnedOff() {
    connectTimeoutJob?.cancel()
    connectTimeoutJob = null
    queuedDevice = null
    connectingTarget = null
    connectedDevice = null
    hidDevice = null
    isRegistered = false
    proxyRequested = false
    currentButtons = 0
    currentConsumerMask = 0
    _isHidReady.value = false
    _pairedDevices.value = emptyList()
    _connectionState.value = HidConnectionState.Disconnected
    HidForegroundService.stop(appContext)
    _notices.tryEmit(HidNotice.BluetoothDisabled)
  }

  private fun safeDeviceName(device: BluetoothDevice): String =
    try {
      device.name?.takeIf { it.isNotBlank() } ?: device.address
    } catch (_: SecurityException) {
      device.address
    }

  private fun classifyDevice(device: BluetoothDevice): DeviceType {
    val major =
      try {
        device.bluetoothClass?.majorDeviceClass
      } catch (_: SecurityException) {
        null
      }
    return when (major) {
      BluetoothClass.Device.Major.COMPUTER -> DeviceType.COMPUTER
      BluetoothClass.Device.Major.PHONE -> DeviceType.PHONE
      BluetoothClass.Device.Major.AUDIO_VIDEO -> DeviceType.MEDIA
      else -> DeviceType.GENERIC
    }
  }

  @RequiresApi(Build.VERSION_CODES.P)
  private fun registerHidApp(proxy: BluetoothHidDevice) {
    if (!hasConnectPermission()) return
    val sdp =
      BluetoothHidDeviceAppSdpSettings(
        "SimpleHID",
        "Wireless Mouse & Media Remote",
        "SimpleHID",
        BluetoothHidDevice.SUBCLASS1_MOUSE,
        HidDescriptors.COMPOSITE_DESCRIPTOR,
      )
    try {
      proxy.registerApp(sdp, null, null, hidExecutor, hidCallback)
    } catch (_: SecurityException) {
    }
  }

  @get:RequiresApi(Build.VERSION_CODES.P)
  private val profileListener by lazy {
    object : BluetoothProfile.ServiceListener {
      override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
        if (profile != BluetoothProfile.HID_DEVICE) return
        val hidProxy = proxy as? BluetoothHidDevice ?: return
        hidDevice = hidProxy
        registerHidApp(hidProxy)
      }

      override fun onServiceDisconnected(profile: Int) {
        if (profile != BluetoothProfile.HID_DEVICE) return
        hidDevice = null
        connectedDevice = null
        isRegistered = false
        proxyRequested = false
        _isHidReady.value = false
        _connectionState.value = HidConnectionState.Disconnected
        HidForegroundService.stop(appContext)
      }
    }
  }

  @get:RequiresApi(Build.VERSION_CODES.P)
  private val hidCallback by lazy {
    object : BluetoothHidDevice.Callback() {
      override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
        scope.launch {
          isRegistered = registered
          _isHidReady.value = registered
          if (registered) {
            val pending = queuedDevice
            queuedDevice = null
            if (pending != null) {
              hidDevice?.let { proxy ->
                initiateConnect(proxy, pending, safeDeviceName(pending))
              }
            } else if (pluggedDevice != null) {
              // If the system already holds an active HID connection on register
              val state =
                try {
                  hidDevice?.getConnectionState(pluggedDevice)
                } catch (_: SecurityException) {
                  null
                }
              if (state == BluetoothProfile.STATE_CONNECTED) {
                onHostConnected(pluggedDevice)
              }
            }
          } else {
            onHostDisconnected(pluggedDevice)
          }
        }
      }

      override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
        scope.launch {
          when (state) {
            BluetoothProfile.STATE_CONNECTED -> onHostConnected(device)
            BluetoothProfile.STATE_CONNECTING -> {
              if (_connectionState.value !is HidConnectionState.Connected) {
                _connectionState.value =
                  HidConnectionState.Connecting(safeDeviceName(device), device.address)
              }
            }
            BluetoothProfile.STATE_DISCONNECTED -> onHostDisconnected(device)
          }
        }
      }

      override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
        if (!hasConnectPermission()) return
        val reply =
          when (id.toInt()) {
            HidDescriptors.REPORT_ID_MOUSE -> HidDescriptors.emptyMouseReport()
            HidDescriptors.REPORT_ID_CONSUMER -> HidDescriptors.consumerReport(0)
            else -> byteArrayOf(0)
          }
        try {
          hidDevice?.replyReport(device, type, id, reply)
        } catch (_: Exception) {
        }
      }

      override fun onVirtualCableUnplug(device: BluetoothDevice) {
        scope.launch { onHostDisconnected(device) }
      }
    }
  }

  private fun onHostConnected(device: BluetoothDevice) {
    connectTimeoutJob?.cancel()
    connectTimeoutJob = null
    queuedDevice = null
    connectingTarget = null
    userCancelledConnect = false
    connectedDevice = device
    currentButtons = 0
    currentConsumerMask = 0

    val name = safeDeviceName(device)
    prefs.edit().putString(KEY_LAST_USED_ADDRESS, device.address).apply()
    refreshPairedDevices()
    _connectionState.value = HidConnectionState.Connected(name, device.address)
    HidForegroundService.start(appContext, name)
  }

  private fun onHostDisconnected(device: BluetoothDevice?) {
    val wasConnecting = _connectionState.value as? HidConnectionState.Connecting
    val matchesActive =
      device == null ||
        connectedDevice?.address == device.address ||
        connectingTarget?.address == device.address

    if (!matchesActive && _connectionState.value is HidConnectionState.Connected) return

    connectTimeoutJob?.cancel()
    connectTimeoutJob = null
    connectedDevice = null
    connectingTarget = null
    currentButtons = 0
    currentConsumerMask = 0
    _connectionState.value = HidConnectionState.Disconnected
    HidForegroundService.stop(appContext)

    if (wasConnecting != null && !userCancelledConnect) {
      _notices.tryEmit(HidNotice.Failed(wasConnecting.deviceName))
    }
    userCancelledConnect = false
  }

  companion object {
    private const val PREFS_NAME = "simple_hid_prefs"
    private const val KEY_LAST_USED_ADDRESS = "last_used_address"
    private const val CONNECT_TIMEOUT_MS = 12_000L
    private const val CLICK_HOLD_MS = 28L
    private const val MEDIA_HOLD_MS = 45L

    @Volatile private var instance: HidController? = null

    fun getInstance(context: Context): HidController {
      return instance
        ?: synchronized(this) {
          instance ?: HidController(context.applicationContext).also { instance = it }
        }
    }
  }
}

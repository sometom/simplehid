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
import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors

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

  interface Listener {
    fun onStateChanged()

    fun onNotice(notice: HidNotice)
  }

  private val mainHandler = Handler(Looper.getMainLooper())
  private val hidExecutor = Executors.newSingleThreadExecutor()
  private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
  private val listeners = CopyOnWriteArraySet<Listener>()

  private val bluetoothManager: BluetoothManager? =
    appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
  private val bluetoothAdapter: BluetoothAdapter?
    get() = bluetoothManager?.adapter

  private var hidDevice: BluetoothHidDevice? = null
  private var connectedDevice: BluetoothDevice? = null
  private var connectingTarget: BluetoothDevice? = null
  private var queuedDevice: BluetoothDevice? = null
  private var connectTimeoutRunnable: Runnable? = null
  private var proxyRequested = false
  private var isRegistered = false
  private var userCancelledConnect = false

  @Volatile private var currentButtons = 0
  @Volatile private var currentConsumerMask = 0

  @Volatile
  var connectionState: HidConnectionState = HidConnectionState.Disconnected
    private set

  @Volatile
  var pairedDevices: List<PairedHostDevice> = emptyList()
    private set

  @Volatile
  var isHidReady: Boolean = false
    private set

  @Volatile
  var isBluetoothOn: Boolean = checkBluetoothEnabled()
    private set

  private val bluetoothStateReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == BluetoothAdapter.ACTION_STATE_CHANGED) {
          val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
          val enabled = state == BluetoothAdapter.STATE_ON
          isBluetoothOn = enabled
          if (state == BluetoothAdapter.STATE_TURNING_OFF || state == BluetoothAdapter.STATE_OFF) {
            handleBluetoothTurnedOff()
          } else if (enabled) {
            refreshPairedDevices()
            ensureReadiness()
            notifyStateChanged()
          }
        } else if (action == BluetoothDevice.ACTION_BOND_STATE_CHANGED) {
          refreshPairedDevices()
          notifyStateChanged()
        }
      }
    }

  init {
    val filter =
      IntentFilter().apply {
        addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
      }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      appContext.registerReceiver(bluetoothStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
    } else {
      appContext.registerReceiver(bluetoothStateReceiver, filter)
    }
  }

  fun addListener(listener: Listener) {
    listeners.add(listener)
  }

  fun removeListener(listener: Listener) {
    listeners.remove(listener)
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
      appContext.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED

  fun refreshPairedDevices() {
    val adapter = bluetoothAdapter
    if (adapter == null || !checkBluetoothEnabled() || !hasConnectPermission()) {
      pairedDevices = emptyList()
      notifyStateChanged()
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
    pairedDevices = sortPairedDevices(mapped, lastUsed)
    notifyStateChanged()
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
    clearTimeout()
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
    isHidReady = false
    connectionState = HidConnectionState.Disconnected
    HidForegroundService.stop(appContext)
    notifyStateChanged()
  }

  fun connect(host: PairedHostDevice) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    val device = host.bluetoothDevice ?: return
    if (!checkBluetoothEnabled() || !hasConnectPermission()) return

    userCancelledConnect = false
    clearTimeout()
    connectingTarget = device
    connectionState = HidConnectionState.Connecting(host.name, host.address)
    notifyStateChanged()

    val timeoutTask = Runnable {
      if (connectionState is HidConnectionState.Connecting) {
        cancelConnectInternal(emitTimeout = true, timedOutName = host.name)
      }
    }
    connectTimeoutRunnable = timeoutTask
    mainHandler.postDelayed(timeoutTask, CONNECT_TIMEOUT_MS)

    val proxy = hidDevice
    if (proxy != null && isRegistered) {
      initiateConnect(proxy, device, host.name)
    } else {
      queuedDevice = device
      ensureReadiness()
    }
  }

  fun cancelConnect() {
    if (connectionState !is HidConnectionState.Connecting) return
    userCancelledConnect = true
    cancelConnectInternal(emitTimeout = false, timedOutName = "")
  }

  fun disconnect() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    clearTimeout()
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
    connectionState = HidConnectionState.Disconnected
    HidForegroundService.stop(appContext)
    notifyStateChanged()
  }

  fun onAppClosing() {
    if (connectionState !is HidConnectionState.Disconnected) {
      disconnect()
    }
    pauseReadiness()
  }

  fun isConnected(): Boolean = connectionState is HidConnectionState.Connected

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
    setLeftButton(true)
    mainHandler.postDelayed({ setLeftButton(false) }, CLICK_HOLD_MS)
  }

  fun clickRight() {
    setRightButton(true)
    mainHandler.postDelayed({ setRightButton(false) }, CLICK_HOLD_MS)
  }

  fun sendPlayPause() {
    sendConsumerMask(HidDescriptors.CONSUMER_PLAY_PAUSE)
    mainHandler.postDelayed({ sendConsumerMask(0) }, MEDIA_HOLD_MS)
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

  private fun initiateConnect(proxy: BluetoothHidDevice, device: BluetoothDevice, name: String) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    val started =
      try {
        proxy.connect(device)
      } catch (_: SecurityException) {
        false
      }
    if (!started) {
      clearTimeout()
      connectingTarget = null
      connectionState = HidConnectionState.Disconnected
      notifyStateChanged()
      notifyNotice(HidNotice.Failed(name))
    }
  }

  private fun cancelConnectInternal(emitTimeout: Boolean, timedOutName: String) {
    clearTimeout()
    queuedDevice = null
    val target = connectingTarget
    connectingTarget = null

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && target != null && hasConnectPermission()) {
      try {
        hidDevice?.disconnect(target)
      } catch (_: Exception) {
      }
    }
    connectionState = HidConnectionState.Disconnected
    notifyStateChanged()
    if (emitTimeout && timedOutName.isNotBlank()) {
      notifyNotice(HidNotice.TimedOut(timedOutName))
    }
  }

  private fun handleBluetoothTurnedOff() {
    clearTimeout()
    queuedDevice = null
    connectingTarget = null
    connectedDevice = null
    hidDevice = null
    isRegistered = false
    proxyRequested = false
    currentButtons = 0
    currentConsumerMask = 0
    isHidReady = false
    pairedDevices = emptyList()
    connectionState = HidConnectionState.Disconnected
    HidForegroundService.stop(appContext)
    notifyStateChanged()
    notifyNotice(HidNotice.BluetoothDisabled)
  }

  private fun clearTimeout() {
    connectTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
    connectTimeoutRunnable = null
  }

  private fun notifyStateChanged() {
    mainHandler.post {
      for (listener in listeners) {
        listener.onStateChanged()
      }
    }
  }

  private fun notifyNotice(notice: HidNotice) {
    mainHandler.post {
      for (listener in listeners) {
        listener.onNotice(notice)
      }
    }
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

  private fun registerHidApp(proxy: BluetoothHidDevice) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !hasConnectPermission()) return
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

  private val profileListener by lazy {
    object : BluetoothProfile.ServiceListener {
      override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        if (profile != BluetoothProfile.HID_DEVICE) return
        val hidProxy = proxy as? BluetoothHidDevice ?: return
        hidDevice = hidProxy
        registerHidApp(hidProxy)
      }

      override fun onServiceDisconnected(profile: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        if (profile != BluetoothProfile.HID_DEVICE) return
        hidDevice = null
        connectedDevice = null
        isRegistered = false
        proxyRequested = false
        isHidReady = false
        connectionState = HidConnectionState.Disconnected
        HidForegroundService.stop(appContext)
        notifyStateChanged()
      }
    }
  }

  private val hidCallback by lazy {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
      throw IllegalStateException("HID device requires Android 9+")
    }
    object : BluetoothHidDevice.Callback() {
      override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
        mainHandler.post {
          isRegistered = registered
          isHidReady = registered
          if (registered) {
            val pending = queuedDevice
            queuedDevice = null
            if (pending != null) {
              hidDevice?.let { proxy ->
                initiateConnect(proxy, pending, safeDeviceName(pending))
              }
            } else if (pluggedDevice != null) {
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
          notifyStateChanged()
        }
      }

      override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
        mainHandler.post {
          when (state) {
            BluetoothProfile.STATE_CONNECTED -> onHostConnected(device)
            BluetoothProfile.STATE_CONNECTING -> {
              if (connectionState !is HidConnectionState.Connected) {
                connectionState =
                  HidConnectionState.Connecting(safeDeviceName(device), device.address)
                notifyStateChanged()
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
        mainHandler.post { onHostDisconnected(device) }
      }
    }
  }

  private fun onHostConnected(device: BluetoothDevice) {
    clearTimeout()
    queuedDevice = null
    connectingTarget = null
    userCancelledConnect = false
    connectedDevice = device
    currentButtons = 0
    currentConsumerMask = 0

    val name = safeDeviceName(device)
    prefs.edit().putString(KEY_LAST_USED_ADDRESS, device.address).apply()
    refreshPairedDevices()
    connectionState = HidConnectionState.Connected(name, device.address)
    HidForegroundService.start(appContext, name)
    notifyStateChanged()
  }

  private fun onHostDisconnected(device: BluetoothDevice?) {
    val wasConnecting = connectionState as? HidConnectionState.Connecting
    val matchesActive =
      device == null ||
        connectedDevice?.address == device.address ||
        connectingTarget?.address == device.address

    if (!matchesActive && connectionState is HidConnectionState.Connected) return

    clearTimeout()
    connectedDevice = null
    connectingTarget = null
    currentButtons = 0
    currentConsumerMask = 0
    connectionState = HidConnectionState.Disconnected
    HidForegroundService.stop(appContext)
    notifyStateChanged()

    if (wasConnecting != null && !userCancelledConnect) {
      notifyNotice(HidNotice.Failed(wasConnecting.deviceName))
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

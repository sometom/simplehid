package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import com.example.hid.HidConnectionState
import com.example.hid.HidController
import com.example.hid.HidNotice
import com.example.ui.ConnectView
import com.example.ui.MouseControlView
import com.example.ui.ThemeColors

class MainActivity : Activity(), HidController.Listener {

  private lateinit var hidController: HidController
  private lateinit var colors: ThemeColors
  private lateinit var rootContainer: FrameLayout
  private lateinit var connectView: ConnectView
  private lateinit var mouseControlView: MouseControlView

  private var noticeMessage: String? = null
  private var askedNotificationPermission = false
  private var showingMouseControl = false
  private var backCallback: OnBackInvokedCallback? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    hidController = HidController.getInstance(applicationContext)

    if (!hidController.isHidSupported()) {
      Toast.makeText(this, R.string.bluetooth_unsupported_exiting, Toast.LENGTH_SHORT).show()
      finishAndRemoveTask()
      return
    }

    if (!hidController.checkBluetoothEnabled()) {
      Toast.makeText(this, R.string.bluetooth_off_exiting, Toast.LENGTH_SHORT).show()
      finishAndRemoveTask()
      return
    }

    colors = ThemeColors.resolve(this)
    configureEdgeToEdge()

    rootContainer = FrameLayout(this).apply { setBackgroundColor(colors.background) }
    connectView =
      ConnectView(
        context = this,
        colors = colors,
        onConnectDevice = { device ->
          noticeMessage = null
          hidController.connect(device)
        },
        onCancelConnect = { hidController.cancelConnect() },
        onOpenBluetoothSettings = ::openBluetoothSettings,
        onRequestPermission = ::requestRequiredPermissions,
        onDismissNotice = {
          noticeMessage = null
          renderState()
        },
      )

    mouseControlView =
      MouseControlView(
        context = this,
        themeColors = colors,
        onMouseMove = hidController::sendMouseMove,
        onSetLeftDrag = hidController::setLeftButton,
        onLeftClick = hidController::clickLeft,
        onScroll = hidController::sendScroll,
        onSetRightButton = hidController::setRightButton,
        onRightClick = hidController::clickRight,
        onPlayPause = hidController::sendPlayPause,
      ).apply { visibility = View.GONE }

    rootContainer.addView(connectView)
    rootContainer.addView(mouseControlView)
    setContentView(rootContainer)

    registerBackHandlerIfNeeded()
    hidController.addListener(this)

    if (!hidController.hasConnectPermission()) {
      requestRequiredPermissions()
    } else {
      hidController.refreshPairedDevices()
      hidController.ensureReadiness()
    }
    renderState()
  }

  override fun onResume() {
    super.onResume()
    if (!hidController.checkBluetoothEnabled()) {
      Toast.makeText(this, R.string.bluetooth_off_exiting, Toast.LENGTH_SHORT).show()
      hidController.onAppClosing()
      finishAndRemoveTask()
      return
    }
    if (hidController.hasConnectPermission()) {
      hidController.refreshPairedDevices()
      hidController.ensureReadiness()
    }
    renderState()
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (!hasFocus && ::hidController.isInitialized) {
      hidController.releaseAllInputs()
    }
  }

  override fun onDestroy() {
    if (::hidController.isInitialized) {
      hidController.removeListener(this)
      if (isFinishing) {
        hidController.onAppClosing()
      }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      backCallback?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
    }
    super.onDestroy()
  }

  override fun onRequestPermissionsResult(
    requestCode: Int,
    permissions: Array<out String>,
    grantResults: IntArray,
  ) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    if (requestCode == REQ_PERMISSIONS && hidController.hasConnectPermission()) {
      hidController.refreshPairedDevices()
      hidController.ensureReadiness()
    }
    renderState()
  }

  @Deprecated("Deprecated in Java")
  @Suppress("DEPRECATION")
  override fun onBackPressed() {
    if (::hidController.isInitialized && hidController.isConnected()) {
      hidController.disconnect()
      return
    }
    super.onBackPressed()
  }

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    if (::hidController.isInitialized && hidController.isConnected()) {
      when (event.keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP -> {
          if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            hidController.setVolumeUp(true)
          } else if (event.action == KeyEvent.ACTION_UP) {
            hidController.setVolumeUp(false)
          }
          return true
        }
        KeyEvent.KEYCODE_VOLUME_DOWN -> {
          if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            hidController.setVolumeDown(true)
          } else if (event.action == KeyEvent.ACTION_UP) {
            hidController.setVolumeDown(false)
          }
          return true
        }
      }
    }
    return super.dispatchKeyEvent(event)
  }

  override fun onStateChanged() {
    if (!isDestroyed) {
      renderState()
    }
  }

  override fun onNotice(notice: HidNotice) {
    if (isDestroyed) return
    when (notice) {
      is HidNotice.TimedOut -> {
        noticeMessage = getString(R.string.connection_timed_out, notice.deviceName)
        renderState()
      }
      is HidNotice.Failed -> {
        noticeMessage = getString(R.string.connection_failed, notice.deviceName)
        renderState()
      }
      HidNotice.BluetoothDisabled -> {
        Toast.makeText(this, R.string.bluetooth_off_exiting, Toast.LENGTH_SHORT).show()
        finishAndRemoveTask()
      }
    }
  }

  private fun renderState() {
    val state = hidController.connectionState
    val connected = state as? HidConnectionState.Connected
    val isConnected = connected != null

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
      setShowWhenLocked(isConnected)
    }

    if (isConnected && !showingMouseControl) {
      showingMouseControl = true
      requestNotificationPermissionIfNeeded()
      registerBackHandlerIfNeeded()
    } else if (!isConnected && showingMouseControl) {
      showingMouseControl = false
      registerBackHandlerIfNeeded()
    }

    if (connected != null) {
      connectView.visibility = View.GONE
      mouseControlView.visibility = View.VISIBLE
      mouseControlView.setDeviceName(connected.deviceName)
    } else {
      mouseControlView.visibility = View.GONE
      connectView.visibility = View.VISIBLE
      connectView.render(
        hasPermission = hidController.hasConnectPermission(),
        isHidReady = hidController.isHidReady,
        connectionState = state,
        devices = hidController.pairedDevices,
        notice = noticeMessage,
      )
    }
  }

  private fun registerBackHandlerIfNeeded() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    backCallback?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
    backCallback = null
    if (hidController.isConnected()) {
      val cb = OnBackInvokedCallback { hidController.disconnect() }
      backCallback = cb
      onBackInvokedDispatcher.registerOnBackInvokedCallback(
        OnBackInvokedDispatcher.PRIORITY_DEFAULT,
        cb,
      )
    }
  }

  @Suppress("DEPRECATION")
  private fun configureEdgeToEdge() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      window.setDecorFitsSystemWindows(false)
      val appearance =
        if (colors.isDark) 0
        else
          WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
      window.decorView.windowInsetsController?.setSystemBarsAppearance(
        appearance,
        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
          WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
      )
    } else {
      var flags =
        View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
          View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
          View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
      if (!colors.isDark) {
        flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
      }
      window.decorView.systemUiVisibility = flags
    }
  }

  private fun openBluetoothSettings() {
    try {
      startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    } catch (_: Exception) {
    }
  }

  private fun requestRequiredPermissions() {
    val needed = ArrayList<String>(2)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hidController.hasConnectPermission()) {
      needed.add(Manifest.permission.BLUETOOTH_CONNECT)
    }
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
    ) {
      askedNotificationPermission = true
      needed.add(Manifest.permission.POST_NOTIFICATIONS)
    }
    if (needed.isNotEmpty()) {
      requestPermissions(needed.toTypedArray(), REQ_PERMISSIONS)
    }
  }

  private fun requestNotificationPermissionIfNeeded() {
    if (askedNotificationPermission) return
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
    ) {
      askedNotificationPermission = true
      requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_PERMISSIONS)
    }
  }

  companion object {
    private const val REQ_PERMISSIONS = 100
  }
}

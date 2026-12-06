package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.hid.HidConnectionState
import com.example.hid.HidController
import com.example.hid.HidNotice
import com.example.ui.ConnectScreen
import com.example.ui.HidViewModel
import com.example.ui.MouseControlScreen
import com.example.ui.theme.SimpleHidTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

  private val viewModel: HidViewModel by viewModels()
  private lateinit var hidController: HidController
  private var askedNotificationPermission = false

  private val permissionsLauncher =
    registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      viewModel.onPermissionUpdated()
    }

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

    enableEdgeToEdge()

    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        hidController.notices.collect { notice ->
          if (notice is HidNotice.BluetoothDisabled) {
            Toast.makeText(this@MainActivity, R.string.bluetooth_off_exiting, Toast.LENGTH_SHORT)
              .show()
            finishAndRemoveTask()
          }
        }
      }
    }

    setContent {
      SimpleHidTheme {
        val uiState by viewModel.uiState.collectAsStateWithLifecycle()
        val isConnected = uiState.connectionState is HidConnectionState.Connected

        LaunchedEffect(isConnected) {
          updateLockScreenVisibility(isConnected)
          if (isConnected) {
            requestNotificationPermissionIfNeeded()
          }
        }

        Surface(modifier = Modifier.fillMaxSize()) {
          Crossfade(
            targetState = uiState.connectionState as? HidConnectionState.Connected,
            label = "screen_transition",
          ) { connected ->
            if (connected != null) {
              MouseControlScreen(
                deviceName = connected.deviceName,
                onDisconnect = viewModel::disconnect,
                onMouseMove = viewModel::sendMouseMove,
                onSetLeftDrag = viewModel::setLeftDrag,
                onLeftClick = viewModel::leftClick,
                onScroll = viewModel::scroll,
                onSetRightButton = viewModel::setRightButton,
                onRightClick = viewModel::rightClick,
                onPlayPause = viewModel::playPause,
              )
            } else {
              ConnectScreen(
                uiState = uiState,
                onConnectDevice = viewModel::connect,
                onCancelConnect = viewModel::cancelConnect,
                onOpenBluetoothSettings = ::openBluetoothSettings,
                onRequestBluetoothPermission = ::requestRequiredPermissions,
                onDismissNotice = viewModel::dismissNotice,
              )
            }
          }
        }
      }
    }

    if (!hidController.hasConnectPermission()) {
      requestRequiredPermissions()
    }
  }

  override fun onResume() {
    super.onResume()
    if (!hidController.checkBluetoothEnabled()) {
      Toast.makeText(this, R.string.bluetooth_off_exiting, Toast.LENGTH_SHORT).show()
      hidController.onAppClosing()
      finishAndRemoveTask()
      return
    }
    viewModel.onResume()
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (!hasFocus && ::hidController.isInitialized) {
      hidController.releaseAllInputs()
    }
  }

  override fun onDestroy() {
    if (isFinishing && ::hidController.isInitialized) {
      hidController.onAppClosing()
    }
    super.onDestroy()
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

  private fun updateLockScreenVisibility(showWhenLocked: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
      setShowWhenLocked(showWhenLocked)
    }
  }

  private fun openBluetoothSettings() {
    try {
      startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    } catch (_: Exception) {
    }
  }

  private fun requestRequiredPermissions() {
    val needed = buildList {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hidController.hasConnectPermission()) {
        add(Manifest.permission.BLUETOOTH_CONNECT)
      }
      if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
          ContextCompat.checkSelfPermission(
            this@MainActivity,
            Manifest.permission.POST_NOTIFICATIONS,
          ) != PackageManager.PERMISSION_GRANTED
      ) {
        askedNotificationPermission = true
        add(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
    if (needed.isNotEmpty()) {
      permissionsLauncher.launch(needed.toTypedArray())
    }
  }

  private fun requestNotificationPermissionIfNeeded() {
    if (askedNotificationPermission) return
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
    ) {
      askedNotificationPermission = true
      permissionsLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
    }
  }
}

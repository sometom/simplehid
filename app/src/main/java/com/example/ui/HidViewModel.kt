package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.hid.HidConnectionState
import com.example.hid.HidController
import com.example.hid.HidNotice
import com.example.hid.PairedHostDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HidUiState(
  val hasConnectPermission: Boolean = false,
  val isBluetoothOn: Boolean = true,
  val isHidReady: Boolean = false,
  val connectionState: HidConnectionState = HidConnectionState.Disconnected,
  val pairedDevices: List<PairedHostDevice> = emptyList(),
  val noticeMessage: String? = null,
)

class HidViewModel(application: Application) : AndroidViewModel(application) {
  private val controller = HidController.getInstance(application)

  private val permissionGranted = MutableStateFlow(controller.hasConnectPermission())
  private val noticeMessage = MutableStateFlow<String?>(null)

  val uiState: StateFlow<HidUiState> =
    combine(
      permissionGranted,
      controller.isBluetoothOn,
      controller.isHidReady,
      controller.connectionState,
      controller.pairedDevices,
      noticeMessage,
    ) { values ->
      @Suppress("UNCHECKED_CAST")
      HidUiState(
        hasConnectPermission = values[0] as Boolean,
        isBluetoothOn = values[1] as Boolean,
        isHidReady = values[2] as Boolean,
        connectionState = values[3] as HidConnectionState,
        pairedDevices = values[4] as List<PairedHostDevice>,
        noticeMessage = values[5] as String?,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue =
        HidUiState(
          hasConnectPermission = controller.hasConnectPermission(),
          isBluetoothOn = controller.checkBluetoothEnabled(),
        ),
    )

  init {
    viewModelScope.launch {
      controller.notices.collect { notice ->
        val ctx = getApplication<Application>()
        when (notice) {
          is HidNotice.TimedOut ->
            noticeMessage.value = ctx.getString(R.string.connection_timed_out, notice.deviceName)
          is HidNotice.Failed ->
            noticeMessage.value = ctx.getString(R.string.connection_failed, notice.deviceName)
          HidNotice.BluetoothDisabled -> Unit
        }
      }
    }
  }

  fun onResume() {
    val granted = controller.hasConnectPermission()
    permissionGranted.value = granted
    if (granted && controller.checkBluetoothEnabled()) {
      controller.refreshPairedDevices()
      controller.ensureReadiness()
    }
  }

  fun onPermissionUpdated() {
    onResume()
  }

  fun connect(device: PairedHostDevice) {
    noticeMessage.value = null
    controller.connect(device)
  }

  fun cancelConnect() {
    controller.cancelConnect()
  }

  fun disconnect() {
    controller.disconnect()
  }

  fun dismissNotice() {
    noticeMessage.value = null
  }

  fun sendMouseMove(dx: Int, dy: Int) {
    controller.sendMouseMove(dx, dy)
  }

  fun setLeftDrag(down: Boolean) {
    controller.setLeftButton(down)
  }

  fun leftClick() {
    controller.clickLeft()
  }

  fun scroll(wheelV: Int, wheelH: Int) {
    controller.sendScroll(wheelV, wheelH)
  }

  fun setRightButton(down: Boolean) {
    controller.setRightButton(down)
  }

  fun rightClick() {
    controller.clickRight()
  }

  fun playPause() {
    controller.sendPlayPause()
  }
}

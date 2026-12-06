package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.hid.DeviceType
import com.example.hid.HidConnectionState
import com.example.hid.PairedHostDevice
import com.example.ui.icons.HidIcons

@Composable
fun ConnectScreen(
  uiState: HidUiState,
  onConnectDevice: (PairedHostDevice) -> Unit,
  onCancelConnect: () -> Unit,
  onOpenBluetoothSettings: () -> Unit,
  onRequestBluetoothPermission: () -> Unit,
  onDismissNotice: () -> Unit,
) {
  Box(
    modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .widthIn(max = 560.dp)
          .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
      // Minimal header: App title + Bluetooth settings action
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text =
              if (uiState.isHidReady) stringResource(R.string.readiness_ready)
              else stringResource(R.string.readiness_starting),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        IconButton(
          onClick = onOpenBluetoothSettings,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("bluetooth_settings_button"),
        ) {
          Icon(
            imageVector = HidIcons.Settings,
            contentDescription = stringResource(R.string.cd_bluetooth_settings),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Inline connecting status banner (tapping immediately cancels)
      val connectingState = uiState.connectionState as? HidConnectionState.Connecting
      AnimatedVisibility(
        visible = connectingState != null,
        enter = fadeIn(),
        exit = fadeOut(),
      ) {
        if (connectingState != null) {
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .padding(bottom = 12.dp)
                .minimumInteractiveComponentSize()
                .testTag("connecting_cancel_banner")
                .clickable(onClick = onCancelConnect),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Spacer(modifier = Modifier.width(12.dp))
              Text(
                text = stringResource(R.string.connecting_banner, connectingState.deviceName),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      // Transient timeout / failure notice banner
      AnimatedVisibility(
        visible = uiState.noticeMessage != null && connectingState == null,
        enter = fadeIn(),
        exit = fadeOut(),
      ) {
        val message = uiState.noticeMessage
        if (message != null) {
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .padding(bottom = 12.dp)
                .testTag("notice_banner")
                .clickable(onClick = onDismissNotice),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
          ) {
            Text(
              text = message,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
          }
        }
      }

      if (!uiState.hasConnectPermission) {
        Surface(
          modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
          Column(modifier = Modifier.padding(20.dp)) {
            Text(
              text = stringResource(R.string.permission_needed_title),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = stringResource(R.string.permission_needed_hint),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
              onClick = onRequestBluetoothPermission,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("grant_permission_button"),
            ) {
              Text(text = stringResource(R.string.grant_permission))
            }
          }
        }
      } else if (uiState.pairedDevices.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp),
          ) {
            Icon(
              imageVector = HidIcons.Bluetooth,
              contentDescription = null,
              modifier = Modifier.size(40.dp),
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
              text = stringResource(R.string.empty_devices_title),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = stringResource(R.string.empty_devices_hint),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(18.dp))
            OutlinedButton(
              onClick = onOpenBluetoothSettings,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("empty_bluetooth_settings_button"),
            ) {
              Text(text = stringResource(R.string.open_bluetooth_settings))
            }
          }
        }
      } else {
        Text(
          text = stringResource(R.string.paired_devices_title),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(bottom = 8.dp),
        )
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(bottom = 16.dp),
        ) {
          items(items = uiState.pairedDevices, key = { it.address }) { device ->
            PairedDeviceRow(
              device = device,
              enabled = connectingState == null,
              onClick = { onConnectDevice(device) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PairedDeviceRow(
  device: PairedHostDevice,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  val icon =
    when (device.deviceType) {
      DeviceType.COMPUTER -> HidIcons.Computer
      DeviceType.PHONE -> HidIcons.Phone
      DeviceType.MEDIA -> HidIcons.MediaDevice
      DeviceType.GENERIC -> HidIcons.Bluetooth
    }
  val iconDesc =
    when (device.deviceType) {
      DeviceType.COMPUTER -> stringResource(R.string.cd_device_computer)
      DeviceType.PHONE -> stringResource(R.string.cd_device_phone)
      DeviceType.MEDIA -> stringResource(R.string.cd_device_media)
      DeviceType.GENERIC -> stringResource(R.string.cd_device_generic)
    }

  Card(
    onClick = onClick,
    enabled = enabled,
    modifier =
      Modifier.fillMaxWidth()
        .minimumInteractiveComponentSize()
        .testTag("device_card_${device.address}"),
    shape = RoundedCornerShape(16.dp),
    colors =
      CardDefaults.cardColors(
        containerColor =
          if (device.isLastUsed) MaterialTheme.colorScheme.surfaceContainerHigh
          else MaterialTheme.colorScheme.surfaceContainerLow
      ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color =
          if (device.isLastUsed) MaterialTheme.colorScheme.primaryContainer
          else MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.size(40.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = iconDesc,
            modifier = Modifier.size(20.dp),
            tint =
              if (device.isLastUsed) MaterialTheme.colorScheme.onPrimaryContainer
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.width(14.dp))

      Text(
        text = device.name,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = if (device.isLastUsed) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )

      if (device.isLastUsed) {
        Spacer(modifier = Modifier.width(8.dp))
        Surface(
          shape = RoundedCornerShape(999.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
          Text(
            text = stringResource(R.string.last_used_badge),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }
    }
  }
}

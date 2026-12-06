package com.example.ui

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.example.R
import com.example.hid.DeviceType
import com.example.hid.HidConnectionState
import com.example.hid.PairedHostDevice

class ConnectView(
  context: Context,
  private val colors: ThemeColors,
  private val onConnectDevice: (PairedHostDevice) -> Unit,
  private val onCancelConnect: () -> Unit,
  private val onOpenBluetoothSettings: () -> Unit,
  private val onRequestPermission: () -> Unit,
  private val onDismissNotice: () -> Unit,
) : LinearLayout(context) {

  private val readinessLabel: TextView
  private val connectingBanner: LinearLayout
  private val connectingText: TextView
  private val noticeBanner: TextView
  private val permissionCard: LinearLayout
  private val emptyState: LinearLayout
  private val pairedHeader: TextView
  private val deviceListScroll: ScrollView
  private val deviceListContainer: LinearLayout

  init {
    orientation = VERTICAL
    setBackgroundColor(colors.background)
    val hPad = dp(context, 20f)
    val vPad = dp(context, 12f)
    setPadding(hPad, vPad, hPad, vPad)

    setOnApplyWindowInsetsListener { v, insets ->
      val top =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
          insets.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout()).top
        } else {
          @Suppress("DEPRECATION") insets.systemWindowInsetTop
        }
      val bottom =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
          insets.getInsets(android.view.WindowInsets.Type.systemBars()).bottom
        } else {
          @Suppress("DEPRECATION") insets.systemWindowInsetBottom
        }
      v.setPadding(hPad, top + vPad, hPad, bottom + vPad)
      insets
    }

    // Minimal Header: App title + readiness status + Bluetooth Settings icon button
    val headerRow =
      LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
      }

    val titleCol =
      LinearLayout(context).apply {
        orientation = VERTICAL
        layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
      }

    val appTitle =
      TextView(context).apply {
        text = context.getString(R.string.app_name)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(colors.onSurface)
      }
    readinessLabel =
      TextView(context).apply {
        text = context.getString(R.string.readiness_starting)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setTextColor(colors.onSurfaceVariant)
      }
    titleCol.addView(appTitle)
    titleCol.addView(readinessLabel)

    val settingsBtn =
      ImageButton(context).apply {
        val touchSize = dp(context, 48f)
        layoutParams = LayoutParams(touchSize, touchSize)
        contentDescription = context.getString(R.string.cd_bluetooth_settings)
        tag = "bluetooth_settings_button"
        background =
          rippleRounded(
            context,
            0x00000000,
            withAlpha(colors.onSurface, 0.14f),
            24f,
          )
        setImageDrawable(
          IconDrawables.create(IconDrawables.Kind.SETTINGS, colors.onSurfaceVariant, dp(context, 22f))
        )
        scaleType = ImageView.ScaleType.CENTER
        setOnClickListener { onOpenBluetoothSettings() }
      }

    headerRow.addView(titleCol)
    headerRow.addView(settingsBtn)
    addView(headerRow)

    addSpace(12f)

    // Inline connecting banner (tap to cancel immediately)
    connectingBanner =
      LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        tag = "connecting_cancel_banner"
        minimumHeight = dp(context, 48f)
        val pH = dp(context, 16f)
        val pV = dp(context, 12f)
        setPadding(pH, pV, pH, pV)
        background =
          rippleRounded(
            context,
            colors.primaryContainer,
            withAlpha(colors.onPrimaryContainer, 0.14f),
            16f,
          )
        layoutParams =
          LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(context, 12f)
          }
        setOnClickListener { onCancelConnect() }
        visibility = View.GONE
      }

    val spinner =
      ProgressBar(context).apply {
        val sz = dp(context, 20f)
        layoutParams = LayoutParams(sz, sz).apply { marginEnd = dp(context, 12f) }
        isIndeterminate = true
      }
    connectingText =
      TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(colors.onPrimaryContainer)
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
      }
    connectingBanner.addView(spinner)
    connectingBanner.addView(connectingText)
    addView(connectingBanner)

    // Inline error/timeout notice banner
    noticeBanner =
      TextView(context).apply {
        tag = "notice_banner"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTextColor(colors.onErrorContainer)
        val pH = dp(context, 16f)
        val pV = dp(context, 12f)
        setPadding(pH, pV, pH, pV)
        background = roundedShape(context, colors.errorContainer, 14f)
        layoutParams =
          LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(context, 12f)
          }
        setOnClickListener { onDismissNotice() }
        visibility = View.GONE
      }
    addView(noticeBanner)

    // Permission card (Android 12+)
    permissionCard =
      LinearLayout(context).apply {
        orientation = VERTICAL
        val pad = dp(context, 20f)
        setPadding(pad, pad, pad, pad)
        background = roundedShape(context, colors.surfaceContainerHigh, 20f)
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        visibility = View.GONE

        addView(
          TextView(context).apply {
            text = context.getString(R.string.permission_needed_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(colors.onSurface)
          }
        )
        addView(
          TextView(context).apply {
            text = context.getString(R.string.permission_needed_hint)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(colors.onSurfaceVariant)
            setPadding(0, dp(context, 6f), 0, dp(context, 16f))
          }
        )
        addView(
          Button(context).apply {
            text = context.getString(R.string.grant_permission)
            tag = "grant_permission_button"
            isAllCaps = false
            minimumHeight = dp(context, 48f)
            setTextColor(colors.onPrimary)
            background =
              rippleRounded(context, colors.primary, withAlpha(colors.onPrimary, 0.2f), 24f)
            setPadding(dp(context, 20f), dp(context, 10f), dp(context, 20f), dp(context, 10f))
            setOnClickListener { onRequestPermission() }
          }
        )
      }
    addView(permissionCard)

    // Empty paired devices state
    emptyState =
      LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        visibility = View.GONE

        addView(
          ImageView(context).apply {
            val sz = dp(context, 40f)
            layoutParams = LayoutParams(sz, sz)
            setImageDrawable(
              IconDrawables.create(IconDrawables.Kind.BLUETOOTH, colors.primary, sz)
            )
          }
        )
        addView(
          TextView(context).apply {
            text = context.getString(R.string.empty_devices_title)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setTextColor(colors.onSurface)
            setPadding(0, dp(context, 12f), 0, dp(context, 6f))
          }
        )
        addView(
          TextView(context).apply {
            text = context.getString(R.string.empty_devices_hint)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(colors.onSurfaceVariant)
            gravity = Gravity.CENTER
            setPadding(dp(context, 16f), 0, dp(context, 16f), dp(context, 18f))
          }
        )
        addView(
          Button(context).apply {
            text = context.getString(R.string.open_bluetooth_settings)
            tag = "empty_bluetooth_settings_button"
            isAllCaps = false
            minimumHeight = dp(context, 48f)
            setTextColor(colors.onPrimary)
            background =
              rippleRounded(context, colors.primary, withAlpha(colors.onPrimary, 0.2f), 24f)
            setPadding(dp(context, 22f), dp(context, 10f), dp(context, 22f), dp(context, 10f))
            setOnClickListener { onOpenBluetoothSettings() }
          }
        )
      }
    addView(emptyState)

    // Paired devices list
    pairedHeader =
      TextView(context).apply {
        text = context.getString(R.string.paired_devices_title)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(colors.onSurfaceVariant)
        setPadding(0, 0, 0, dp(context, 8f))
        visibility = View.GONE
      }
    addView(pairedHeader)

    deviceListContainer =
      LinearLayout(context).apply {
        orientation = VERTICAL
        layoutParams =
          FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
      }
    deviceListScroll =
      ScrollView(context).apply {
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        isVerticalScrollBarEnabled = false
        addView(deviceListContainer)
        visibility = View.GONE
      }
    addView(deviceListScroll)
  }

  fun render(
    hasPermission: Boolean,
    isHidReady: Boolean,
    connectionState: HidConnectionState,
    devices: List<PairedHostDevice>,
    notice: String?,
  ) {
    readinessLabel.text =
      if (isHidReady) context.getString(R.string.readiness_ready)
      else context.getString(R.string.readiness_starting)

    val connecting = connectionState as? HidConnectionState.Connecting
    if (connecting != null) {
      connectingBanner.visibility = View.VISIBLE
      connectingText.text = context.getString(R.string.connecting_banner, connecting.deviceName)
    } else {
      connectingBanner.visibility = View.GONE
    }

    if (notice != null && connecting == null) {
      noticeBanner.visibility = View.VISIBLE
      noticeBanner.text = notice
    } else {
      noticeBanner.visibility = View.GONE
    }

    if (!hasPermission) {
      permissionCard.visibility = View.VISIBLE
      emptyState.visibility = View.GONE
      pairedHeader.visibility = View.GONE
      deviceListScroll.visibility = View.GONE
      return
    }

    permissionCard.visibility = View.GONE
    if (devices.isEmpty()) {
      emptyState.visibility = View.VISIBLE
      pairedHeader.visibility = View.GONE
      deviceListScroll.visibility = View.GONE
      return
    }

    emptyState.visibility = View.GONE
    pairedHeader.visibility = View.VISIBLE
    deviceListScroll.visibility = View.VISIBLE

    deviceListContainer.removeAllViews()
    val rowEnabled = connecting == null
    for (device in devices) {
      deviceListContainer.addView(buildDeviceRow(device, rowEnabled))
    }
  }

  private fun buildDeviceRow(device: PairedHostDevice, enabled: Boolean): View {
    val row =
      LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        tag = "device_card_${device.address}"
        minimumHeight = dp(context, 64f)
        val pH = dp(context, 16f)
        val pV = dp(context, 14f)
        setPadding(pH, pV, pH, pV)
        val bg = if (device.isLastUsed) colors.surfaceContainerHigh else colors.surfaceContainerLow
        background = rippleRounded(context, bg, withAlpha(colors.onSurface, 0.12f), 16f)
        layoutParams =
          LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(context, 8f)
          }
        isEnabled = enabled
        alpha = if (enabled) 1f else 0.55f
        setOnClickListener { onConnectDevice(device) }
      }

    val iconKind =
      when (device.deviceType) {
        DeviceType.COMPUTER -> IconDrawables.Kind.COMPUTER
        DeviceType.PHONE -> IconDrawables.Kind.PHONE
        DeviceType.MEDIA -> IconDrawables.Kind.MEDIA
        DeviceType.GENERIC -> IconDrawables.Kind.BLUETOOTH
      }
    val iconCd =
      when (device.deviceType) {
        DeviceType.COMPUTER -> context.getString(R.string.cd_device_computer)
        DeviceType.PHONE -> context.getString(R.string.cd_device_phone)
        DeviceType.MEDIA -> context.getString(R.string.cd_device_media)
        DeviceType.GENERIC -> context.getString(R.string.cd_device_generic)
      }

    val iconBadgeSize = dp(context, 40f)
    val iconContainer =
      FrameLayout(context).apply {
        layoutParams =
          LayoutParams(iconBadgeSize, iconBadgeSize).apply { marginEnd = dp(context, 14f) }
        background =
          roundedShape(
            context,
            if (device.isLastUsed) colors.primaryContainer else colors.surfaceContainerHigh,
            12f,
          )
      }
    val iconView =
      ImageView(context).apply {
        val sz = dp(context, 20f)
        layoutParams = FrameLayout.LayoutParams(sz, sz, Gravity.CENTER)
        contentDescription = iconCd
        setImageDrawable(
          IconDrawables.create(
            iconKind,
            if (device.isLastUsed) colors.onPrimaryContainer else colors.onSurfaceVariant,
            sz,
          )
        )
      }
    iconContainer.addView(iconView)
    row.addView(iconContainer)

    val nameView =
      TextView(context).apply {
        text = device.name
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        typeface =
          Typeface.create(
            Typeface.DEFAULT,
            if (device.isLastUsed) Typeface.BOLD else Typeface.NORMAL,
          )
        setTextColor(colors.onSurface)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
      }
    row.addView(nameView)

    if (device.isLastUsed) {
      val badge =
        TextView(context).apply {
          text = context.getString(R.string.last_used_badge)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          setTextColor(colors.onPrimaryContainer)
          setPadding(dp(context, 10f), dp(context, 4f), dp(context, 10f), dp(context, 4f))
          background = roundedShape(context, colors.primaryContainer, 999f)
          layoutParams =
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
              marginStart = dp(context, 8f)
            }
        }
      row.addView(badge)
    }

    return row
  }

  private fun addSpace(heightDp: Float) {
    addView(View(context).apply { layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(context, heightDp)) })
  }
}

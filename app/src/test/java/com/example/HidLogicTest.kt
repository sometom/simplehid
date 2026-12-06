package com.example

import com.example.hid.DeviceType
import com.example.hid.HidDescriptors
import com.example.hid.PairedHostDevice
import com.example.hid.sortPairedDevices
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HidLogicTest {

  @Test
  fun `mouse report encodes buttons and clamps deltas`() {
    val report =
      HidDescriptors.mouseReport(
        buttons = HidDescriptors.BUTTON_LEFT or HidDescriptors.BUTTON_RIGHT,
        dx = 200,
        dy = -200,
        wheelV = 1,
        wheelH = -1,
      )
    assertArrayEquals(
      byteArrayOf(0x03.toByte(), 127.toByte(), (-127).toByte(), 1.toByte(), (-1).toByte()),
      report,
    )
  }

  @Test
  fun `consumer report encodes play pause and volume bits`() {
    assertArrayEquals(
      byteArrayOf(0x01.toByte()),
      HidDescriptors.consumerReport(HidDescriptors.CONSUMER_PLAY_PAUSE),
    )
    assertArrayEquals(
      byteArrayOf(0x02.toByte()),
      HidDescriptors.consumerReport(HidDescriptors.CONSUMER_VOLUME_UP),
    )
    assertArrayEquals(
      byteArrayOf(0x04.toByte()),
      HidDescriptors.consumerReport(HidDescriptors.CONSUMER_VOLUME_DOWN),
    )
  }

  @Test
  fun `sortPairedDevices places last used first and sorts rest alphabetically`() {
    val devices =
      listOf(
        PairedHostDevice("Work PC", "AA:BB:CC:01", DeviceType.COMPUTER, false),
        PairedHostDevice("Android Tablet", "AA:BB:CC:02", DeviceType.PHONE, false),
        PairedHostDevice("Living Room Linux", "AA:BB:CC:03", DeviceType.COMPUTER, false),
      )

    val sorted = sortPairedDevices(devices, lastUsedAddress = "AA:BB:CC:03")

    assertEquals("Living Room Linux", sorted[0].name)
    assertTrue(sorted[0].isLastUsed)
    assertEquals("Android Tablet", sorted[1].name)
    assertFalse(sorted[1].isLastUsed)
    assertEquals("Work PC", sorted[2].name)
    assertFalse(sorted[2].isLastUsed)
  }
}

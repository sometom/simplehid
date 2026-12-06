# SimpleHID

SimpleHID is an ultra-lightweight (~100 KB), 100% offline Android app that turns your phone into a wireless Bluetooth mouse and media remote for Windows PCs, Linux PCs, and other Android devices — with no companion software needed on the computer.

## Prompt to Recreate This App

Use the prompt below to recreate SimpleHID from scratch:

> Build **SimpleHID**, an ultra-lightweight (~100 KB), 100% offline Android app that turns a phone into a wireless Bluetooth mouse and media remote for Windows, Linux, and Android devices without installing anything on the host device.
>
> **Core Principles**
> - Keep the app as tiny, fast, and battery-friendly as possible (targeting around 100 KB) by using only native Android platform features — no Jetpack Compose, no Material 3 library, no extra third-party dependencies, no unnecessary permissions, zero internet access, and no ads or accounts.
> - Support standard wireless Bluetooth HID so hosts recognize the phone as a physical mouse and media remote.
> - Follow dynamic system colors (light and dark), a minimal low-footprint app icon, and comfortable one-handed portrait ergonomics.
>
> **Two-Screen Experience**
> 1. **Connect Screen** (shown at launch and when disconnected):
>    - Never turn Bluetooth on or off in the app (the user manages Bluetooth directly). Check live Bluetooth state on startup; if Bluetooth is actually turned off, show a brief notice and exit immediately.
>    - Show only paired devices with device-type icons and a **Last used** badge sorted first, with no Bluetooth settings shortcuts or buttons (display only a plain-text pairing hint when no paired devices are found).
>    - Keep mouse readiness active while temporarily switching away to system Bluetooth settings, pausing readiness only when the app is closed while disconnected.
>    - Display an inline connecting banner that immediately cancels on tap and times out cleanly if the host stops responding.
> 2. **Mouse Control Screen** (opens automatically on connection; Back or closing disconnects):
>    - Minimal top bar showing only a status dot and the connected device's name.
>    - Upper half: a clean, text-free trackpad with a subtle static dot grid, a brief battery-friendly flash on tap, and a highlighted border while dragging. Single-finger swipe moves the cursor smoothly without cursor jumps, single tap left-clicks, and long press locks left-drag until lifted.
>    - Lower half: a compact 5-button thumb pad with directional arrow scroll buttons (single step on tap, smooth repeat while held) and a text-free center right-click button (tap or hold for right-click, double-tap for Play/Pause without triggering right-click).
>
> **Hardware Buttons & Lock Screen**
> - While connected, physical Volume Up and Volume Down buttons adjust the host device's volume without changing the phone's volume.
> - Allow normal screen timeout, keep the connection alive while locked with a quiet ongoing status notification, show the remote directly over the lock screen when waking the phone (where permitted), and return to the device list if the connection drops.

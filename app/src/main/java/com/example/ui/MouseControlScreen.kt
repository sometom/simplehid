package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.icons.HidIcons
import com.example.ui.theme.ConnectedDotDark
import com.example.ui.theme.ConnectedDotLight
import kotlin.math.hypot
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun MouseControlScreen(
  deviceName: String,
  onDisconnect: () -> Unit,
  onMouseMove: (dx: Int, dy: Int) -> Unit,
  onSetLeftDrag: (down: Boolean) -> Unit,
  onLeftClick: () -> Unit,
  onScroll: (wheelV: Int, wheelH: Int) -> Unit,
  onSetRightButton: (down: Boolean) -> Unit,
  onRightClick: () -> Unit,
  onPlayPause: () -> Unit,
) {
  BackHandler(enabled = true, onBack = onDisconnect)

  Box(
    modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .widthIn(max = 560.dp)
          .padding(horizontal = 16.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Top status bar: ONLY a status dot and the connected device's name
      TopConnectionStatusBar(deviceName = deviceName)

      Spacer(modifier = Modifier.height(6.dp))

      // Upper half: clean, text-free trackpad area
      TrackpadArea(
        modifier = Modifier.fillMaxWidth().weight(1f),
        onMouseMove = onMouseMove,
        onSetLeftDrag = onSetLeftDrag,
        onLeftClick = onLeftClick,
      )

      Spacer(modifier = Modifier.height(14.dp))

      // Lower half: compact 5-button thumb pad
      ThumbPad(
        onScroll = onScroll,
        onSetRightButton = onSetRightButton,
        onRightClick = onRightClick,
        onPlayPause = onPlayPause,
      )

      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}

@Composable
private fun TopConnectionStatusBar(deviceName: String) {
  val dotColor = if (isSystemInDarkTheme()) ConnectedDotDark else ConnectedDotLight
  val cdDot = stringResource(R.string.cd_connected_dot)
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier.size(9.dp)
          .clip(CircleShape)
          .background(dotColor)
          .semantics { contentDescription = cdDot }
    )
    Spacer(modifier = Modifier.width(10.dp))
    Text(
      text = deviceName,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Medium,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.testTag("connected_device_name"),
    )
  }
}

@Composable
private fun TrackpadArea(
  modifier: Modifier = Modifier,
  onMouseMove: (dx: Int, dy: Int) -> Unit,
  onSetLeftDrag: (down: Boolean) -> Unit,
  onLeftClick: () -> Unit,
) {
  val density = LocalDensity.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()

  val currentOnMove by rememberUpdatedState(onMouseMove)
  val currentOnSetLeftDrag by rememberUpdatedState(onSetLeftDrag)
  val currentOnLeftClick by rememberUpdatedState(onLeftClick)

  var isDragging by remember { mutableStateOf(false) }
  var tapFlashCenter by remember { mutableStateOf(Offset.Zero) }
  val tapFlashAlpha = remember { Animatable(0f) }

  val dotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)
  val flashColor = MaterialTheme.colorScheme.primary
  val borderColor =
    if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
  val borderWidth = if (isDragging) 2.5.dp else 1.dp

  Surface(
    modifier = modifier.testTag("trackpad_surface"),
    shape = RoundedCornerShape(24.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(borderWidth, borderColor),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .drawWithCache {
            val spacingPx = with(density) { 24.dp.toPx() }
            val dotRadiusPx = with(density) { 1.35.dp.toPx() }
            val flashRadiusPx = with(density) { 54.dp.toPx() }

            // Precompute static dot grid coordinates so panning/flashing allocates zero lists
            val cols = (size.width / spacingPx).toInt().coerceAtLeast(1)
            val rows = (size.height / spacingPx).toInt().coerceAtLeast(1)
            val startX = (size.width - (cols - 1) * spacingPx) * 0.5f
            val startY = (size.height - (rows - 1) * spacingPx) * 0.5f

            onDrawBehind {
              for (r in 0 until rows) {
                val y = startY + r * spacingPx
                for (c in 0 until cols) {
                  val x = startX + c * spacingPx
                  drawCircle(color = dotColor, radius = dotRadiusPx, center = Offset(x, y))
                }
              }

              val alpha = tapFlashAlpha.value
              if (alpha > 0.005f) {
                drawCircle(
                  color = flashColor.copy(alpha = alpha),
                  radius = flashRadiusPx,
                  center = tapFlashCenter,
                )
              }
            }
          }
          .pointerInput(density) {
            val touchSlopPx = with(density) { 8.dp.toPx() }
            val longPressMs = 360L

            awaitEachGesture {
              val firstDown = awaitFirstDown(requireUnconsumed = false)
              val activePointerId: PointerId = firstDown.id
              val downPos = firstDown.position
              var lastPos = downPos
              var movedBeyondSlop = false
              var dragLocked = false

              var accumDx = 0f
              var accumDy = 0f

              // 60Hz battery-friendly report pacing active ONLY while finger is down
              val flushJob: Job =
                scope.launch {
                  while (isActive) {
                    delay(16L)
                    val sx = accumDx.toInt().coerceIn(-127, 127)
                    val sy = accumDy.toInt().coerceIn(-127, 127)
                    if (sx != 0 || sy != 0) {
                      accumDx -= sx
                      accumDy -= sy
                      currentOnMove(sx, sy)
                    }
                  }
                }

              val longPressJob: Job =
                scope.launch {
                  delay(longPressMs)
                  if (!movedBeyondSlop) {
                    dragLocked = true
                    isDragging = true
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentOnSetLeftDrag(true)
                  }
                }

              try {
                while (true) {
                  val event = awaitPointerEvent()
                  val change = event.changes.firstOrNull { it.id == activePointerId } ?: break

                  if (!change.pressed) {
                    change.consume()
                    break
                  }

                  if (change.positionChanged()) {
                    val currentPos = change.position
                    val rawDx = currentPos.x - lastPos.x
                    val rawDy = currentPos.y - lastPos.y
                    lastPos = currentPos

                    if (!movedBeyondSlop) {
                      val totalDist =
                        hypot(currentPos.x - downPos.x, currentPos.y - downPos.y)
                      if (totalDist > touchSlopPx) {
                        movedBeyondSlop = true
                        longPressJob.cancel()
                      }
                    }

                    if (movedBeyondSlop || dragLocked) {
                      val dpX = rawDx / density.density
                      val dpY = rawDy / density.density
                      val distDp = hypot(dpX, dpY)
                      val accel = (1.0f + distDp * 0.045f).coerceAtMost(2.6f)
                      val gain = 1.55f * accel
                      accumDx += dpX * gain
                      accumDy += dpY * gain
                    }
                    change.consume()
                  }
                }
              } finally {
                longPressJob.cancel()
                flushJob.cancel()

                // Flush remaining motion before releasing button so drag ends accurately
                val remSx = accumDx.toInt().coerceIn(-127, 127)
                val remSy = accumDy.toInt().coerceIn(-127, 127)
                if (remSx != 0 || remSy != 0) {
                  currentOnMove(remSx, remSy)
                }

                if (dragLocked) {
                  isDragging = false
                  currentOnSetLeftDrag(false)
                } else if (!movedBeyondSlop) {
                  tapFlashCenter = downPos
                  scope.launch {
                    tapFlashAlpha.snapTo(0.28f)
                    tapFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 170))
                  }
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  currentOnLeftClick()
                }
              }
            }
          }
    )
  }
}

@Composable
private fun ThumbPad(
  onScroll: (wheelV: Int, wheelH: Int) -> Unit,
  onSetRightButton: (down: Boolean) -> Unit,
  onRightClick: () -> Unit,
  onPlayPause: () -> Unit,
) {
  val buttonSize = 68.dp
  val gap = 12.dp

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(gap),
  ) {
    // Top: Scroll Up
    ScrollRepeatButton(
      icon = HidIcons.ArrowUp,
      contentDescription = stringResource(R.string.cd_scroll_up),
      testTag = "scroll_up_button",
      size = buttonSize,
      onStep = { onScroll(1, 0) },
    )

    // Middle row: Left Scroll, Center Right-Click / Play-Pause, Right Scroll
    Row(
      horizontalArrangement = Arrangement.spacedBy(gap),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ScrollRepeatButton(
        icon = HidIcons.ArrowLeft,
        contentDescription = stringResource(R.string.cd_scroll_left),
        testTag = "scroll_left_button",
        size = buttonSize,
        onStep = { onScroll(0, -1) },
      )

      RightClickMediaButton(
        size = buttonSize,
        onSetRightButton = onSetRightButton,
        onRightClick = onRightClick,
        onPlayPause = onPlayPause,
      )

      ScrollRepeatButton(
        icon = HidIcons.ArrowRight,
        contentDescription = stringResource(R.string.cd_scroll_right),
        testTag = "scroll_right_button",
        size = buttonSize,
        onStep = { onScroll(0, 1) },
      )
    }

    // Bottom: Scroll Down
    ScrollRepeatButton(
      icon = HidIcons.ArrowDown,
      contentDescription = stringResource(R.string.cd_scroll_down),
      testTag = "scroll_down_button",
      size = buttonSize,
      onStep = { onScroll(-1, 0) },
    )
  }
}

@Composable
private fun ScrollRepeatButton(
  icon: ImageVector,
  contentDescription: String,
  testTag: String,
  size: androidx.compose.ui.unit.Dp,
  onStep: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  val haptics = LocalHapticFeedback.current
  val currentOnStep by rememberUpdatedState(onStep)
  var isPressed by remember { mutableStateOf(false) }

  Surface(
    modifier =
      Modifier.size(size)
        .minimumInteractiveComponentSize()
        .testTag(testTag)
        .semantics {
          this.contentDescription = contentDescription
          this.role = Role.Button
        }
        .pointerInput(Unit) {
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            isPressed = true
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            currentOnStep()

            val repeatJob =
              scope.launch {
                delay(300L)
                while (isActive) {
                  currentOnStep()
                  delay(65L)
                }
              }

            try {
              while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                  change.consume()
                  break
                }
              }
            } finally {
              repeatJob.cancel()
              isPressed = false
            }
          }
        },
    shape = RoundedCornerShape(20.dp),
    color =
      if (isPressed) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor =
      if (isPressed) MaterialTheme.colorScheme.onPrimaryContainer
      else MaterialTheme.colorScheme.onSurface,
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(26.dp),
      )
    }
  }
}

/**
 * Center Right-Click button (no text):
 * - Single tap -> right-click (after short double-tap guard)
 * - Hold -> holds right button down until lifted
 * - Double-tap -> sends Media Play/Pause without triggering right-click
 */
@Composable
private fun RightClickMediaButton(
  size: androidx.compose.ui.unit.Dp,
  onSetRightButton: (down: Boolean) -> Unit,
  onRightClick: () -> Unit,
  onPlayPause: () -> Unit,
) {
  val scope = rememberCoroutineScope()
  val haptics = LocalHapticFeedback.current
  val currentSetRight by rememberUpdatedState(onSetRightButton)
  val currentRightClick by rememberUpdatedState(onRightClick)
  val currentPlayPause by rememberUpdatedState(onPlayPause)

  var isPressed by remember { mutableStateOf(false) }
  var pendingTapJob by remember { mutableStateOf<Job?>(null) }

  val cd = stringResource(R.string.cd_right_click_media)

  Surface(
    modifier =
      Modifier.size(size)
        .minimumInteractiveComponentSize()
        .testTag("right_click_button")
        .semantics {
          contentDescription = cd
          role = Role.Button
        }
        .pointerInput(Unit) {
          val doubleTapOrHoldMs = 220L

          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            isPressed = true

            // Second tap arrived within double-tap window -> cancel right-click & send Play/Pause
            val existingPending = pendingTapJob
            if (existingPending != null && existingPending.isActive) {
              existingPending.cancel()
              pendingTapJob = null
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              currentPlayPause()

              try {
                while (true) {
                  val event = awaitPointerEvent()
                  val change = event.changes.firstOrNull { it.id == down.id } ?: break
                  if (!change.pressed) {
                    change.consume()
                    break
                  }
                }
              } finally {
                isPressed = false
              }
              return@awaitEachGesture
            }

            // First press: start hold detector
            var holdingRight = false
            val holdJob =
              scope.launch {
                delay(doubleTapOrHoldMs)
                holdingRight = true
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                currentSetRight(true)
              }

            try {
              while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                  change.consume()
                  break
                }
              }
            } finally {
              holdJob.cancel()
              isPressed = false
              if (holdingRight) {
                currentSetRight(false)
              } else {
                // Quick release: schedule delayed right-click in case user double-taps
                pendingTapJob =
                  scope.launch {
                    delay(doubleTapOrHoldMs)
                    pendingTapJob = null
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentRightClick()
                  }
              }
            }
          }
        },
    shape = CircleShape,
    color =
      if (isPressed) MaterialTheme.colorScheme.primary
      else MaterialTheme.colorScheme.secondaryContainer,
    contentColor =
      if (isPressed) MaterialTheme.colorScheme.onPrimary
      else MaterialTheme.colorScheme.onSecondaryContainer,
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = HidIcons.RightClick,
        contentDescription = null,
        modifier = Modifier.size(24.dp),
      )
    }
  }
}

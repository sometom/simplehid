package com.example.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.R
import kotlin.math.hypot

class MouseControlView(
  context: Context,
  private val themeColors: ThemeColors,
  onMouseMove: (dx: Int, dy: Int) -> Unit,
  onSetLeftDrag: (down: Boolean) -> Unit,
  onLeftClick: () -> Unit,
  private val onScroll: (wheelV: Int, wheelH: Int) -> Unit,
  private val onSetRightButton: (down: Boolean) -> Unit,
  private val onRightClick: () -> Unit,
  private val onPlayPause: () -> Unit,
) : LinearLayout(context) {

  private val deviceNameView: TextView
  private val trackpadView: TrackpadView

  init {
    orientation = VERTICAL
    gravity = Gravity.CENTER_HORIZONTAL
    setBackgroundColor(themeColors.background)
    val hPad = dp(context, 16f)
    val vPad = dp(context, 8f)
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

    // Minimal top status bar: ONLY status dot + connected device's name
    val statusBar =
      LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        setPadding(dp(context, 8f), dp(context, 8f), dp(context, 8f), dp(context, 8f))
      }

    val dotSize = dp(context, 9f)
    val dotView =
      View(context).apply {
        layoutParams = LayoutParams(dotSize, dotSize).apply { marginEnd = dp(context, 10f) }
        contentDescription = context.getString(R.string.cd_connected_dot)
        background =
          GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(themeColors.statusConnected)
          }
      }

    deviceNameView =
      TextView(context).apply {
        tag = "connected_device_name"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setTextColor(themeColors.onSurface)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
      }

    statusBar.addView(dotView)
    statusBar.addView(deviceNameView)
    addView(statusBar)

    // Upper half: clean, text-free trackpad area
    trackpadView =
      TrackpadView(context, themeColors, onMouseMove, onSetLeftDrag, onLeftClick).apply {
        tag = "trackpad_surface"
        layoutParams =
          LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = dp(context, 6f)
            bottomMargin = dp(context, 14f)
          }
      }
    addView(trackpadView)

    // Lower half: compact 5-button thumb pad
    addView(buildThumbPad())
  }

  fun setDeviceName(name: String) {
    deviceNameView.text = name
  }

  private fun buildThumbPad(): LinearLayout {
    val btnSize = dp(context, 68f)
    val gap = dp(context, 12f)

    val pad =
      LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        layoutParams =
          LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(context, 8f)
          }
      }

    // Top: Scroll Up
    pad.addView(
      createScrollButton(
        IconDrawables.Kind.ARROW_UP,
        context.getString(R.string.cd_scroll_up),
        "scroll_up_button",
        btnSize,
        wheelV = 1,
        wheelH = 0,
      ).apply {
        layoutParams = LayoutParams(btnSize, btnSize).apply { bottomMargin = gap }
      }
    )

    // Middle row: Left Scroll, Center Right-Click / Play-Pause, Right Scroll
    val middleRow =
      LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        layoutParams =
          LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = gap
          }
      }

    middleRow.addView(
      createScrollButton(
        IconDrawables.Kind.ARROW_LEFT,
        context.getString(R.string.cd_scroll_left),
        "scroll_left_button",
        btnSize,
        wheelV = 0,
        wheelH = -1,
      ).apply {
        layoutParams = LayoutParams(btnSize, btnSize).apply { marginEnd = gap }
      }
    )

    middleRow.addView(
      createCenterButton(btnSize).apply {
        layoutParams = LayoutParams(btnSize, btnSize).apply { marginEnd = gap }
      }
    )

    middleRow.addView(
      createScrollButton(
        IconDrawables.Kind.ARROW_RIGHT,
        context.getString(R.string.cd_scroll_right),
        "scroll_right_button",
        btnSize,
        wheelV = 0,
        wheelH = 1,
      )
    )
    pad.addView(middleRow)

    // Bottom: Scroll Down
    pad.addView(
      createScrollButton(
        IconDrawables.Kind.ARROW_DOWN,
        context.getString(R.string.cd_scroll_down),
        "scroll_down_button",
        btnSize,
        wheelV = -1,
        wheelH = 0,
      )
    )

    return pad
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun createScrollButton(
    iconKind: IconDrawables.Kind,
    cd: String,
    tagName: String,
    sizePx: Int,
    wheelV: Int,
    wheelH: Int,
  ): View {
    val idleBg = roundedShape(context, themeColors.surfaceContainerHigh, 20f)
    val pressedBg = roundedShape(context, themeColors.primaryContainer, 20f)

    val container =
      FrameLayout(context).apply {
        tag = tagName
        contentDescription = cd
        layoutParams = LayoutParams(sizePx, sizePx)
        background = idleBg
      }

    val iconSz = dp(context, 26f)
    val iconView =
      ImageView(context).apply {
        layoutParams = FrameLayout.LayoutParams(iconSz, iconSz, Gravity.CENTER)
        setImageDrawable(IconDrawables.create(iconKind, themeColors.onSurface, iconSz))
      }
    container.addView(iconView)

    val handler = Handler(Looper.getMainLooper())
    val repeatTask =
      object : Runnable {
        override fun run() {
          onScroll(wheelV, wheelH)
          handler.postDelayed(this, 65L)
        }
      }

    container.setOnTouchListener { v, event ->
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          v.background = pressedBg
          iconView.setImageDrawable(
            IconDrawables.create(iconKind, themeColors.onPrimaryContainer, iconSz)
          )
          v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
          onScroll(wheelV, wheelH)
          handler.removeCallbacks(repeatTask)
          handler.postDelayed(repeatTask, 300L)
          true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          handler.removeCallbacks(repeatTask)
          v.background = idleBg
          iconView.setImageDrawable(IconDrawables.create(iconKind, themeColors.onSurface, iconSz))
          true
        }
        else -> true
      }
    }
    return container
  }

  @SuppressLint("ClickableViewAccessibility")
  private fun createCenterButton(sizePx: Int): View {
    val idleBg =
      GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(themeColors.secondaryContainer)
      }
    val pressedBg =
      GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(themeColors.primary)
      }

    val container =
      FrameLayout(context).apply {
        tag = "right_click_button"
        contentDescription = context.getString(R.string.cd_right_click_media)
        layoutParams = LayoutParams(sizePx, sizePx)
        background = idleBg
      }

    val iconSz = dp(context, 24f)
    val iconView =
      ImageView(context).apply {
        layoutParams = FrameLayout.LayoutParams(iconSz, iconSz, Gravity.CENTER)
        setImageDrawable(
          IconDrawables.create(IconDrawables.Kind.RIGHT_CLICK, themeColors.onSecondaryContainer, iconSz)
        )
      }
    container.addView(iconView)

    val handler = Handler(Looper.getMainLooper())
    val doubleTapOrHoldMs = 220L
    var holdingRight = false
    var ignoringSecondUp = false
    var pendingTapRunnable: Runnable? = null

    val holdRunnable = Runnable {
      holdingRight = true
      container.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
      onSetRightButton(true)
    }

    container.setOnTouchListener { v, event ->
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          v.background = pressedBg
          iconView.setImageDrawable(
            IconDrawables.create(IconDrawables.Kind.RIGHT_CLICK, themeColors.onPrimary, iconSz)
          )

          val pending = pendingTapRunnable
          if (pending != null) {
            // Double-tap within window: cancel right-click and immediately send Play/Pause
            handler.removeCallbacks(pending)
            pendingTapRunnable = null
            ignoringSecondUp = true
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onPlayPause()
          } else {
            ignoringSecondUp = false
            holdingRight = false
            handler.postDelayed(holdRunnable, doubleTapOrHoldMs)
          }
          true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          handler.removeCallbacks(holdRunnable)
          v.background = idleBg
          iconView.setImageDrawable(
            IconDrawables.create(IconDrawables.Kind.RIGHT_CLICK, themeColors.onSecondaryContainer, iconSz)
          )

          if (ignoringSecondUp) {
            ignoringSecondUp = false
          } else if (holdingRight) {
            holdingRight = false
            onSetRightButton(false)
          } else if (event.actionMasked == MotionEvent.ACTION_UP) {
            val tapTask = Runnable {
              pendingTapRunnable = null
              v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
              onRightClick()
            }
            pendingTapRunnable = tapTask
            handler.postDelayed(tapTask, doubleTapOrHoldMs)
          }
          true
        }
        else -> true
      }
    }
    return container
  }

  /**
   * Custom native Canvas trackpad:
   * - Subtle static dot grid cached as a single FloatArray (drawPoints)
   * - Brief 170ms tap flash (0% CPU/GPU when idle)
   * - Border highlight when dragging
   * - 60Hz paced mouse reporting active only while finger is touching, zero cursor jump
   */
  private class TrackpadView(
    context: Context,
    private val themeColors: ThemeColors,
    private val onMouseMove: (dx: Int, dy: Int) -> Unit,
    private val onSetLeftDrag: (down: Boolean) -> Unit,
    private val onLeftClick: () -> Unit,
  ) : View(context) {

    private val cornerRadiusPx = dpF(context, 24f)
    private val idleStrokePx = dpF(context, 1f)
    private val dragStrokePx = dpF(context, 2.5f)
    private val touchSlopPx = dpF(context, 8f)
    private val flashRadiusPx = dpF(context, 54f)
    private val density = context.resources.displayMetrics.density

    private val bgPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = themeColors.surfaceContainerLow
        style = Paint.Style.FILL
      }
    private val borderPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
      }
    private val dotPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(themeColors.onSurfaceVariant, 0.18f)
        strokeWidth = dpF(context, 2.5f)
        strokeCap = Paint.Cap.ROUND
      }
    private val flashPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = themeColors.primary
        style = Paint.Style.FILL
      }

    private val boundsRect = RectF()
    private val clipPath = Path()
    private var dotPoints = FloatArray(0)

    private var isDragging = false
    private var flashCenterX = 0f
    private var flashCenterY = 0f
    private var flashAlpha = 0f
    private var flashAnimator: ValueAnimator? = null

    private val handler = Handler(Looper.getMainLooper())
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var movedBeyondSlop = false
    private var accumDx = 0f
    private var accumDy = 0f

    private val flushTask =
      object : Runnable {
        override fun run() {
          flushAccumulatedDelta()
          handler.postDelayed(this, 16L)
        }
      }

    private val longPressTask = Runnable {
      if (!movedBeyondSlop && activePointerId != MotionEvent.INVALID_POINTER_ID) {
        isDragging = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onSetLeftDrag(true)
        invalidate()
      }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
      super.onSizeChanged(w, h, oldw, oldh)
      boundsRect.set(dragStrokePx * 0.5f, dragStrokePx * 0.5f, w - dragStrokePx * 0.5f, h - dragStrokePx * 0.5f)
      clipPath.reset()
      clipPath.addRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

      val spacing = dpF(context, 24f)
      val cols = (w / spacing).toInt().coerceAtLeast(1)
      val rows = (h / spacing).toInt().coerceAtLeast(1)
      val startX = (w - (cols - 1) * spacing) * 0.5f
      val startY = (h - (rows - 1) * spacing) * 0.5f
      val pts = FloatArray(cols * rows * 2)
      var idx = 0
      for (r in 0 until rows) {
        val y = startY + r * spacing
        for (c in 0 until cols) {
          pts[idx++] = startX + c * spacing
          pts[idx++] = y
        }
      }
      dotPoints = pts
    }

    override fun onDraw(canvas: Canvas) {
      canvas.drawRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, bgPaint)

      canvas.save()
      canvas.clipPath(clipPath)
      if (dotPoints.isNotEmpty()) {
        canvas.drawPoints(dotPoints, dotPaint)
      }
      if (flashAlpha > 0.005f) {
        flashPaint.alpha = (flashAlpha * 255f).toInt()
        canvas.drawCircle(flashCenterX, flashCenterY, flashRadiusPx, flashPaint)
      }
      canvas.restore()

      borderPaint.color = if (isDragging) themeColors.primary else themeColors.outlineVariant
      borderPaint.strokeWidth = if (isDragging) dragStrokePx else idleStrokePx
      canvas.drawRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, borderPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
      when (event.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
          activePointerId = event.getPointerId(0)
          downX = event.x
          downY = event.y
          lastX = downX
          lastY = downY
          movedBeyondSlop = false
          isDragging = false
          accumDx = 0f
          accumDy = 0f

          handler.removeCallbacks(flushTask)
          handler.removeCallbacks(longPressTask)
          handler.postDelayed(flushTask, 16L)
          handler.postDelayed(longPressTask, 360L)
          return true
        }

        MotionEvent.ACTION_MOVE -> {
          val index = event.findPointerIndex(activePointerId)
          if (index < 0) return true

          val cx = event.getX(index)
          val cy = event.getY(index)
          val rawDx = cx - lastX
          val rawDy = cy - lastY
          lastX = cx
          lastY = cy

          if (!movedBeyondSlop) {
            if (hypot(cx - downX, cy - downY) > touchSlopPx) {
              movedBeyondSlop = true
              handler.removeCallbacks(longPressTask)
            }
          }

          if (movedBeyondSlop || isDragging) {
            val dpX = rawDx / density
            val dpY = rawDy / density
            val distDp = hypot(dpX, dpY)
            val accel = (1.0f + distDp * 0.045f).coerceAtMost(2.6f)
            val gain = 1.55f * accel
            accumDx += dpX * gain
            accumDy += dpY * gain
          }
          return true
        }

        MotionEvent.ACTION_POINTER_UP -> {
          val pointerIndex = event.actionIndex
          val pointerId = event.getPointerId(pointerIndex)
          if (pointerId == activePointerId) {
            // Active finger lifted: end gesture cleanly without jumping to another finger
            finishTouchGesture(isCancel = false)
          }
          return true
        }

        MotionEvent.ACTION_UP -> {
          finishTouchGesture(isCancel = false)
          return true
        }

        MotionEvent.ACTION_CANCEL -> {
          finishTouchGesture(isCancel = true)
          return true
        }
      }
      return super.onTouchEvent(event)
    }

    private fun finishTouchGesture(isCancel: Boolean) {
      if (activePointerId == MotionEvent.INVALID_POINTER_ID) return
      activePointerId = MotionEvent.INVALID_POINTER_ID
      handler.removeCallbacks(longPressTask)
      handler.removeCallbacks(flushTask)
      flushAccumulatedDelta()
      accumDx = 0f
      accumDy = 0f

      if (isDragging) {
        isDragging = false
        onSetLeftDrag(false)
        invalidate()
      } else if (!isCancel && !movedBeyondSlop) {
        triggerTapFlash(downX, downY)
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        onLeftClick()
      }
    }

    private fun flushAccumulatedDelta() {
      val sx = accumDx.toInt().coerceIn(-127, 127)
      val sy = accumDy.toInt().coerceIn(-127, 127)
      if (sx != 0 || sy != 0) {
        accumDx -= sx
        accumDy -= sy
        onMouseMove(sx, sy)
      }
    }

    private fun triggerTapFlash(x: Float, y: Float) {
      flashCenterX = x
      flashCenterY = y
      flashAnimator?.cancel()
      flashAnimator =
        ValueAnimator.ofFloat(0.28f, 0f).apply {
          duration = 170L
          addUpdateListener {
            flashAlpha = it.animatedValue as Float
            invalidate()
          }
          start()
        }
    }
  }
}

package com.example.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/**
 * Lightweight programmatic Canvas drawables so SimpleHID needs zero icon-pack libraries or extra XMLs.
 */
object IconDrawables {

  enum class Kind {
    COMPUTER,
    PHONE,
    MEDIA,
    BLUETOOTH,
    SETTINGS,
    ARROW_UP,
    ARROW_DOWN,
    ARROW_LEFT,
    ARROW_RIGHT,
    RIGHT_CLICK,
  }

  fun create(kind: Kind, color: Int, sizePx: Int): Drawable =
    VectorCanvasDrawable(kind, color, sizePx)

  private class VectorCanvasDrawable(
    private val kind: Kind,
    private val color: Int,
    private val sizePx: Int,
  ) : Drawable() {

    private val strokePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = this@VectorCanvasDrawable.color
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
      }

    private val fillPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = this@VectorCanvasDrawable.color
        style = Paint.Style.FILL
      }

    private val path = Path()
    private val rect = RectF()

    override fun getIntrinsicWidth(): Int = sizePx

    override fun getIntrinsicHeight(): Int = sizePx

    override fun draw(canvas: Canvas) {
      val b = bounds
      val w = b.width().toFloat()
      val h = b.height().toFloat()
      if (w <= 0f || h <= 0f) return

      val s = minOf(w, h) / 24f
      canvas.save()
      canvas.translate(b.left.toFloat(), b.top.toFloat())
      canvas.scale(s, s)

      when (kind) {
        Kind.COMPUTER -> drawComputer(canvas)
        Kind.PHONE -> drawPhone(canvas)
        Kind.MEDIA -> drawMedia(canvas)
        Kind.BLUETOOTH -> drawBluetooth(canvas)
        Kind.SETTINGS -> drawSettings(canvas)
        Kind.ARROW_UP -> drawArrow(canvas, 0f)
        Kind.ARROW_RIGHT -> drawArrow(canvas, 90f)
        Kind.ARROW_DOWN -> drawArrow(canvas, 180f)
        Kind.ARROW_LEFT -> drawArrow(canvas, 270f)
        Kind.RIGHT_CLICK -> drawRightClick(canvas)
      }
      canvas.restore()
    }

    private fun drawComputer(canvas: Canvas) {
      strokePaint.strokeWidth = 1.8f
      rect.set(3.5f, 4.5f, 20.5f, 16.5f)
      canvas.drawRoundRect(rect, 1.8f, 1.8f, strokePaint)
      canvas.drawLine(1.5f, 19.2f, 22.5f, 19.2f, strokePaint)
    }

    private fun drawPhone(canvas: Canvas) {
      strokePaint.strokeWidth = 1.8f
      rect.set(6.5f, 2.5f, 17.5f, 21.5f)
      canvas.drawRoundRect(rect, 2.2f, 2.2f, strokePaint)
      canvas.drawCircle(12f, 18.8f, 0.9f, fillPaint)
    }

    private fun drawMedia(canvas: Canvas) {
      strokePaint.strokeWidth = 1.8f
      rect.set(2.5f, 4f, 21.5f, 17.5f)
      canvas.drawRoundRect(rect, 2f, 2f, strokePaint)
      canvas.drawLine(8.5f, 20.2f, 15.5f, 20.2f, strokePaint)
    }

    private fun drawBluetooth(canvas: Canvas) {
      strokePaint.strokeWidth = 2f
      path.reset()
      path.moveTo(7f, 7f)
      path.lineTo(17f, 17f)
      path.lineTo(12f, 21.5f)
      path.lineTo(12f, 2.5f)
      path.lineTo(17f, 7f)
      path.lineTo(7f, 17f)
      canvas.drawPath(path, strokePaint)
    }

    private fun drawSettings(canvas: Canvas) {
      strokePaint.strokeWidth = 1.9f
      canvas.drawCircle(12f, 12f, 3.3f, strokePaint)
      for (i in 0 until 8) {
        canvas.save()
        canvas.rotate(i * 45f, 12f, 12f)
        canvas.drawLine(12f, 3.2f, 12f, 5.5f, strokePaint)
        canvas.restore()
      }
      canvas.drawCircle(12f, 12f, 6.8f, strokePaint)
    }

    private fun drawArrow(canvas: Canvas, degrees: Float) {
      strokePaint.strokeWidth = 2.6f
      canvas.save()
      canvas.rotate(degrees, 12f, 12f)
      path.reset()
      path.moveTo(6.5f, 14.5f)
      path.lineTo(12f, 9f)
      path.lineTo(17.5f, 14.5f)
      canvas.drawPath(path, strokePaint)
      canvas.restore()
    }

    private fun drawRightClick(canvas: Canvas) {
      strokePaint.strokeWidth = 1.8f
      rect.set(6f, 3f, 18f, 21f)
      canvas.drawRoundRect(rect, 6f, 6f, strokePaint)
      canvas.drawLine(6f, 10.2f, 18f, 10.2f, strokePaint)
      canvas.drawLine(12f, 3f, 12f, 10.2f, strokePaint)
      // Fill right mouse button quadrant
      path.reset()
      rect.set(12.2f, 3.2f, 17.8f, 10f)
      path.addRoundRect(rect, floatArrayOf(0f, 0f, 5.5f, 5.5f, 0f, 0f, 0f, 0f), Path.Direction.CW)
      canvas.drawPath(path, fillPaint)
    }

    override fun setAlpha(alpha: Int) {
      strokePaint.alpha = alpha
      fillPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
      strokePaint.colorFilter = colorFilter
      fillPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
  }
}

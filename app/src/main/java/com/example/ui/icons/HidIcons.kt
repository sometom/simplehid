package com.example.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight inline vector icons so SimpleHID needs zero icon-pack library dependencies.
 */
object HidIcons {
  val Computer: ImageVector by lazy {
    ImageVector.Builder("Computer", 24.dp, 24.dp, 24f, 24f).apply {
      path(fill = SolidColor(Color.Black)) {
        // Laptop / monitor screen + base
        moveTo(20f, 18f)
        curveTo(21.1f, 18f, 22f, 17.1f, 22f, 16f)
        verticalLineTo(6f)
        curveTo(22f, 4.9f, 21.1f, 4f, 20f, 4f)
        horizontalLineTo(4f)
        curveTo(2.9f, 4f, 2f, 4.9f, 2f, 6f)
        verticalLineTo(16f)
        curveTo(2f, 17.1f, 2.9f, 18f, 4f, 18f)
        horizontalLineTo(1f)
        curveTo(0.45f, 18f, 0f, 18.45f, 0f, 19f)
        reflectiveCurveTo(0.45f, 20f, 1f, 20f)
        horizontalLineTo(23f)
        curveTo(23.55f, 20f, 24f, 19.55f, 24f, 19f)
        reflectiveCurveTo(23.55f, 18f, 23f, 18f)
        horizontalLineTo(20f)
        close()
        moveTo(4f, 6f)
        horizontalLineTo(20f)
        verticalLineTo(16f)
        horizontalLineTo(4f)
        verticalLineTo(6f)
        close()
      }
    }.build()
  }

  val Phone: ImageVector by lazy {
    ImageVector.Builder("Phone", 24.dp, 24.dp, 24f, 24f).apply {
      path(fill = SolidColor(Color.Black)) {
        moveTo(17f, 1.01f)
        lineTo(7f, 1f)
        curveTo(5.9f, 1f, 5f, 1.9f, 5f, 3f)
        verticalLineTo(21f)
        curveTo(5f, 22.1f, 5.9f, 23f, 7f, 23f)
        horizontalLineTo(17f)
        curveTo(18.1f, 23f, 19f, 22.1f, 19f, 21f)
        verticalLineTo(3f)
        curveTo(19f, 1.9f, 18.1f, 1.01f, 17f, 1.01f)
        close()
        moveTo(17f, 19f)
        horizontalLineTo(7f)
        verticalLineTo(5f)
        horizontalLineTo(17f)
        verticalLineTo(19f)
        close()
      }
    }.build()
  }

  val MediaDevice: ImageVector by lazy {
    ImageVector.Builder("MediaDevice", 24.dp, 24.dp, 24f, 24f).apply {
      path(fill = SolidColor(Color.Black)) {
        moveTo(21f, 3f)
        horizontalLineTo(3f)
        curveTo(1.9f, 3f, 1f, 3.9f, 1f, 5f)
        verticalLineTo(17f)
        curveTo(1f, 18.1f, 1.9f, 19f, 3f, 19f)
        horizontalLineTo(8f)
        verticalLineTo(21f)
        horizontalLineTo(16f)
        verticalLineTo(19f)
        horizontalLineTo(21f)
        curveTo(22.1f, 19f, 22.99f, 18.1f, 22.99f, 17f)
        lineTo(23f, 5f)
        curveTo(23f, 3.9f, 22.1f, 3f, 21f, 3f)
        close()
        moveTo(21f, 17f)
        horizontalLineTo(3f)
        verticalLineTo(5f)
        horizontalLineTo(21f)
        verticalLineTo(17f)
        close()
      }
    }.build()
  }

  val Bluetooth: ImageVector by lazy {
    ImageVector.Builder("Bluetooth", 24.dp, 24.dp, 24f, 24f).apply {
      path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
      ) {
        moveTo(6.5f, 6.5f)
        lineTo(17.5f, 17.5f)
        lineTo(12f, 22f)
        verticalLineTo(2f)
        lineTo(17.5f, 6.5f)
        lineTo(6.5f, 17.5f)
      }
    }.build()
  }

  val Settings: ImageVector by lazy {
    ImageVector.Builder("Settings", 24.dp, 24.dp, 24f, 24f).apply {
      path(fill = SolidColor(Color.Black)) {
        moveTo(19.14f, 12.94f)
        curveTo(19.18f, 12.64f, 19.2f, 12.33f, 19.2f, 12f)
        reflectiveCurveTo(19.18f, 11.36f, 19.14f, 11.06f)
        lineTo(21.17f, 9.48f)
        curveTo(21.35f, 9.34f, 21.4f, 9.08f, 21.28f, 8.87f)
        lineTo(19.36f, 5.55f)
        curveTo(19.24f, 5.34f, 18.99f, 5.26f, 18.77f, 5.34f)
        lineTo(16.38f, 6.3f)
        curveTo(15.88f, 5.92f, 15.34f, 5.6f, 14.76f, 5.36f)
        lineTo(14.4f, 2.82f)
        curveTo(14.37f, 2.59f, 14.17f, 2.42f, 13.93f, 2.42f)
        horizontalLineTo(10.09f)
        curveTo(9.85f, 2.42f, 9.65f, 2.59f, 9.62f, 2.82f)
        lineTo(9.26f, 5.36f)
        curveTo(8.68f, 5.6f, 8.14f, 5.92f, 7.64f, 6.3f)
        lineTo(5.25f, 5.34f)
        curveTo(5.03f, 5.25f, 4.78f, 5.34f, 4.66f, 5.55f)
        lineTo(2.74f, 8.87f)
        curveTo(2.62f, 9.08f, 2.67f, 9.34f, 2.85f, 9.48f)
        lineTo(4.88f, 11.06f)
        curveTo(4.84f, 11.36f, 4.82f, 11.67f, 4.82f, 12f)
        reflectiveCurveTo(4.84f, 12.64f, 4.88f, 12.94f)
        lineTo(2.85f, 14.52f)
        curveTo(2.67f, 14.66f, 2.62f, 14.92f, 2.74f, 15.13f)
        lineTo(4.66f, 18.45f)
        curveTo(4.78f, 18.66f, 5.03f, 18.74f, 5.25f, 18.66f)
        lineTo(7.64f, 17.7f)
        curveTo(8.14f, 18.08f, 8.68f, 18.4f, 9.26f, 18.64f)
        lineTo(9.62f, 21.18f)
        curveTo(9.65f, 21.41f, 9.85f, 21.58f, 10.09f, 21.58f)
        horizontalLineTo(13.93f)
        curveTo(14.17f, 21.58f, 14.37f, 21.41f, 14.4f, 21.18f)
        lineTo(14.76f, 18.64f)
        curveTo(15.34f, 18.4f, 15.88f, 18.08f, 16.38f, 17.7f)
        lineTo(18.77f, 18.66f)
        curveTo(18.99f, 18.75f, 19.24f, 18.66f, 19.36f, 18.45f)
        lineTo(21.28f, 15.13f)
        curveTo(21.4f, 14.92f, 21.35f, 14.66f, 21.17f, 14.52f)
        lineTo(19.14f, 12.94f)
        close()
        moveTo(12.01f, 15.6f)
        curveTo(10.02f, 15.6f, 8.41f, 13.99f, 8.41f, 12f)
        reflectiveCurveTo(10.02f, 8.4f, 12.01f, 8.4f)
        reflectiveCurveTo(15.61f, 10.01f, 15.61f, 12f)
        reflectiveCurveTo(14f, 15.6f, 12.01f, 15.6f)
        close()
      }
    }.build()
  }

  val ArrowUp: ImageVector by lazy {
    ImageVector.Builder("ArrowUp", 24.dp, 24.dp, 24f, 24f).apply {
      path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2.5f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
      ) {
        moveTo(6f, 15f)
        lineTo(12f, 9f)
        lineTo(18f, 15f)
      }
    }.build()
  }

  val ArrowDown: ImageVector by lazy {
    ImageVector.Builder("ArrowDown", 24.dp, 24.dp, 24f, 24f).apply {
      path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2.5f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
      ) {
        moveTo(6f, 9f)
        lineTo(12f, 15f)
        lineTo(18f, 9f)
      }
    }.build()
  }

  val ArrowLeft: ImageVector by lazy {
    ImageVector.Builder("ArrowLeft", 24.dp, 24.dp, 24f, 24f).apply {
      path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2.5f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
      ) {
        moveTo(15f, 6f)
        lineTo(9f, 12f)
        lineTo(15f, 18f)
      }
    }.build()
  }

  val ArrowRight: ImageVector by lazy {
    ImageVector.Builder("ArrowRight", 24.dp, 24.dp, 24f, 24f).apply {
      path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2.5f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
      ) {
        moveTo(9f, 6f)
        lineTo(15f, 12f)
        lineTo(9f, 18f)
      }
    }.build()
  }

  /**
   * Minimal mouse outline with right button filled — visually communicates right-click with zero text.
   */
  val RightClick: ImageVector by lazy {
    ImageVector.Builder("RightClick", 24.dp, 24.dp, 24f, 24f).apply {
      // Mouse body outline
      path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
      ) {
        moveTo(12f, 3f)
        curveTo(8.7f, 3f, 6f, 5.7f, 6f, 9f)
        verticalLineTo(15f)
        curveTo(6f, 18.3f, 8.7f, 21f, 12f, 21f)
        reflectiveCurveTo(18f, 18.3f, 18f, 15f)
        verticalLineTo(9f)
        curveTo(18f, 5.7f, 15.3f, 3f, 12f, 3f)
        close()
        moveTo(6f, 10f)
        horizontalLineTo(18f)
        moveTo(12f, 3f)
        verticalLineTo(10f)
      }
      // Filled right mouse button quadrant
      path(fill = SolidColor(Color.Black)) {
        moveTo(12.8f, 3.8f)
        curveTo(15.3f, 4.1f, 17.2f, 6.2f, 17.2f, 9.2f)
        horizontalLineTo(12.8f)
        verticalLineTo(3.8f)
        close()
      }
    }.build()
  }
}

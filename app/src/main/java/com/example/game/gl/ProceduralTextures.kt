package com.example.game.gl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.opengl.GLES20
import android.opengl.GLUtils
import kotlin.random.Random

/**
 * Generates procedural bitmap textures for asphalt road, checkered finish banner,
 * and animal fur grain.
 */
object ProceduralTextures {

  private fun uploadBitmap(bitmap: Bitmap, repeatX: Boolean, repeatY: Boolean): Int {
    val ids = IntArray(1)
    GLES20.glGenTextures(1, ids, 0)
    val id = ids[0]
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
    GLES20.glTexParameteri(
      GLES20.GL_TEXTURE_2D,
      GLES20.GL_TEXTURE_WRAP_S,
      if (repeatX) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
    )
    GLES20.glTexParameteri(
      GLES20.GL_TEXTURE_2D,
      GLES20.GL_TEXTURE_WRAP_T,
      if (repeatY) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
    )
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
    GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
    bitmap.recycle()
    return id
  }

  fun createRoadTexture(): Int {
    val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint()
    // Base asphalt
    p.color = Color.rgb(0x80, 0x7D, 0x82)
    c.drawRect(0f, 0f, 512f, 512f, p)

    // Grain noise
    val rng = Random(42)
    for (i in 0 until 7500) {
      val v = 108 + rng.nextInt(42)
      p.color = Color.rgb(v, v, v + 4)
      val x = rng.nextInt(512).toFloat()
      val y = rng.nextInt(512).toFloat()
      c.drawRect(x, y, x + 2.5f, y + 2.5f, p)
    }

    // Alternating red/white kerbs along both edges
    for (i in 0 until 8) {
      p.color = if (i % 2 == 0) Color.rgb(0xD0, 0x26, 0x2A) else Color.rgb(0xF5, 0xF2, 0xEA)
      val y = i * 64f
      c.drawRect(0f, y, 24f, y + 64f, p)
      c.drawRect(488f, y, 512f, y + 64f, p)
    }

    // White solid edge lines + dashed lane lines
    p.color = Color.WHITE
    c.drawRect(30f, 0f, 39f, 512f, p)
    c.drawRect(473f, 0f, 482f, 512f, p)
    c.drawRect(130f, 0f, 139f, 260f, p)
    c.drawRect(373f, 0f, 382f, 260f, p)

    // Double yellow center lines
    p.color = Color.rgb(0xFF, 0xC4, 0x00)
    c.drawRect(222f, 0f, 231f, 512f, p)
    c.drawRect(281f, 0f, 290f, 512f, p)

    return uploadBitmap(bmp, repeatX = false, repeatY = true)
  }

  fun createCheckeredTexture(): Int {
    val bmp = Bitmap.createBitmap(160, 20, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint()
    for (i in 0 until 32) {
      val row = if (i > 15) 1 else 0
      val col = i % 16
      p.color = if ((col + row) % 2 == 0) Color.WHITE else Color.rgb(0x11, 0x11, 0x11)
      c.drawRect(col * 10f, row * 10f, (col + 1) * 10f, (row + 1) * 10f, p)
    }
    return uploadBitmap(bmp, repeatX = false, repeatY = false)
  }

  fun createFurGrainTexture(): Int {
    val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val p = Paint()
    p.color = Color.rgb(0xDD, 0xDD, 0xDD)
    c.drawRect(0f, 0f, 128f, 128f, p)
    val rng = Random(99)
    for (i in 0 until 2400) {
      val v = 138 + rng.nextInt(117)
      p.color = Color.rgb(v, v, v)
      val x = rng.nextInt(128).toFloat()
      val y = rng.nextInt(128).toFloat()
      c.drawRect(x, y, x + 1.4f, y + 4.5f, p)
    }
    return uploadBitmap(bmp, repeatX = true, repeatY = true)
  }
}

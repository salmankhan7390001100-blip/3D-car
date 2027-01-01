package com.example.game.gl

import android.graphics.Bitmap
import android.graphics.Color
import android.opengl.GLES20
import android.opengl.GLUtils
import kotlin.random.Random

/**
 * Generates fast procedural textures directly via IntArray pixel buffers
 * (orders of magnitude faster than Canvas.drawRect loops during GL startup).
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
    val size = 256
    val pixels = IntArray(size * size)
    val rng = Random(42)

    // Base grainy asphalt
    for (i in pixels.indices) {
      val v = 114 + rng.nextInt(32)
      pixels[i] = Color.rgb(v, v, v + 4)
    }

    val kerbRed = Color.rgb(0xD0, 0x26, 0x2A)
    val kerbWhite = Color.rgb(0xF5, 0xF2, 0xEA)
    val white = Color.WHITE
    val yellow = Color.rgb(0xFF, 0xC4, 0x00)

    for (y in 0 until size) {
      val row = y * size
      val kerbCol = if ((y / 32) % 2 == 0) kerbRed else kerbWhite
      // Red/white kerbs along both edges
      for (x in 0 until 12) pixels[row + x] = kerbCol
      for (x in 244 until 256) pixels[row + x] = kerbCol

      // Solid white outer lane lines
      for (x in 15 until 20) pixels[row + x] = white
      for (x in 236 until 241) pixels[row + x] = white

      // Dashed inner lane lines
      if (y < 130) {
        for (x in 65 until 70) pixels[row + x] = white
        for (x in 186 until 191) pixels[row + x] = white
      }

      // Double yellow center lines
      for (x in 111 until 116) pixels[row + x] = yellow
      for (x in 140 until 145) pixels[row + x] = yellow
    }

    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    bmp.setPixels(pixels, 0, size, 0, 0, size, size)
    return uploadBitmap(bmp, repeatX = false, repeatY = true)
  }

  fun createCheckeredTexture(): Int {
    val w = 160
    val h = 20
    val pixels = IntArray(w * h)
    val black = Color.rgb(0x11, 0x11, 0x11)
    for (y in 0 until h) {
      val rowTile = y / 10
      val rowOffset = y * w
      for (x in 0 until w) {
        val colTile = x / 10
        pixels[rowOffset + x] = if ((colTile + rowTile) % 2 == 0) Color.WHITE else black
      }
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(pixels, 0, w, 0, 0, w, h)
    return uploadBitmap(bmp, repeatX = false, repeatY = false)
  }

  fun createFurGrainTexture(): Int {
    val size = 64
    val pixels = IntArray(size * size)
    val rng = Random(99)
    for (y in 0 until size) {
      val rowOffset = y * size
      for (x in 0 until size) {
        val v = if (y % 2 == 0) 170 + rng.nextInt(70) else 195 + rng.nextInt(55)
        pixels[rowOffset + x] = Color.rgb(v, v, v)
      }
    }
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    bmp.setPixels(pixels, 0, size, 0, 0, size, size)
    return uploadBitmap(bmp, repeatX = true, repeatY = true)
  }
}

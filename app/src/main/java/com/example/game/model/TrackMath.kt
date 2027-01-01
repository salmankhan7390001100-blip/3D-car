package com.example.game.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

/**
 * Exact mathematical track & terrain definition matching Rohi Rally.
 */
object TrackMath {
  const val START_Z = 10f
  const val RACE_LENGTH = 6000f
  const val FINISH_Z = 6010f
  const val MAX_SPEED = 42f
  const val OFFROAD_MAX_SPEED = 18f
  const val ROAD_HALF_WIDTH = 9.0f
  const val SHOULDER_HALF_WIDTH = 9.5f
  const val MEDIAN_HALF_WIDTH = 1.95f

  private val controlPoints = floatArrayOf(
    0f, 0f, 40f, 40f, -30f, -30f, 25f, -35f,
    0f, 45f, 45f, -40f, 10f, -25f, 30f, 0f, 0f
  )

  fun road(z: Float): Float {
    val u = max(0f, z) / 200f
    val i = floor(u).toInt() % 16
    val f = u - floor(u)
    val smooth = f * f * (3f - 2f * f)
    return controlPoints[i] + (controlPoints[i + 1] - controlPoints[i]) * smooth
  }

  fun roadYaw(z: Float): Float {
    val slope = (road(z + 1f) - road(z - 1f)) * 0.5f
    return atan(slope)
  }

  /** 0 = Rohi desert, 1 = Jungle */
  fun zone(z: Float): Int {
    return (floor(max(0f, z) / 500f).toInt()) % 2
  }

  fun isJungle(z: Float): Boolean = zone(z) != 0

  fun height(x: Float, z: Float): Float {
    val dist = abs(x - road(z)) - 11f
    if (dist <= 0f) return 0f
    return dist * 0.09f * (1f + sin(x / 11f + z / 17f))
  }

  fun isWet(x: Float, z: Float): Boolean {
    val mod = ((z % 230f) + 230f) % 230f
    return mod > 160f && mod < 185f && abs(x - road(z)) < 9f
  }

  fun isRoadWetZ(z: Float): Boolean {
    val mod = ((z % 230f) + 230f) % 230f
    return mod > 160f && mod < 185f
  }

  fun rnd(k: Int): Float {
    val v = abs(sin(k * 91.7) * 4375.8)
    return (v - floor(v)).toFloat()
  }

  fun wrapAngle(angle: Float): Float {
    var a = angle
    val twoPi = (2.0 * PI).toFloat()
    while (a > PI) a -= twoPi
    while (a < -PI) a += twoPi
    return a
  }
}

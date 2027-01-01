package com.example.game

import com.example.game.audio.RallyAudioEngine
import com.example.game.model.CameraMode
import com.example.game.model.GamePhase
import com.example.game.model.HudSnapshot
import com.example.game.model.InputState
import com.example.game.model.TrackMath
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class AnimalInstance(val speciesIndex: Int) {
  var k: Int = -1
  var px: Float = 0f
  var py: Float = 0f
  var pz: Float = 0f
  var yaw: Float = 0f
  var yawInitialized: Boolean = false
  var off: Float = 0f
  var up: Float = 0f
  var alarm: Boolean = false
  var walk: Boolean = false
  var neckYaw: Float = 0f
  var neckSway: Float = 0f
  var legSwing: Float = 0f
}

class ParticleInstance {
  var active: Boolean = false
  var x: Float = 0f
  var y: Float = 0f
  var z: Float = 0f
  var vx: Float = 0f
  var vy: Float = 0f
  var vz: Float = 0f
  var life: Float = 0f
  var r: Float = 1f
  var g: Float = 1f
  var b: Float = 1f
  var scale: Float = 1f
}

class SkidMarkInstance {
  var visible: Boolean = false
  var x: Float = 0f
  var y: Float = 0f
  var z: Float = 0f
  var yaw: Float = 0f
}

class ScratchDecal(
  val x: Float,
  val y: Float,
  val z: Float,
  val rxDeg: Float,
  val scaleZ: Float,
)

/**
 * Pure Kotlin simulation core for Rohi Rally.
 * Runs inside the GL render loop with clamped dt for silky smooth 60 FPS physics.
 */
class RallySimulation(
  val input: InputState,
  val audio: RallyAudioEngine,
  private val onBestTimeUpdated: (Float) -> Unit,
  private val onCrashHaptic: () -> Unit,
) {
  var phase: GamePhase = GamePhase.TITLE
    private set

  // Player car state
  var x: Float = 4.5f
  var y: Float = 0f
  var z: Float = TrackMath.START_Z
  var v: Float = 0f
  var vy: Float = 0f
  var h: Float = 0f
  var carPitchRad: Float = 0f
  var carRollRad: Float = 0f
  var wheelSpinRad: Float = 0f
  var hp: Float = 100f
  var air: Boolean = false
  var braking: Boolean = false
  var inWater: Boolean = false
  var offRoad: Boolean = false
  var curbCooldown: Boolean = false
  var shake: Float = 0f

  // Rival car state
  var rz: Float = TrackMath.START_Z
  var rv: Float = 0f
  var rx: Float = -4.5f
  var rYaw: Float = 0f

  // Race state
  var timeSec: Float = 0f
  var winnerMessage: String = ""
  var playerWon: Boolean? = null
  var bestTimeSec: Float? = null
  var isNewBest: Boolean = false
  var cameraMode: CameraMode = CameraMode.CHASE
  var muted: Boolean = false
  var tiltEnabled: Boolean = false

  // Visual pools
  val animals = Array(64) { AnimalInstance(it % 16) }
  val particles = Array(160) { ParticleInstance() }
  val skidMarks = Array(420) { SkidMarkInstance() }
  val scratches = ArrayList<ScratchDecal>(24)

  private var particleIdx = 0
  private var skidIdx = 0
  private var totalTime = 0f
  private var titleCruiseZ = TrackMath.START_Z
  private val rng = Random(7)

  // Snapshot throttle (~20-30 Hz to Compose UI so HUD stays crisp without GC spikes)
  private var hudAccum = 0f

  init {
    resetToTitle()
  }

  fun setInitialBestTime(best: Float?) {
    bestTimeSec = best
  }

  fun resetToTitle() {
    phase = GamePhase.TITLE
    resetEntities()
    titleCruiseZ = 22f
    audio.update(0f, 0, false, false, false, false, active = false)
  }

  fun startRace() {
    resetEntities()
    phase = GamePhase.PLAYING
    input.clearAll()
  }

  fun togglePause() {
    if (phase == GamePhase.PLAYING) {
      phase = GamePhase.PAUSED
      audio.update(0f, 0, false, false, false, false, active = false)
    } else if (phase == GamePhase.PAUSED) {
      phase = GamePhase.PLAYING
    }
  }

  fun setPausedIfPlaying() {
    if (phase == GamePhase.PLAYING) {
      phase = GamePhase.PAUSED
      audio.update(0f, 0, false, false, false, false, active = false)
    }
  }

  private fun resetEntities() {
    z = TrackMath.START_Z
    x = TrackMath.road(z) + 4.5f
    rz = TrackMath.START_Z
    rx = TrackMath.road(rz) - 4.5f
    rYaw = TrackMath.roadYaw(rz)
    rv = 0f
    y = 0f
    v = 0f
    vy = 0f
    h = TrackMath.roadYaw(z)
    carPitchRad = 0f
    carRollRad = 0f
    wheelSpinRad = 0f
    hp = 100f
    air = false
    braking = false
    inWater = false
    offRoad = false
    curbCooldown = false
    shake = 0f
    timeSec = 0f
    winnerMessage = ""
    playerWon = null
    isNewBest = false
    scratches.clear()
    for (p in particles) p.active = false
    for (s in skidMarks) s.visible = false
    for (a in animals) {
      a.k = -1
      a.off = 0f
      a.up = 0f
      a.alarm = false
      a.yawInitialized = false
    }
  }

  fun spray(count: Int, px: Float, py: Float, pz: Float, hexColor: Int, scale: Float = 1f) {
    val r = ((hexColor shr 16) and 0xFF) / 255f
    val g = ((hexColor shr 8) and 0xFF) / 255f
    val b = (hexColor and 0xFF) / 255f
    repeat(count) {
      val p = particles[particleIdx++ % particles.size]
      p.active = true
      p.x = px
      p.y = py
      p.z = pz
      p.vx = rng.nextFloat() * 6f - 3f
      p.vy = rng.nextFloat() * 4f + 1.2f
      p.vz = rng.nextFloat() * 6f - 3f
      p.life = 0.78f
      p.r = r
      p.g = g
      p.b = b
      p.scale = scale
    }
  }

  private fun crash(damage: Float) {
    hp = max(0f, hp - damage)
    shake = 0.52f
    spray(26, x, y + 1.0f, z, 0xFFD040, scale = 1.15f)
    if (scratches.size < 18) {
      repeat(3) { i ->
        if (scratches.size < 18) {
          scratches.add(
            ScratchDecal(
              x = (if (i % 2 == 0) 1f else -1f) * 1.11f,
              y = 0.70f + rng.nextFloat() * 0.42f,
              z = rng.nextFloat() * 3.0f - 1.5f,
              rxDeg = (rng.nextFloat() - 0.5f) * 28f,
              scaleZ = 0.7f + rng.nextFloat() * 1.1f,
            )
          )
        }
      }
    }
    audio.triggerCrash()
    onCrashHaptic()
    if (hp <= 0f) {
      phase = GamePhase.WRECKED
    }
  }

  fun step(dtRaw: Float): Boolean {
    val dt = dtRaw.coerceIn(0.001f, 0.033f)
    totalTime += dt

    when (phase) {
      GamePhase.TITLE -> stepTitleDemo(dt)
      GamePhase.PLAYING, GamePhase.FINISHED -> stepRace(dt)
      GamePhase.PAUSED -> Unit
      GamePhase.WRECKED -> {
        shake = max(0f, shake - dt)
        updateParticles(dt)
        audio.update(0f, 0, false, false, false, false, active = false)
      }
    }

    hudAccum += dt
    return if (hudAccum >= 0.04f) {
      hudAccum = 0f
      true
    } else false
  }

  private fun stepTitleDemo(dt: Float) {
    // Gentle scenic sunset cruise preview so the title screen is alive!
    titleCruiseZ += 16f * dt
    if (titleCruiseZ > 480f) titleCruiseZ = TrackMath.START_Z
    z = titleCruiseZ
    x = TrackMath.road(z) + 4.5f
    h = TrackMath.roadYaw(z)
    y = 0f
    v = 16f
    wheelSpinRad += v * dt / 0.55f

    rz = titleCruiseZ + 9f + sin(totalTime * 0.7f) * 4f
    rx = TrackMath.road(rz) - 4.5f
    rYaw = TrackMath.roadYaw(rz)

    updateAnimals(dt)
    updateParticles(dt)
    inWater = TrackMath.isWet(x, z)
    if (inWater || rng.nextFloat() < 0.3f) {
      for (s in floatArrayOf(-1.15f, 1.15f)) {
        val wx = x + cos(h) * s - sin(h) * 1.6f
        val wz = z - sin(h) * s - cos(h) * 1.6f
        spray(1, wx, 0.2f, wz, if (inWater) 0xBFEAFF else 0xE0B070, 0.9f)
      }
    }
    audio.update(0f, 0, false, false, false, false, active = false)
  }

  private fun stepRace(dt: Float) {
    val isDone = phase == GamePhase.FINISHED
    val gas = !isDone && input.gas.get()
    val br = isDone || input.brake.get()
    val rev = !isDone && input.reverse.get()

    if (rev) {
      v = max(-9f, v - (if (v > 0f) 30f else 9f) * dt)
    } else if (v < 0f) {
      v = min(0f, v + (if (br || gas) 30f else 10f) * dt)
    } else {
      v = max(0f, v + (if (gas) 18f else -7f) * dt - (if (br) 30f else 0f) * dt)
    }

    if (!isDone && v > 0f) {
      timeSec += dt
    }

    // Rival blue car rubber-band AI
    if (timeSec > 0f) {
      val want = if (rz > TrackMath.FINISH_Z + 40f) {
        0f
      } else {
        40.5f + 2.5f * sin(totalTime * 0.23f) +
          (if (z - rz > 60f) 1.5f else 0f) -
          (if (rz - z > 80f) 3.0f else 0f)
      }
      rv += (want - rv).coerceIn(-20f * dt, 15f * dt)
      rz += rv * dt
    }
    rx = TrackMath.road(rz) - 4.5f
    rYaw = TrackMath.roadYaw(rz)

    // Finish line detection
    if (winnerMessage.isEmpty()) {
      if (z >= TrackMath.FINISH_Z) {
        winnerMessage = "Aap jeet gaye!"
        playerWon = true
        val prev = bestTimeSec
        if (prev == null || timeSec < prev) {
          bestTimeSec = timeSec
          isNewBest = true
          onBestTimeUpdated(timeSec)
        }
      } else if (rz >= TrackMath.FINISH_Z) {
        winnerMessage = "Neeli car jeet gayi."
        playerWon = false
      }
    }
    if (z >= TrackMath.FINISH_Z && phase == GamePhase.PLAYING) {
      phase = GamePhase.FINISHED
    }

    // Speed clamp on/off road
    offRoad = abs(x - TrackMath.road(z)) > TrackMath.SHOULDER_HALF_WIDTH
    v = min(v, if (offRoad) TrackMath.OFFROAD_MAX_SPEED else TrackMath.MAX_SPEED)

    // Steering (touch left/right + optional tilt)
    val touchTurn = (if (input.left.get()) 1f else 0f) - (if (input.right.get()) 1f else 0f)
    val tiltTurn = if (tiltEnabled) input.getTilt() else 0f
    val turn = (touchTurn + tiltTurn).coerceIn(-1f, 1f)
    val steerFactor = min(1f, abs(v) / 10f) * (if (v < 0f) -1f else 1f)
    h += turn * 1.5f * dt * steerFactor
    h = h.coerceIn(-1.1f, 1.1f)

    val ox = x
    val oz = z
    val oh = TrackMath.height(x, z)
    x += sin(h) * v * dt
    z = max(0f, z + cos(h) * v * dt)

    // Central raised median barrier collision
    val roadC = TrackMath.road(z)
    if (abs(x - roadC) < TrackMath.MEDIAN_HALF_WIDTH) {
      x = roadC + (if (ox < TrackMath.road(oz)) -TrackMath.MEDIAN_HALF_WIDTH else TrackMath.MEDIAN_HALF_WIDTH)
      h *= 0.6f
      if (!curbCooldown && v > 18f) {
        crash(4f)
        v *= 0.8f
      }
      curbCooldown = true
    } else {
      curbCooldown = false
    }

    // Terrain height & ramp jump physics
    val nh = TrackMath.height(x, z)
    val rise = (nh - oh) / max(0.001f, dt)
    vy -= 22f * dt
    y += vy * dt
    if (y <= nh) {
      if (air && rise - vy > 11f) {
        crash(min(20f, rise - vy - 9f))
      }
      y = nh
      vy = rise.coerceIn(-12f, 12f)
      air = false
    } else if (y - nh > 0.15f) {
      air = true
    }

    braking = !isDone && input.brake.get() && v > 1f
    inWater = TrackMath.isWet(x, z)

    // Tire skid marks & dust/water spray particles
    if (!air && (abs(v) > 5f || braking)) {
      for (s in floatArrayOf(-1.15f, 1.15f)) {
        val wx = x + cos(h) * s - sin(h) * 1.6f
        val wz = z - sin(h) * s - cos(h) * 1.6f
        if (!inWater) {
          val mark = skidMarks[skidIdx++ % skidMarks.size]
          mark.x = wx
          mark.y = TrackMath.height(wx, wz) + 0.07f
          mark.z = wz
          mark.yaw = h
          mark.visible = true
        }
        if (braking && !inWater) {
          spray(2, wx, y + 0.2f, wz, 0xDDDDDD, 1.0f)
        }
        if (inWater || rng.nextFloat() < 0.45f) {
          val c = when {
            inWater -> 0xBFEAFF
            TrackMath.isJungle(z) -> 0x8A6A4A
            else -> 0xE0B070
          }
          spray(if (inWater) 3 else 1, wx, y + 0.2f, wz, c, if (inWater) 1.25f else 1.0f)
        }
      }
    }

    // Car pitch & roll
    val aheadH = TrackMath.height(x + sin(h), z + cos(h))
    carPitchRad = if (air) {
      -vy * 0.025f
    } else {
      -atan(aheadH - nh) + (if (braking) 0.05f else 0f)
    }
    carRollRad = turn * v * 0.0022f
    wheelSpinRad += v * dt / 0.55f

    shake = max(0f, shake - dt)
    updateAnimals(dt)
    updateParticles(dt)

    val gear = min(4, (abs(v) / 9f).toInt())
    audio.update(
      speedAbs = abs(v),
      gear = gear,
      gasPressed = gas,
      braking = braking,
      inWater = inWater,
      airborne = air,
      active = phase == GamePhase.PLAYING || (phase == GamePhase.FINISHED && abs(v) > 0.5f),
    )
  }

  private fun updateAnimals(dt: Float) {
    val first = max(0, floor(z / 5f).toInt() - 5)
    for (k in first until first + 64) {
      val a = animals[k % 64]
      val side = if (k % 2 == 0) -1f else 1f
      val dz = k * 5f + 12f
      val home = 12.5f + TrackMath.rnd(k) * 4f
      if (a.k != k) {
        a.k = k
        a.off = 0f
        a.up = 0f
        a.alarm = false
        a.yawInitialized = false
      }
      var px = TrackMath.road(dz) + side * (home + a.off)
      if (hypot(x - px, z - dz) < 10f) {
        a.alarm = true
      }
      if (a.alarm) {
        a.up = min(1f, a.up + dt * 2.2f)
      }
      val walk = a.alarm && a.up >= 1f && a.off < 6f
      a.walk = walk
      if (walk) {
        a.off += 3.2f * dt
      }
      px = TrackMath.road(dz) + side * (home + a.off)
      a.px = px
      a.pz = dz
      a.py = TrackMath.height(px, dz)

      val face = if (walk) {
        if (side > 0f) 0f else Math.PI.toFloat()
      } else {
        atan2(10f, TrackMath.road(dz) - px)
      }
      if (!a.yawInitialized) {
        a.yaw = face
        a.yawInitialized = true
      } else {
        val diff = TrackMath.wrapAngle(face - a.yaw)
        a.yaw += diff * min(1f, dt * 5f)
      }
      val lookAngle = TrackMath.wrapAngle(atan2(dz - z, x - px) - a.yaw)
      a.neckYaw = if (walk) 0f else lookAngle.coerceIn(-1.3f, 1.3f)
      a.neckSway = sin(totalTime * 2f + k) * 0.05f
      a.legSwing = if (walk) sin(totalTime * 7f) * 0.4f else 0f
    }
  }

  private fun updateParticles(dt: Float) {
    for (p in particles) {
      if (!p.active) continue
      p.life -= dt
      if (p.life <= 0f) {
        p.active = false
        continue
      }
      p.vy -= 8f * dt
      p.x += p.vx * dt
      p.y += p.vy * dt
      p.z += p.vz * dt
    }
  }

  fun snapshot(): HudSnapshot {
    val speedAbs = abs(v)
    val gear = min(4, (speedAbs / 9f).toInt())
    val got = ((z - TrackMath.START_Z).coerceIn(0f, TrackMath.RACE_LENGTH)).toInt()
    val prog = (got / TrackMath.RACE_LENGTH).coerceIn(0f, 1f)
    val rGot = ((rz - TrackMath.START_Z).coerceIn(0f, TrackMath.RACE_LENGTH))
    val rProg = (rGot / TrackMath.RACE_LENGTH).coerceIn(0f, 1f)
    return HudSnapshot(
      phase = phase,
      speedKmh = (speedAbs * 3.6f).toInt(),
      speedRatio = (speedAbs / TrackMath.MAX_SPEED).coerceIn(0f, 1f),
      gearLabel = if (v < -0.2f) "R" else (gear + 1).toString(),
      isReverse = v < -0.2f,
      isJungle = TrackMath.isJungle(z),
      hp = hp.toInt().coerceIn(0, 100),
      braking = braking,
      inWater = inWater,
      airborne = air,
      offRoad = offRoad,
      distanceDone = got,
      distanceLeft = (6000 - got).coerceAtLeast(0),
      progress = prog,
      rivalProgress = rProg,
      playerAhead = z >= rz,
      gapMeters = abs(z - rz).toInt(),
      timeSec = timeSec,
      bestTimeSec = bestTimeSec,
      isNewBest = isNewBest,
      winnerMessage = winnerMessage,
      playerWon = playerWon,
      cameraMode = cameraMode,
      muted = muted,
      tiltEnabled = tiltEnabled,
    )
  }
}

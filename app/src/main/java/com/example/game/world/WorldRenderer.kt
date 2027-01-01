package com.example.game.world

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.game.RallySimulation
import com.example.game.gl.LitShaderProgram
import com.example.game.gl.Mesh
import com.example.game.gl.ProceduralTextures
import com.example.game.gl.SkyShaderProgram
import com.example.game.model.CameraMode
import com.example.game.model.GamePhase
import com.example.game.model.HudSnapshot
import com.example.game.model.TrackMath
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Full native OpenGL ES 2.0 3D renderer for Rohi Rally.
 * Renders sunset sky & sun disc, vertex-colored rolling desert/jungle terrain,
 * textured winding highway with kerbs & water shimmer, stone median divider,
 * checkered finish gantry, 100 recycled trees, 16 species of animated animals,
 * red & blue sports coupes with rotating 5-spoke wheels & brake tail lights,
 * tire skid marks, and dust/water splash/spark particles.
 */
class WorldRenderer(
  private val sim: RallySimulation,
  private val onHudUpdate: (HudSnapshot) -> Unit,
) : GLSurfaceView.Renderer {

  private lateinit var litShader: LitShaderProgram
  private lateinit var skyShader: SkyShaderProgram
  private lateinit var skyQuad: FloatBuffer

  private var roadTex = 0
  private var flagTex = 0
  private var furTex = 0

  private lateinit var playerCar: CarModel
  private lateinit var rivalCar: CarModel
  private lateinit var envMeshes: EnvironmentMeshes
  // Incrementally populated after frame 1 so initial SurfaceSyncGroup completes immediately
  private val animalSpecies = arrayOfNulls<AnimalSpecies>(16)
  private var nextSpeciesToBuild = 0
  private var frameCounter = 0

  // Dynamic sliding terrain & road ribbon meshes (optimized for fast startup & 60 FPS software GL)
  private val groundGridX = 28
  private val groundGridZ = 40
  private val groundWidth = 176f
  private val groundLength = 230f
  private lateinit var groundMesh: Mesh
  private lateinit var groundVerts: FloatArray
  private var lastGx = Float.MAX_VALUE
  private var lastGz = Float.MAX_VALUE

  private val roadSegZ = 48
  private val roadWidth = 18f
  private lateinit var roadMesh: Mesh
  private lateinit var roadVerts: FloatArray

  // Recycled tree slots
  private class TreeSlot {
    var k: Int = Int.MIN_VALUE
    var x: Float = 0f
    var y: Float = 0f
    var z: Float = 0f
    var scale: Float = 1f
    var jungle: Boolean = false
  }
  private val trees = Array(100) { TreeSlot() }

  // Matrices (pre-allocated to avoid GC during 60 FPS loop)
  private val projM = FloatArray(16)
  private val viewM = FloatArray(16)
  private val vpM = FloatArray(16)
  private val modelM = FloatArray(16)
  private val childM = FloatArray(16)
  private val subM = FloatArray(16)
  private val mvpM = FloatArray(16)

  // Smooth chase camera state
  private var camX = 4.5f
  private var camY = 5.5f
  private var camZ = 1f
  private var viewWidth = 1
  private var viewHeight = 1
  private var aspect = 1f
  private var lastNano = 0L
  private var demoAngle = 0f
  private val rng = Random(123)

  override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
    GLES20.glClearColor(0.23f, 0.13f, 0.38f, 1f)
    GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    GLES20.glDepthFunc(GLES20.GL_LEQUAL)
    // Disable backface culling so all custom procedural parts (horns, ears, ground, banner) render crisply
    GLES20.glDisable(GLES20.GL_CULL_FACE)
    GLES20.glEnable(GLES20.GL_BLEND)
    GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

    litShader = LitShaderProgram()
    skyShader = SkyShaderProgram()

    val quadCoords = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    skyQuad = ByteBuffer.allocateDirect(quadCoords.size * 4)
      .order(ByteOrder.nativeOrder())
      .asFloatBuffer()
      .apply { put(quadCoords).position(0) }

    roadTex = ProceduralTextures.createRoadTexture()
    flagTex = ProceduralTextures.createCheckeredTexture()
    furTex = ProceduralTextures.createFurGrainTexture()

    playerCar = CarMeshBuilder.buildCarModel(0xC8101A)
    rivalCar = CarMeshBuilder.buildCarModel(0x1253D8)
    envMeshes = EnvironmentMeshBuilder.build()
    // Reset animal species cache so it populates incrementally right after frame 1
    for (i in animalSpecies.indices) animalSpecies[i] = null
    nextSpeciesToBuild = 0
    frameCounter = 0

    groundVerts = FloatArray(groundGridX * groundGridZ * 6 * Mesh.FLOATS_PER_VERTEX)
    groundMesh = Mesh(groundVerts, dynamic = true)

    roadVerts = FloatArray(roadSegZ * 6 * Mesh.FLOATS_PER_VERTEX)
    roadMesh = Mesh(roadVerts, dynamic = true)

    lastGx = Float.MAX_VALUE
    lastGz = Float.MAX_VALUE
    camX = sim.x
    camY = sim.y + 4.8f
    camZ = sim.z - 9f
    lastNano = System.nanoTime()
  }

  override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
    viewWidth = width.coerceAtLeast(1)
    viewHeight = height.coerceAtLeast(1)
    aspect = viewWidth.toFloat() / viewHeight.toFloat()
    GLES20.glViewport(0, 0, viewWidth, viewHeight)
  }

  override fun onDrawFrame(gl: GL10?) {
    val now = System.nanoTime()
    val dt = ((now - lastNano) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.033f)
    lastNano = now
    frameCounter++

    // Build 2 animal species per frame starting on frame 2 so frame 1 finishes instantaneously
    if (frameCounter > 1 && nextSpeciesToBuild < animalSpecies.size) {
      val end = (nextSpeciesToBuild + 2).coerceAtMost(animalSpecies.size)
      for (i in nextSpeciesToBuild until end) {
        animalSpecies[i] = AnimalMeshBuilder.buildSpecies(i)
      }
      nextSpeciesToBuild = end
    }

    val shouldPushHud = sim.step(dt)
    if (shouldPushHud) {
      onHudUpdate(sim.snapshot())
    }

    updateDynamicTerrainAndRoad(sim.x, sim.z)
    updateTrees(sim.z)
    updateCamera(dt)

    GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

    // 1. Sunset gradient sky + glowing sun disc
    drawSky()

    // 2. Main 3D world pass
    val fov = (when (sim.cameraMode) {
      CameraMode.HOOD -> 68f
      CameraMode.HIGH -> 58f
      CameraMode.CHASE -> 60f
    } + abs(sim.v) * 0.42f).coerceIn(56f, 84f)

    Matrix.perspectiveM(projM, 0, fov, aspect, 0.3f, 450f)
    Matrix.multiplyMM(vpM, 0, projM, 0, viewM, 0)

    litShader.use()
    GLES20.glUniform3f(litShader.uCamPos, camX, camY, camZ)
    // Sunset directional sunlight from front-right-above
    GLES20.glUniform3f(litShader.uSunDir, 0.48f, 0.56f, 0.68f)

    // Terrain (vertex colors, dry matte roughness)
    Matrix.setIdentityM(modelM, 0)
    uploadMvp(modelM)
    litShader.setMaterial(shininess = 8f, specStrength = 0.04f, reflectStrength = 0.0f)
    groundMesh.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)

    // Winding asphalt road ribbon with kerbs & shimmering blue puddles
    GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, roadTex)
    GLES20.glUniform1i(litShader.uTex, 0)
    Matrix.setIdentityM(modelM, 0)
    uploadMvp(modelM)
    litShader.setMaterial(
      shininess = 28f,
      specStrength = 0.22f,
      reflectStrength = 0.05f,
      useTexture = true,
      waterShimmer = 1f,
    )
    roadMesh.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)

    // Central raised stone median barrier segments
    litShader.setMaterial(shininess = 10f, specStrength = 0.06f, useTexture = false)
    val startMedian = floor((sim.z - 16f) / 2.4f).toInt().coerceAtLeast(0)
    for (i in startMedian until startMedian + 58) {
      val mz = i * 2.4f
      val mx = TrackMath.road(mz)
      val yawDeg = Math.toDegrees(TrackMath.roadYaw(mz).toDouble()).toFloat()
      Matrix.setIdentityM(modelM, 0)
      Matrix.translateM(modelM, 0, mx, 0f, mz)
      Matrix.rotateM(modelM, 0, yawDeg, 0f, 1f, 0f)
      uploadMvp(modelM)
      val mesh = if (i % 2 == 0) envMeshes.medianOdd else envMeshes.medianEven
      mesh.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)
    }

    // Checkered finish line gantry when within view distance
    if (abs(sim.z - TrackMath.FINISH_Z) < 260f) {
      val fx = TrackMath.road(TrackMath.FINISH_Z)
      Matrix.setIdentityM(modelM, 0)
      Matrix.translateM(modelM, 0, fx, 0f, TrackMath.FINISH_Z)
      uploadMvp(modelM)

      GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, flagTex)
      litShader.setMaterial(useTexture = true, shininess = 8f, specStrength = 0.04f)
      envMeshes.finishLine.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)
      envMeshes.finishBanner.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)

      litShader.setMaterial(useTexture = false, shininess = 48f, specStrength = 0.55f, reflectStrength = 0.2f)
      envMeshes.finishPoles.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)
    }

    // Tire skid marks on road
    litShader.setMaterial(shininess = 4f, specStrength = 0f, alpha = 0.55f)
    for (s in sim.skidMarks) {
      if (!s.visible || abs(s.z - sim.z) > 150f) continue
      Matrix.setIdentityM(modelM, 0)
      Matrix.translateM(modelM, 0, s.x, s.y, s.z)
      Matrix.rotateM(modelM, 0, Math.toDegrees(s.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
      uploadMvp(modelM)
      envMeshes.skidMark.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)
    }

    // Trees (100 recycled desert & jungle trees)
    litShader.setMaterial(shininess = 8f, specStrength = 0.05f, alpha = 1f)
    for (t in trees) {
      if (t.k == Int.MIN_VALUE || t.z < sim.z - 25f || t.z > sim.z + 210f) continue
      Matrix.setIdentityM(modelM, 0)
      Matrix.translateM(modelM, 0, t.x, t.y, t.z)
      Matrix.scaleM(modelM, 0, t.scale, t.scale, t.scale)
      uploadMvp(modelM)
      val m = if (t.jungle) envMeshes.jungleTree else envMeshes.desertTree
      m.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)
    }

    // 16-species animated roadside animals
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, furTex)
    drawAnimals()

    // Cars (Player red coupe & Rival blue coupe)
    drawCar(
      model = playerCar,
      cx = sim.x, cy = sim.y, cz = sim.z,
      yawRad = sim.h,
      pitchRad = sim.carPitchRad,
      rollRad = sim.carRollRad,
      wheelSpinRad = sim.wheelSpinRad,
      isBraking = sim.braking,
      showScratches = true,
      isPlayer = true,
    )
    drawCar(
      model = rivalCar,
      cx = sim.rx, cy = 0f, cz = sim.rz,
      yawRad = sim.rYaw,
      pitchRad = 0f,
      rollRad = 0f,
      wheelSpinRad = sim.rz / 0.55f,
      isBraking = false,
      showScratches = false,
      isPlayer = false,
    )

    // Particles (dust, water splashes, brake smoke, crash sparks)
    litShader.setMaterial(shininess = 4f, specStrength = 0f, useTexture = false)
    for (p in sim.particles) {
      if (!p.active) continue
      val alpha = p.life.coerceIn(0f, 1f)
      val sc = p.scale * (0.7f + (1f - alpha) * 0.9f)
      Matrix.setIdentityM(modelM, 0)
      Matrix.translateM(modelM, 0, p.x, p.y, p.z)
      Matrix.scaleM(modelM, 0, sc, sc, sc)
      uploadMvp(modelM)
      GLES20.glUniform3f(litShader.uTint, p.r, p.g, p.b)
      GLES20.glUniform1f(litShader.uAlpha, alpha)
      envMeshes.particle.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)
    }
    GLES20.glUniform1f(litShader.uAlpha, 1f)
  }

  private fun drawSky() {
    GLES20.glDisable(GLES20.GL_DEPTH_TEST)
    GLES20.glDepthMask(false)
    skyShader.use()
    val pitchOff = if (sim.cameraMode == CameraMode.HIGH) 0.14f else if (sim.cameraMode == CameraMode.HOOD) -0.02f else 0.04f
    GLES20.glUniform1f(skyShader.uPitchOffset, pitchOff)
    GLES20.glUniform2f(skyShader.uSunScreenPos, 0.68f - sin(sim.h) * 0.25f, 0.64f)
    GLES20.glUniform1f(skyShader.uAspect, aspect)

    GLES20.glEnableVertexAttribArray(skyShader.aPos)
    GLES20.glVertexAttribPointer(skyShader.aPos, 2, GLES20.GL_FLOAT, false, 0, skyQuad)
    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    GLES20.glDisableVertexAttribArray(skyShader.aPos)

    GLES20.glDepthMask(true)
    GLES20.glEnable(GLES20.GL_DEPTH_TEST)
  }

  private fun drawCar(
    model: CarModel,
    cx: Float, cy: Float, cz: Float,
    yawRad: Float, pitchRad: Float, rollRad: Float,
    wheelSpinRad: Float,
    isBraking: Boolean,
    showScratches: Boolean,
    isPlayer: Boolean,
  ) {
    // In hood camera, hide player car so the windshield doesn't clip the view
    if (isPlayer && sim.cameraMode == CameraMode.HOOD && sim.phase != GamePhase.TITLE) return

    Matrix.setIdentityM(modelM, 0)
    Matrix.translateM(modelM, 0, cx, cy, cz)
    Matrix.rotateM(modelM, 0, Math.toDegrees(yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
    Matrix.rotateM(modelM, 0, Math.toDegrees(pitchRad.toDouble()).toFloat(), 1f, 0f, 0f)
    Matrix.rotateM(modelM, 0, Math.toDegrees(rollRad.toDouble()).toFloat(), 0f, 0f, 1f)
    uploadMvp(modelM)

    // Clearcoat metallic paint
    litShader.setMaterial(
      shininess = 72f,
      specStrength = 0.85f,
      reflectStrength = 0.52f,
      useTexture = false,
    )
    model.bodyPaintMesh.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)

    // Glossy reflective cabin glass
    litShader.setMaterial(
      shininess = 96f,
      specStrength = 0.95f,
      reflectStrength = 0.72f,
    )
    model.glassMesh.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)

    // Matte black trim & exhausts
    litShader.setMaterial(shininess = 20f, specStrength = 0.18f, reflectStrength = 0.08f)
    model.trimMesh.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)

    // Glowing headlights
    litShader.setMaterial(emissiveR = 0.65f, emissiveG = 0.62f, emissiveB = 0.42f, shininess = 32f)
    model.headlightsMesh.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)

    // Brake-reactive tail lights
    if (isBraking) {
      litShader.setMaterial(
        tintR = 1.35f, tintG = 0.6f, tintB = 0.6f,
        emissiveR = 1.0f, emissiveG = 0.10f, emissiveB = 0.08f,
      )
    } else {
      litShader.setMaterial(emissiveR = 0.35f, emissiveG = 0.02f, emissiveB = 0.02f)
    }
    model.tailLightsMesh.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)

    // 4 spinning wheels with 5-spoke silver rims
    litShader.setMaterial(shininess = 64f, specStrength = 0.68f, reflectStrength = 0.25f)
    val spinDeg = Math.toDegrees(wheelSpinRad.toDouble()).toFloat()
    for (w in CarMeshBuilder.WHEEL_OFFSETS) {
      Matrix.translateM(childM, 0, modelM, 0, w[0], w[1], w[2])
      Matrix.rotateM(childM, 0, spinDeg, 1f, 0f, 0f)
      uploadMvp(childM)
      model.wheelMesh.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)
    }

    // Crash scratches
    if (showScratches && sim.scratches.isNotEmpty()) {
      litShader.setMaterial(shininess = 18f, specStrength = 0.25f)
      for (sc in sim.scratches) {
        Matrix.translateM(childM, 0, modelM, 0, sc.x, sc.y, sc.z)
        Matrix.rotateM(childM, 0, sc.rxDeg, 1f, 0f, 0f)
        Matrix.scaleM(childM, 0, 1f, 1f, sc.scaleZ)
        uploadMvp(childM)
        model.scratchMesh.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)
      }
    }
  }

  private fun drawAnimals() {
    val legOffsets = arrayOf(
      floatArrayOf(1.0f, 0.55f, -0.4f),
      floatArrayOf(1.0f, 0.55f, 0.4f),
      floatArrayOf(-0.85f, 0.55f, -0.4f),
      floatArrayOf(-0.85f, 0.55f, 0.4f),
    )

    litShader.setMaterial(shininess = 6f, specStrength = 0.04f, reflectStrength = 0.02f, useTexture = true)

    for (a in sim.animals) {
      if (a.k < 0 || a.pz < sim.z - 18f || a.pz > sim.z + 145f) continue
      val sp = animalSpecies[a.speciesIndex] ?: continue
      val yawDeg = Math.toDegrees(a.yaw.toDouble()).toFloat()
      val yOffset = sp.legTall * a.up * sp.scale

      Matrix.setIdentityM(modelM, 0)
      Matrix.translateM(modelM, 0, a.px, a.py + yOffset, a.pz)
      Matrix.rotateM(modelM, 0, yawDeg, 0f, 1f, 0f)
      Matrix.scaleM(modelM, 0, sp.scale, sp.scale, sp.scale)
      uploadMvp(modelM)

      sp.body.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)

      // Resting folded legs
      if (sp.fold != null && a.up < 0.3f) {
        sp.fold.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)
      }

      // Animated neck looking at player car
      Matrix.translateM(childM, 0, modelM, 0, sp.neckPivotX, sp.neckPivotY, 0f)
      Matrix.rotateM(childM, 0, Math.toDegrees(a.neckYaw.toDouble()).toFloat(), 0f, 1f, 0f)
      Matrix.rotateM(childM, 0, Math.toDegrees(a.neckSway.toDouble()).toFloat(), 0f, 0f, 1f)
      uploadMvp(childM)
      sp.neck.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)

      // Unfolding walking legs
      if (sp.leg != null && a.up > 0.05f) {
        val legScaleY = a.up.coerceAtLeast(0.05f)
        for (i in 0 until 4) {
          val lo = legOffsets[i]
          val swing = if (a.walk) {
            Math.toDegrees((if (i == 1 || i == 2) -a.legSwing else a.legSwing).toDouble()).toFloat()
          } else 0f
          Matrix.translateM(subM, 0, modelM, 0, lo[0], lo[1], lo[2])
          if (swing != 0f) Matrix.rotateM(subM, 0, swing, 0f, 0f, 1f)
          Matrix.scaleM(subM, 0, 1f, legScaleY, 1f)
          uploadMvp(subM)
          sp.leg.bindAndDraw(litShader.aPos, litShader.aNormal, litShader.aUv, litShader.aColor)
        }
      }
    }
  }

  private fun updateCamera(dt: Float) {
    if (sim.phase == GamePhase.TITLE) {
      // Sweeping scenic sunset showcase angle behind & slightly orbiting the red car
      demoAngle += dt * 0.35f
      val swayX = sin(demoAngle) * 3.4f
      camX = sim.x - sin(sim.h) * 8.2f + swayX
      camY = sim.y + 3.4f + sin(demoAngle * 1.4f) * 0.45f
      camZ = sim.z - cos(sim.h) * 8.2f
      Matrix.setLookAtM(
        viewM, 0,
        camX, camY, camZ,
        sim.x + sin(sim.h) * 6f, sim.y + 1.3f, sim.z + cos(sim.h) * 6f,
        0f, 1f, 0f
      )
      return
    }

    val distBack: Float
    val camHeight: Float
    val lookAhead: Float
    val lookY: Float
    when (sim.cameraMode) {
      CameraMode.CHASE -> { distBack = 9.0f; camHeight = 4.5f; lookAhead = 7.0f; lookY = 1.4f }
      CameraMode.HIGH -> { distBack = 13.5f; camHeight = 8.8f; lookAhead = 10.0f; lookY = 1.0f }
      CameraMode.HOOD -> { distBack = -0.8f; camHeight = 1.65f; lookAhead = 16.0f; lookY = 1.25f }
    }

    val goalX = sim.x - sin(sim.h) * distBack
    val goalY = sim.y + camHeight
    val goalZ = sim.z - cos(sim.h) * distBack

    val lerp = if (sim.cameraMode == CameraMode.HOOD) 0.72f else (1f - exp(-6.5f * dt))
    camX += (goalX - camX) * lerp
    camY += (goalY - camY) * lerp
    camZ += (goalZ - camZ) * lerp

    val sx = if (sim.shake > 0.001f) (rng.nextFloat() - 0.5f) * sim.shake else 0f
    val sy = if (sim.shake > 0.001f) (rng.nextFloat() - 0.5f) * sim.shake else 0f

    Matrix.setLookAtM(
      viewM, 0,
      camX + sx, camY + sy, camZ,
      sim.x + sin(sim.h) * lookAhead, sim.y + lookY, sim.z + cos(sim.h) * lookAhead,
      0f, 1f, 0f
    )
  }

  private fun updateTrees(cz: Float) {
    val first = floor(cz / 3f).toInt() - 8
    for (k in first until first + 100) {
      val idx = ((k % 100) + 100) % 100
      val slot = trees[idx]
      if (slot.k == k) continue
      slot.k = k
      val tz = k * 3f
      val side = if (k % 2 == 0) -1f else 1f
      val tx = TrackMath.road(tz) + side * (24f + TrackMath.rnd(k) * 26f)
      slot.x = tx
      slot.z = tz
      slot.y = TrackMath.height(tx, tz) - 0.2f
      slot.scale = 0.7f + TrackMath.rnd(k + 7) * 0.7f
      slot.jungle = TrackMath.isJungle(tz)
    }
  }

  private fun updateDynamicTerrainAndRoad(cx: Float, cz: Float) {
    val nx = (cx / 3f).roundToInt() * 3f
    val nz = (cz / 3f).roundToInt() * 3f + 85f
    if (nx == lastGx && nz == lastGz) return
    lastGx = nx
    lastGz = nz

    val stepX = groundWidth / groundGridX
    val stepZ = groundLength / groundGridZ
    val startX = nx - groundWidth * 0.5f
    val startZ = nz - groundLength * 0.5f

    // Build terrain vertex grid
    var ptr = 0
    for (iz in 0 until groundGridZ) {
      val z0 = startZ + iz * stepZ
      val z1 = z0 + stepZ
      for (ix in 0 until groundGridX) {
        val x0 = startX + ix * stepX
        val x1 = x0 + stepX

        val y00 = terrainY(x0, z0)
        val y10 = terrainY(x1, z0)
        val y01 = terrainY(x0, z1)
        val y11 = terrainY(x1, z1)

        // Flat-ish smooth normal for quad
        val dx = (y10 - y00) / stepX
        val dz = (y01 - y00) / stepZ
        val nLen = sqrt(dx * dx + 1f + dz * dz)
        val nrmX = -dx / nLen
        val nrmY = 1f / nLen
        val nrmZ = -dz / nLen

        val c = terrainColor(x0 + stepX * 0.5f, z0 + stepZ * 0.5f)
        val cr = ((c shr 16) and 0xFF) / 255f
        val cg = ((c shr 8) and 0xFF) / 255f
        val cb = (c and 0xFF) / 255f

        ptr = writeVert(groundVerts, ptr, x0, y00, z0, nrmX, nrmY, nrmZ, 0f, 0f, cr, cg, cb)
        ptr = writeVert(groundVerts, ptr, x1, y10, z0, nrmX, nrmY, nrmZ, 1f, 0f, cr, cg, cb)
        ptr = writeVert(groundVerts, ptr, x1, y11, z1, nrmX, nrmY, nrmZ, 1f, 1f, cr, cg, cb)

        ptr = writeVert(groundVerts, ptr, x0, y00, z0, nrmX, nrmY, nrmZ, 0f, 0f, cr, cg, cb)
        ptr = writeVert(groundVerts, ptr, x1, y11, z1, nrmX, nrmY, nrmZ, 1f, 1f, cr, cg, cb)
        ptr = writeVert(groundVerts, ptr, x0, y01, z1, nrmX, nrmY, nrmZ, 0f, 1f, cr, cg, cb)
      }
    }
    groundMesh.updateData(groundVerts)

    // Build winding asphalt road ribbon following track spline
    val rStepZ = groundLength / roadSegZ
    val halfR = roadWidth * 0.5f
    ptr = 0
    for (i in 0 until roadSegZ) {
      val z0 = startZ + i * rStepZ
      val z1 = z0 + rStepZ
      val rx0 = TrackMath.road(z0)
      val rx1 = TrackMath.road(z1)
      val wet = TrackMath.isRoadWetZ((z0 + z1) * 0.5f)
      val cr = if (wet) 0.45f else 1.0f
      val cg = if (wet) 0.96f else 1.0f
      val cb = if (wet) 1.55f else 1.0f
      val v0 = z0 / 12f
      val v1 = z1 / 12f

      ptr = writeVert(roadVerts, ptr, rx0 - halfR, 0.04f, z0, 0f, 1f, 0f, 0f, v0, cr, cg, cb)
      ptr = writeVert(roadVerts, ptr, rx0 + halfR, 0.04f, z0, 0f, 1f, 0f, 1f, v0, cr, cg, cb)
      ptr = writeVert(roadVerts, ptr, rx1 + halfR, 0.04f, z1, 0f, 1f, 0f, 1f, v1, cr, cg, cb)

      ptr = writeVert(roadVerts, ptr, rx0 - halfR, 0.04f, z0, 0f, 1f, 0f, 0f, v0, cr, cg, cb)
      ptr = writeVert(roadVerts, ptr, rx1 + halfR, 0.04f, z1, 0f, 1f, 0f, 1f, v1, cr, cg, cb)
      ptr = writeVert(roadVerts, ptr, rx1 - halfR, 0.04f, z1, 0f, 1f, 0f, 0f, v1, cr, cg, cb)
    }
    roadMesh.updateData(roadVerts)
  }

  private fun terrainY(x: Float, z: Float): Float {
    val d = abs(x - TrackMath.road(z))
    return TrackMath.height(x, z) - if (d < 9.5f) 0.12f else 0f
  }

  private fun terrainColor(x: Float, z: Float): Int {
    if (TrackMath.isWet(x, z)) return 0x3F9BD0
    val d = abs(x - TrackMath.road(z))
    val base = when {
      d < 9f -> 0x4B3B38
      d < 11f -> 0x8A6248
      TrackMath.isJungle(z) -> 0x3D6B2E
      else -> 0xD19552
    }
    // Subtle organic desert/jungle shimmer variance
    val n = ((sin(x * 12.9f + z * 78.2f) % 1f) * 14f).toInt()
    val r = (((base shr 16) and 0xFF) + n).coerceIn(0, 255)
    val g = (((base shr 8) and 0xFF) + n).coerceIn(0, 255)
    val b = ((base and 0xFF) + n).coerceIn(0, 255)
    return (r shl 16) or (g shl 8) or b
  }

  private fun writeVert(
    arr: FloatArray, start: Int,
    px: Float, py: Float, pz: Float,
    nx: Float, ny: Float, nz: Float,
    u: Float, v: Float,
    r: Float, g: Float, b: Float,
  ): Int {
    var i = start
    arr[i++] = px; arr[i++] = py; arr[i++] = pz
    arr[i++] = nx; arr[i++] = ny; arr[i++] = nz
    arr[i++] = u; arr[i++] = v
    arr[i++] = r; arr[i++] = g; arr[i++] = b
    return i
  }

  private fun uploadMvp(model: FloatArray) {
    Matrix.multiplyMM(mvpM, 0, vpM, 0, model, 0)
    GLES20.glUniformMatrix4fv(litShader.uModel, 1, false, model, 0)
    GLES20.glUniformMatrix4fv(litShader.uMvp, 1, false, mvpM, 0)
  }

  private data class Quad(val a: Float, val b: Float, val c: Float, val d: Float)
}

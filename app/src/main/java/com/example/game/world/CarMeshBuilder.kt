package com.example.game.world

import com.example.game.gl.Mesh
import com.example.game.gl.MeshBuilder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Holds the separate GPU meshes for a Rohi Rally sports coupe:
 * - bodyPaintMesh (metallic clearcoat red or blue)
 * - glassMesh (dark glossy reflective cabin)
 * - trimMesh (matte black spoiler struts, skirts, exhausts, tire arches)
 * - lightsMesh (headlights)
 * - tailLightsMesh (brake-reactive emissive tail lights)
 * - wheelMesh (single wheel with 5-spoke silver rim & torus lip, rendered 4x rotating!)
 */
class CarModel(
  val bodyPaintMesh: Mesh,
  val glassMesh: Mesh,
  val trimMesh: Mesh,
  val headlightsMesh: Mesh,
  val tailLightsMesh: Mesh,
  val wheelMesh: Mesh,
  val scratchMesh: Mesh,
) {
  fun release() {
    bodyPaintMesh.release()
    glassMesh.release()
    trimMesh.release()
    headlightsMesh.release()
    tailLightsMesh.release()
    wheelMesh.release()
    scratchMesh.release()
  }
}

object CarMeshBuilder {
  val WHEEL_OFFSETS = arrayOf(
    floatArrayOf(-1.15f, 0.55f, -1.4f),
    floatArrayOf(-1.15f, 0.55f, 1.4f),
    floatArrayOf(1.15f, 0.55f, -1.4f),
    floatArrayOf(1.15f, 0.55f, 1.4f),
  )

  fun buildCarModel(paintColor: Int): CarModel {
    val glassColor = 0x1B2A3C
    val blackColor = 0x111114
    val rimColor = 0xD8D8DE
    val headlightColor = 0xFFFFCC
    val tailColor = 0x991111

    // Painted body + roof + spoiler wing + wheel fenders + side mirrors
    val bodyB = MeshBuilder(16000)
    bodyB.addCarProfile(
      points = listOf(
        -2.2f to 0.55f,
        2.4f to 0.5f,
        2.4f to 0.72f,
        1.0f to 1.08f,
        -0.2f to 1.18f,
        -2.2f to 1.22f,
      ),
      width = 2.18f,
      bevel = 0.08f,
      color = paintColor,
    )
    // Roof cap
    bodyB.addCarProfile(
      points = listOf(
        -0.6f to 1.60f,
        0.2f to 1.58f,
        0.05f to 1.68f,
        -0.55f to 1.69f,
      ),
      width = 1.66f,
      bevel = 0.05f,
      color = paintColor,
    )
    // Rear spoiler wing
    bodyB.addBox(2.26f, 0.08f, 0.45f, paintColor, 0f, 1.48f, -2.0f)
    // Wheel arch fenders
    for (x in floatArrayOf(-1.15f, 1.15f)) {
      for (z in floatArrayOf(-1.4f, 1.4f)) {
        bodyB.addBox(0.50f, 0.18f, 1.35f, paintColor, x * 0.90f, 1.13f, z)
      }
    }
    // Side mirrors
    for (s in floatArrayOf(-1f, 1f)) {
      bodyB.addBox(0.30f, 0.18f, 0.22f, paintColor, s * 1.22f, 1.32f, 0.55f)
    }

    // Cabin glass
    val glassB = MeshBuilder(4096)
    glassB.addCarProfile(
      points = listOf(
        -1.35f to 1.17f,
        0.95f to 1.07f,
        0.15f to 1.60f,
        -0.55f to 1.62f,
      ),
      width = 1.66f,
      bevel = 0.06f,
      color = glassColor,
    )

    // Black trim: spoiler struts, exhaust pipes, side skirts, front splitter, rear diffuser
    val trimB = MeshBuilder(4096)
    for (x in floatArrayOf(-0.8f, 0.8f)) {
      trimB.addBox(0.10f, 0.30f, 0.20f, blackColor, x, 1.32f, -2.0f)
    }
    for (x in floatArrayOf(-0.65f, 0.65f)) {
      // Exhaust pipes
      trimB.addCylinder(0.13f, 0.13f, 0.22f, 0x3A3A42, x * 0.52f, 0.65f, -2.26f, rxDeg = 90f, segs = 12)
      trimB.addCylinder(0.08f, 0.08f, 0.24f, blackColor, x * 0.52f, 0.65f, -2.28f, rxDeg = 90f, segs = 10)
    }
    for (s in floatArrayOf(-1f, 1f)) {
      trimB.addBox(0.08f, 0.30f, 0.80f, blackColor, s * 1.14f, 0.85f, -0.45f)
    }
    // Front grille/splitter & rear diffuser
    trimB.addBox(1.85f, 0.14f, 0.12f, blackColor, 0f, 0.56f, 2.38f)
    trimB.addBox(1.75f, 0.16f, 0.12f, blackColor, 0f, 0.62f, -2.22f)

    // Headlights
    val headB = MeshBuilder(1024)
    for (x in floatArrayOf(-0.68f, 0.68f)) {
      headB.addBox(0.46f, 0.11f, 0.10f, headlightColor, x, 0.72f, 2.38f)
    }

    // Tail lights (brake reactive)
    val tailB = MeshBuilder(1024)
    for (x in floatArrayOf(-0.65f, 0.65f)) {
      tailB.addBox(0.62f, 0.16f, 0.08f, tailColor, x, 0.98f, -2.23f)
    }

    // Single wheel (tire + 5-spoke silver rim + hubcap + outer torus lip)
    val wheelB = MeshBuilder(8192)
    // Tire cylinder along X axis
    wheelB.addCylinder(0.55f, 0.55f, 0.45f, blackColor, rzDeg = 90f, segs = 18)
    // Both outer faces get rims so the same mesh works for left & right wheels cleanly
    for (side in floatArrayOf(-1f, 1f)) {
      val ox = side * 0.24f
      wheelB.addCylinder(0.36f, 0.36f, 0.04f, blackColor, tx = ox, rzDeg = 90f, segs = 16)
      for (i in 0 until 5) {
        val a = i * 72f
        val rad = Math.toRadians(a.toDouble()).toFloat()
        wheelB.addBox(
          0.05f, 0.34f, 0.09f, rimColor,
          tx = ox * 1.12f,
          ty = cos(rad) * 0.18f,
          tz = sin(rad) * 0.18f,
          rxDeg = a,
        )
      }
      wheelB.addSphere(0.09f, rimColor, tx = ox * 1.14f, segsW = 8, segsH = 6)
      wheelB.addTorus(0.46f, 0.04f, rimColor, tx = ox, ryDeg = 90f, segMaj = 18, segMin = 6)
    }

    // Single scratch decal strip (drawn multiple times on body when damaged)
    val scratchB = MeshBuilder(256)
    scratchB.addBox(0.03f, 0.05f, 0.72f, 0xDDDDDD)

    return CarModel(
      bodyPaintMesh = bodyB.build(),
      glassMesh = glassB.build(),
      trimMesh = trimB.build(),
      headlightsMesh = headB.build(),
      tailLightsMesh = tailB.build(),
      wheelMesh = wheelB.build(),
      scratchMesh = scratchB.build(),
    )
  }
}

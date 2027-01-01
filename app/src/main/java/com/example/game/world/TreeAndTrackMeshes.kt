package com.example.game.world

import com.example.game.gl.Mesh
import com.example.game.gl.MeshBuilder

/**
 * Reusable static meshes for trees, road median barrier segments,
 * finish line gantry, skid marks, and dust/water splash particles.
 */
class EnvironmentMeshes(
  val jungleTree: Mesh,
  val desertTree: Mesh,
  val medianEven: Mesh,
  val medianOdd: Mesh,
  val finishLine: Mesh,
  val finishBanner: Mesh,
  val finishPoles: Mesh,
  val skidMark: Mesh,
  val particle: Mesh,
) {
  fun release() {
    jungleTree.release()
    desertTree.release()
    medianEven.release()
    medianOdd.release()
    finishLine.release()
    finishBanner.release()
    finishPoles.release()
    skidMark.release()
    particle.release()
  }
}

object EnvironmentMeshBuilder {
  fun build(): EnvironmentMeshes {
    val trunk = 0x5A3424
    val leaf = 0x2F7A3A
    val dry = 0x7D7430
    val stone = 0xB9B0A4
    val dark = 0x222222
    val yellow = 0xF2C230
    val poleColor = 0xDDDDDD

    // Lush Jungle tree
    val jB = MeshBuilder(4096)
    jB.addCylinder(0.30f, 0.45f, 5.0f, trunk, ty = 2.5f, segs = 8)
    jB.addSphere(2.2f, leaf, 0f, 6.2f, 0f, segsW = 9, segsH = 7)
    jB.addSphere(1.6f, leaf, 1.4f, 5.0f, 0f, segsW = 8, segsH = 6)
    jB.addSphere(1.7f, leaf, -1.3f, 5.3f, 0f, segsW = 8, segsH = 6)

    // Desert Rohi acacia scrub tree
    val dB = MeshBuilder(2048)
    dB.addCylinder(0.20f, 0.30f, 1.6f, trunk, ty = 0.8f, segs = 7)
    dB.addSphere(1.5f, dry, 0f, 2.0f, 0f, sx = 1.0f, sy = 0.45f, sz = 1.0f, segsW = 9, segsH = 6)

    // Central raised stone median segments (alternating dark/yellow hazard side strips)
    val mEven = MeshBuilder(1024)
    mEven.addBox(1.4f, 0.30f, 2.3f, stone, 0f, 0.12f, 0f)
    mEven.addBox(0.18f, 0.34f, 2.2f, dark, -0.75f, 0.13f, 0f)
    mEven.addBox(0.18f, 0.34f, 2.2f, dark, 0.75f, 0.13f, 0f)

    val mOdd = MeshBuilder(1024)
    mOdd.addBox(1.4f, 0.30f, 2.3f, stone, 0f, 0.12f, 0f)
    mOdd.addBox(0.18f, 0.34f, 2.2f, yellow, -0.75f, 0.13f, 0f)
    mOdd.addBox(0.18f, 0.34f, 2.2f, yellow, 0.75f, 0.13f, 0f)

    // Finish line ground strip
    val fLine = MeshBuilder(256)
    fLine.addQuad(
      -9f, 0.08f, -1.1f, 0f, 0f,
      9f, 0.08f, -1.1f, 1f, 0f,
      9f, 0.08f, 1.1f, 1f, 1f,
      -9f, 0.08f, 1.1f, 0f, 1f,
      0f, 1f, 0f, 0xFFFFFF
    )

    // Overhead checkered banner
    val fBanner = MeshBuilder(512)
    fBanner.addBox(19f, 2.0f, 0.35f, 0xFFFFFF, 0f, 7.0f, 0f)

    // Twin metallic gantry poles
    val fPoles = MeshBuilder(512)
    fPoles.addCylinder(0.25f, 0.25f, 8.2f, poleColor, tx = -9.6f, ty = 4.1f, segs = 10)
    fPoles.addCylinder(0.25f, 0.25f, 8.2f, poleColor, tx = 9.6f, ty = 4.1f, segs = 10)

    // Tire skid mark quad
    val skidB = MeshBuilder(128)
    skidB.addQuad(
      -0.23f, 0f, -0.45f, 0f, 0f,
      0.23f, 0f, -0.45f, 1f, 0f,
      0.23f, 0f, 0.45f, 1f, 1f,
      -0.23f, 0f, 0.45f, 0f, 1f,
      0f, 1f, 0f, 0x140C0A
    )

    // Particle sphere (low-poly faceted dust/splash/spark)
    val partB = MeshBuilder(1024)
    partB.addSphere(0.19f, 0xFFFFFF, segsW = 6, segsH = 4)

    return EnvironmentMeshes(
      jungleTree = jB.build(),
      desertTree = dB.build(),
      medianEven = mEven.build(),
      medianOdd = mOdd.build(),
      finishLine = fLine.build(),
      finishBanner = fBanner.build(),
      finishPoles = fPoles.build(),
      skidMark = skidB.build(),
      particle = partB.build(),
    )
  }
}

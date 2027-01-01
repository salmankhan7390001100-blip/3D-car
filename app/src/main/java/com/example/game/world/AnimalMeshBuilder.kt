package com.example.game.world

import com.example.game.gl.Mesh
import com.example.game.gl.MeshBuilder

/**
 * Animatable 3D animal species asset mirroring all 16 species from Rohi Rally.
 * Each species has:
 * - body: main torso + tail (plus resting legs inside `fold`)
 * - fold: resting folded legs (hidden once alarm stand-up passes 30%)
 * - neck: neck + head + ears + eyes + horns/tusks/mane (pivots toward the car!)
 * - leg: single vertical leg mesh drawn at the 4 corners, scaled vertically as animal stands
 */
class AnimalSpecies(
  val body: Mesh,
  val fold: Mesh?,
  val neck: Mesh,
  val neckPivotX: Float,
  val neckPivotY: Float,
  val leg: Mesh?,
  val legTall: Float,
  val scale: Float,
  val isSnake: Boolean = false,
) {
  fun release() {
    body.release()
    fold?.release()
    neck.release()
    leg?.release()
  }
}

object AnimalMeshBuilder {
  // Exact species order & tall values from Rohi Rally HTML:
  // 0 gaaye(cow), 1 bhains(buffalo), 2 oont(camel), 3 hathi(elephant), 4 hiran(deer)
  // 5 goat, 6 giraffe, 7 lion, 8 cheetah, 9 cat, 10 jackal, 11 snake, 12 horse, 13 zebra, 14 dog, 15 rabbit
  private val tallList = floatArrayOf(
    0.9f, 0.9f, 1.3f, 1.0f, 0.9f,
    0.8f, 1.7f, 1.0f, 1.0f, 0.6f, 0.7f, 0f, 1.3f, 1.3f, 0.8f, 0.4f
  )

  private const val EYE = 0x0A0505
  private const val HORN = 0xD9C9A0
  private const val PINK = 0xD98C8C
  private const val DARK = 0x2A1A10
  private const val MANE = 0x6E3F16
  private const val TONGUE = 0xD0102A

  private data class OtherSpec(val color: Int, val size: Float, val up: Float, val type: String)

  private val moreSpecs = listOf(
    OtherSpec(0xD8CBB8, 0.75f, 0.8f, "goat"),
    OtherSpec(0xE0A94A, 1.25f, 2.6f, "giraffe"),
    OtherSpec(0xC9943F, 1.15f, 0.8f, "lion"),
    OtherSpec(0xE3B04B, 0.95f, 0.75f, "cheetah"),
    OtherSpec(0x55555C, 0.55f, 0.6f, "cat"),
    OtherSpec(0xA88A5C, 0.75f, 0.7f, "jackal"),
    OtherSpec(0x5D7A2A, 1.1f, 0.9f, "snake"),
    OtherSpec(0x6B3A1F, 1.2f, 1.2f, "horse"),
    OtherSpec(0xF2F0EA, 1.1f, 1.1f, "zebra"),
    OtherSpec(0x9B6A3A, 0.75f, 0.7f, "dog"),
    OtherSpec(0xD9D4CC, 0.55f, 0.55f, "rabbit"),
  )

  fun buildSpecies(index: Int): AnimalSpecies {
    return if (index < 5) {
      buildBeastie(index)
    } else {
      val s = moreSpecs[index - 5]
      buildOther(s.color, s.size, s.up, s.type, tallList[index])
    }
  }

  fun buildAllSpecies(): List<AnimalSpecies> {
    return List(16) { buildSpecies(it) }
  }

  private fun buildLegMesh(furColor: Int, tall: Float): Mesh {
    val b = MeshBuilder(1024)
    val fullH = 0.55f + tall
    b.addCylinder(0.17f, 0.11f, fullH * 0.55f, furColor, ty = -fullH * 0.27f, segs = 7)
    b.addCylinder(0.10f, 0.08f, fullH * 0.50f, furColor, ty = -fullH * 0.73f, segs = 7)
    b.addCylinder(0.09f, 0.12f, 0.12f, EYE, ty = -fullH + 0.06f, segs = 7)
    return b.build()
  }

  private fun buildBeastie(t: Int): AnimalSpecies {
    val fur = intArrayOf(0xEDE4D4, 0x2B2628, 0xC08A4E, 0x8A8790, 0xA8612F)[t]
    val scale = floatArrayOf(1.15f, 1.2f, 1.2f, 1.7f, 1.0f)[t]
    val up = when (t) {
      2 -> 1.5f
      3 -> 0.65f
      else -> 0.8f
    }

    val body = MeshBuilder(4096)
    val fold = MeshBuilder(2048)
    val neck = MeshBuilder(4096)

    // Torso & hindquarters
    body.addSphere(0.9f, fur, 0f, 0.82f, 0f, 1.45f, 0.95f, 1.0f, 9, 7)
    body.addSphere(0.65f, fur, -0.85f, 0.75f, 0f, 1.0f, 1.05f, 1.3f, 8, 6)
    // Tail
    body.addCylinder(0.06f, 0.03f, 1.0f, fur, -1.6f, 0.55f, 0f, rzDeg = -52f, segs = 6)

    // Cow dark spots
    if (t == 0) {
      body.addSphere(0.34f, EYE, 0.3f, 1.45f, 0.45f, 1.2f, 0.7f, 0.8f, 7, 5)
      body.addSphere(0.34f, EYE, -0.5f, 1.3f, -0.6f, 1.2f, 0.7f, 0.8f, 7, 5)
      body.addSphere(0.34f, EYE, -0.9f, 1.05f, 0.7f, 1.2f, 0.7f, 0.8f, 7, 5)
    }
    // Camel hump
    if (t == 2) {
      body.addSphere(0.6f, fur, -0.2f, 1.6f, 0f, 1.1f, 1.0f, 0.8f, 8, 6)
    }

    // Folded resting legs
    for (z in floatArrayOf(-0.45f, 0.45f)) {
      fold.addCylinder(0.17f, 0.13f, 1.0f, fur, 1.15f, 0.2f, z, rzDeg = 90f, segs = 7)
      fold.addSphere(0.3f, fur, -0.6f, 0.3f, z * 1.8f, 1.6f, 0.8f, 0.8f, 7, 5)
    }

    // Neck + head (relative to pivot 1.0, 1.1, 0)
    neck.addCylinder(0.22f, 0.38f, up + 0.35f, fur, 0.25f, up * 0.5f, 0f, rzDeg = -26f, segs = 8)
    neck.addSphere(if (t == 3) 0.6f else 0.38f, fur, 0.55f, up, 0f, 1.15f, 1.0f, 0.95f, 8, 6)

    for (s in floatArrayOf(-1f, 1f)) {
      val ew = if (t == 3) 0.5f else 0.3f
      neck.addSphere(0.055f, EYE, 0.86f, up + 0.12f, s * ew, 1f, 1f, 1f, 6, 5)
      neck.addSphere(
        if (t == 3) 0.55f else 0.17f,
        fur,
        0.35f,
        up + 0.2f,
        s * (if (t == 3) 0.72f else 0.45f),
        if (t == 3) 0.2f else 0.5f,
        if (t == 3) 1.1f else 0.55f,
        if (t == 3) 0.8f else 1.2f,
        7, 5
      )
      // Cow / Buffalo horns
      if (t < 2) {
        neck.addTorus(
          majorR = if (t == 1) 0.4f else 0.2f,
          minorR = 0.06f,
          color = if (t == 1) EYE else HORN,
          tx = 0.45f, ty = up + 0.35f, tz = s * 0.3f,
          ryDeg = 90f * s, rzDeg = 23f,
          segMaj = 8, segMin = 5, arc = 2.2f,
        )
      }
      // Elephant tusks
      if (t == 3) {
        neck.addCylinder(0.02f, 0.08f, 0.8f, HORN, 1.15f, up - 0.45f, s * 0.25f, rzDeg = 57f, segs = 6)
      }
      // Deer antlers
      if (t == 4) {
        neck.addCylinder(0.02f, 0.05f, 0.8f, HORN, 0.45f, up + 0.7f, s * 0.2f, rzDeg = 12f, segs = 5)
        neck.addCylinder(0.02f, 0.04f, 0.4f, HORN, 0.6f, up + 0.8f, s * 0.3f, rzDeg = -46f, segs = 5)
      }
    }

    // Elephant trunk or snout
    if (t == 3) {
      neck.addCylinder(0.16f, 0.22f, 0.7f, fur, 1.15f, up - 0.25f, 0f, rzDeg = 40f, segs = 7)
      neck.addCylinder(0.11f, 0.16f, 0.7f, fur, 1.45f, up - 0.8f, 0f, rzDeg = 14f, segs = 7)
    } else {
      neck.addSphere(0.24f, if (t != 0) fur else PINK, 0.98f, up - 0.1f, 0f, 1.3f, 0.9f, 1.0f, 7, 5)
      neck.addSphere(0.07f, EYE, 1.27f, up - 0.05f, 0f, 1f, 1f, 1.6f, 6, 4)
    }

    return AnimalSpecies(
      body = body.build(),
      fold = fold.build(),
      neck = neck.build(),
      neckPivotX = 1.0f,
      neckPivotY = 1.1f,
      leg = buildLegMesh(fur, tallList[t]),
      legTall = tallList[t],
      scale = scale,
    )
  }

  private fun buildOther(fur: Int, size: Float, up: Float, type: String, tall: Float): AnimalSpecies {
    val body = MeshBuilder(4096)
    val neck = MeshBuilder(3072)

    if (type == "snake") {
      // Coiled snake rings
      for ((r, y) in listOf(0.75f to 0.18f, 0.55f to 0.42f, 0.35f to 0.64f)) {
        body.addTorus(r, 0.18f, fur, ty = y, rxDeg = 90f, segMaj = 14, segMin = 6)
      }
      neck.addCylinder(0.13f, 0.17f, up, fur, 0.15f, up * 0.5f, 0f, rzDeg = -14f, segs = 7)
      neck.addSphere(0.26f, fur, 0.38f, up, 0f, 1.4f, 0.8f, 1.0f, 7, 5)
      neck.addCylinder(0.02f, 0.02f, 0.4f, TONGUE, 0.9f, up - 0.05f, 0f, rzDeg = 90f, segs = 4)
      for (z in floatArrayOf(-0.14f, 0.14f)) {
        neck.addSphere(0.05f, EYE, 0.88f, up + 0.1f, z * 1.7f, 1f, 1f, 1f, 5, 4)
      }
      return AnimalSpecies(
        body = body.build(),
        fold = null,
        neck = neck.build(),
        neckPivotX = 0f,
        neckPivotY = 0.6f,
        leg = null,
        legTall = 0f,
        scale = size,
        isSnake = true,
      )
    }

    val fold = MeshBuilder(2048)
    // Torso
    body.addSphere(0.7f, fur, 0f, 0.75f, 0f, 1.45f, 0.9f, 0.9f, 8, 6)
    body.addSphere(0.55f, fur, -0.7f, 0.68f, 0f, 1.0f, 1.05f, 1.3f, 7, 5)
    body.addCylinder(0.09f, if (type == "jackal") 0.25f else 0.05f, 0.9f, fur, -1.35f, 0.65f, 0f, rzDeg = 57f, segs = 6)

    // Folded legs
    for (z in floatArrayOf(-0.35f, 0.35f)) {
      fold.addCylinder(0.14f, 0.11f, 0.9f, fur, 0.95f, 0.16f, z, rzDeg = 90f, segs = 6)
      fold.addSphere(0.25f, fur, -0.5f, 0.25f, z * 1.8f, 1.6f, 0.8f, 0.8f, 6, 5)
    }

    // Cheetah & giraffe spots
    if (type == "cheetah" || type == "giraffe") {
      for (i in 0 until 14) {
        val a = i * 2.4f
        val x = -0.9f + i * 0.13f
        val side = if (i % 2 == 0) -1f else 1f
        val y = 0.85f + kotlin.math.sin(a) * 0.3f
        val z = side * (0.58f + if (x < -0.4f) 0.1f else 0f)
        body.addSphere(
          if (type == "giraffe") 0.17f else 0.08f,
          if (type == "giraffe") MANE else DARK,
          x, y, z, 1f, 1f, 0.5f, 5, 4
        )
      }
    }
    // Zebra stripes
    if (type == "zebra") {
      for (x in floatArrayOf(-0.55f, -0.15f, 0.25f, 0.65f)) {
        body.addTorus(0.64f, 0.06f, DARK, tx = x, ryDeg = 90f, segMaj = 12, segMin = 4)
      }
    }

    // Neck + head
    neck.addCylinder(0.16f, 0.30f, up + 0.3f, fur, 0.25f, up * 0.5f, 0f, rzDeg = -26f, segs = 7)
    neck.addSphere(0.38f, fur, 0.55f, up, 0f, 1.1f, 1.0f, 0.95f, 8, 6)
    neck.addSphere(0.2f, fur, 0.93f, up - 0.11f, 0f, 1.3f, 0.85f, 1.0f, 6, 5)
    neck.addSphere(0.06f, EYE, 1.17f, up - 0.07f, 0f, 1f, 1f, 1.4f, 5, 4)

    for (z in floatArrayOf(-0.14f, 0.14f)) {
      neck.addSphere(0.05f, EYE, 0.88f, up + 0.1f, z * 1.7f, 1f, 1f, 1f, 5, 4)
    }
    for (z in floatArrayOf(-0.27f, 0.27f)) {
      if (type == "rabbit") {
        neck.addSphere(0.13f, fur, 0.4f, up + 0.65f, z * 0.6f, 0.8f, 3.0f, 0.8f, 6, 5)
      } else {
        neck.addCylinder(0f, 0.13f, 0.32f, fur, 0.45f, up + 0.4f, z, segs = 6)
      }
      if (type == "goat") {
        neck.addCylinder(0.01f, 0.06f, 0.55f, DARK, 0.3f, up + 0.5f, z * 0.5f, rzDeg = 40f, segs = 5)
      }
      if (type == "giraffe") {
        neck.addCylinder(0.04f, 0.04f, 0.35f, fur, 0.55f, up + 0.5f, z * 0.5f, segs = 5)
        neck.addSphere(0.07f, DARK, 0.55f, up + 0.7f, z * 0.5f, 1f, 1f, 1f, 5, 4)
      }
    }
    if (type == "lion") {
      neck.addSphere(0.62f, MANE, 0.32f, up, 0f, 0.7f, 1.1f, 1.15f, 8, 6)
    }
    if (type == "horse" || type == "zebra") {
      neck.addCylinder(0.06f, 0.06f, up + 0.4f, DARK, -0.02f, up * 0.5f + 0.1f, 0f, rzDeg = -26f, segs = 6)
    }

    return AnimalSpecies(
      body = body.build(),
      fold = fold.build(),
      neck = neck.build(),
      neckPivotX = 0.8f,
      neckPivotY = 1.0f,
      leg = buildLegMesh(fur, tall),
      legTall = tall,
      scale = size,
    )
  }
}

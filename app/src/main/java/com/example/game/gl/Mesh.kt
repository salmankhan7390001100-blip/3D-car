package com.example.game.gl

import android.opengl.GLES20
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Interleaved vertex layout:
 * pos(3), normal(3), uv(2), color(3) = 11 floats = 44 bytes per vertex.
 */
class Mesh(
  vertices: FloatArray,
  val dynamic: Boolean = false,
) {
  companion object {
    const val FLOATS_PER_VERTEX = 11
    const val STRIDE_BYTES = FLOATS_PER_VERTEX * 4
  }

  var vertexCount: Int = vertices.size / FLOATS_PER_VERTEX
    private set

  private var vboId: Int = 0
  private var buffer: FloatBuffer? = null

  init {
    val bb = ByteBuffer.allocateDirect(vertices.size * 4).order(ByteOrder.nativeOrder())
    val fb = bb.asFloatBuffer()
    fb.put(vertices).position(0)
    if (dynamic) buffer = fb

    val ids = IntArray(1)
    GLES20.glGenBuffers(1, ids, 0)
    vboId = ids[0]
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
    GLES20.glBufferData(
      GLES20.GL_ARRAY_BUFFER,
      vertices.size * 4,
      fb,
      if (dynamic) GLES20.GL_DYNAMIC_DRAW else GLES20.GL_STATIC_DRAW
    )
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
  }

  fun updateData(vertices: FloatArray) {
    val fb = buffer ?: return
    if (vertices.size > fb.capacity()) return
    fb.position(0)
    fb.put(vertices).position(0)
    vertexCount = vertices.size / FLOATS_PER_VERTEX
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
    GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, vertices.size * 4, fb)
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
  }

  fun bindAndDraw(
    posLoc: Int,
    normalLoc: Int,
    uvLoc: Int,
    colorLoc: Int,
    mode: Int = GLES20.GL_TRIANGLES,
  ) {
    if (vertexCount == 0 || vboId == 0) return
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)

    if (posLoc >= 0) {
      GLES20.glEnableVertexAttribArray(posLoc)
      GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, 0)
    }
    if (normalLoc >= 0) {
      GLES20.glEnableVertexAttribArray(normalLoc)
      GLES20.glVertexAttribPointer(normalLoc, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, 3 * 4)
    }
    if (uvLoc >= 0) {
      GLES20.glEnableVertexAttribArray(uvLoc)
      GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, STRIDE_BYTES, 6 * 4)
    }
    if (colorLoc >= 0) {
      GLES20.glEnableVertexAttribArray(colorLoc)
      GLES20.glVertexAttribPointer(colorLoc, 3, GLES20.GL_FLOAT, false, STRIDE_BYTES, 8 * 4)
    }

    GLES20.glDrawArrays(mode, 0, vertexCount)

    if (posLoc >= 0) GLES20.glDisableVertexAttribArray(posLoc)
    if (normalLoc >= 0) GLES20.glDisableVertexAttribArray(normalLoc)
    if (uvLoc >= 0) GLES20.glDisableVertexAttribArray(uvLoc)
    if (colorLoc >= 0) GLES20.glDisableVertexAttribArray(colorLoc)
    GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
  }

  fun release() {
    if (vboId != 0) {
      GLES20.glDeleteBuffers(1, intArrayOf(vboId), 0)
      vboId = 0
    }
  }
}

/**
 * Simple procedural 3D geometry builder outputting flat-array interleaved meshes.
 * Supports boxes, spheres, cylinders, toruses, and extruded beveled polygons.
 */
class MeshBuilder(initialCapacityFloats: Int = 4096) {
  private var data = FloatArray(initialCapacityFloats)
  private var size = 0

  private fun ensure(extra: Int) {
    if (size + extra > data.size) {
      val newSize = maxOf(data.size * 2, size + extra + 1024)
      data = data.copyOf(newSize)
    }
  }

  private fun pushVertex(
    px: Float, py: Float, pz: Float,
    nx: Float, ny: Float, nz: Float,
    u: Float, v: Float,
    r: Float, g: Float, b: Float,
    m: FloatArray? = null,
  ) {
    ensure(11)
    if (m == null) {
      data[size++] = px; data[size++] = py; data[size++] = pz
      data[size++] = nx; data[size++] = ny; data[size++] = nz
    } else {
      val tx = m[0] * px + m[4] * py + m[8] * pz + m[12]
      val ty = m[1] * px + m[5] * py + m[9] * pz + m[13]
      val tz = m[2] * px + m[6] * py + m[10] * pz + m[14]
      var tnx = m[0] * nx + m[4] * ny + m[8] * nz
      var tny = m[1] * nx + m[5] * ny + m[9] * nz
      var tnz = m[2] * nx + m[6] * ny + m[10] * nz
      val len = sqrt(tnx * tnx + tny * tny + tnz * tnz)
      if (len > 1e-5f) {
        tnx /= len; tny /= len; tnz /= len
      }
      data[size++] = tx; data[size++] = ty; data[size++] = tz
      data[size++] = tnx; data[size++] = tny; data[size++] = tnz
    }
    data[size++] = u; data[size++] = v
    data[size++] = r; data[size++] = g; data[size++] = b
  }

  fun addTri(
    x0: Float, y0: Float, z0: Float, nx0: Float, ny0: Float, nz0: Float, u0: Float, v0: Float,
    x1: Float, y1: Float, z1: Float, nx1: Float, ny1: Float, nz1: Float, u1: Float, v1: Float,
    x2: Float, y2: Float, z2: Float, nx2: Float, ny2: Float, nz2: Float, u2: Float, v2: Float,
    color: Int,
    m: FloatArray? = null,
  ) {
    val r = ((color shr 16) and 0xFF) / 255f
    val g = ((color shr 8) and 0xFF) / 255f
    val b = (color and 0xFF) / 255f
    pushVertex(x0, y0, z0, nx0, ny0, nz0, u0, v0, r, g, b, m)
    pushVertex(x1, y1, z1, nx1, ny1, nz1, u1, v1, r, g, b, m)
    pushVertex(x2, y2, z2, nx2, ny2, nz2, u2, v2, r, g, b, m)
  }

  fun addQuad(
    x0: Float, y0: Float, z0: Float, u0: Float, v0: Float,
    x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
    x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
    x3: Float, y3: Float, z3: Float, u3: Float, v3: Float,
    nx: Float, ny: Float, nz: Float,
    color: Int,
    m: FloatArray? = null,
  ) {
    addTri(x0, y0, z0, nx, ny, nz, u0, v0, x1, y1, z1, nx, ny, nz, u1, v1, x2, y2, z2, nx, ny, nz, u2, v2, color, m)
    addTri(x0, y0, z0, nx, ny, nz, u0, v0, x2, y2, z2, nx, ny, nz, u2, v2, x3, y3, z3, nx, ny, nz, u3, v3, color, m)
  }

  fun makeTransform(
    tx: Float = 0f, ty: Float = 0f, tz: Float = 0f,
    rxDeg: Float = 0f, ryDeg: Float = 0f, rzDeg: Float = 0f,
    sx: Float = 1f, sy: Float = 1f, sz: Float = 1f,
  ): FloatArray {
    val m = FloatArray(16)
    Matrix.setIdentityM(m, 0)
    Matrix.translateM(m, 0, tx, ty, tz)
    if (ryDeg != 0f) Matrix.rotateM(m, 0, ryDeg, 0f, 1f, 0f)
    if (rxDeg != 0f) Matrix.rotateM(m, 0, rxDeg, 1f, 0f, 0f)
    if (rzDeg != 0f) Matrix.rotateM(m, 0, rzDeg, 0f, 0f, 1f)
    if (sx != 1f || sy != 1f || sz != 1f) Matrix.scaleM(m, 0, sx, sy, sz)
    return m
  }

  fun addBox(
    w: Float, h: Float, d: Float,
    color: Int,
    tx: Float = 0f, ty: Float = 0f, tz: Float = 0f,
    rxDeg: Float = 0f, ryDeg: Float = 0f, rzDeg: Float = 0f,
  ) {
    val m = makeTransform(tx, ty, tz, rxDeg, ryDeg, rzDeg)
    val x = w * 0.5f
    val y = h * 0.5f
    val z = d * 0.5f
    // +Z front
    addQuad(-x, -y, z, 0f, 1f, x, -y, z, 1f, 1f, x, y, z, 1f, 0f, -x, y, z, 0f, 0f, 0f, 0f, 1f, color, m)
    // -Z back
    addQuad(x, -y, -z, 0f, 1f, -x, -y, -z, 1f, 1f, -x, y, -z, 1f, 0f, x, y, -z, 0f, 0f, 0f, 0f, -1f, color, m)
    // +X right
    addQuad(x, -y, z, 0f, 1f, x, -y, -z, 1f, 1f, x, y, -z, 1f, 0f, x, y, z, 0f, 0f, 1f, 0f, 0f, color, m)
    // -X left
    addQuad(-x, -y, -z, 0f, 1f, -x, -y, z, 1f, 1f, -x, y, z, 1f, 0f, -x, y, -z, 0f, 0f, -1f, 0f, 0f, color, m)
    // +Y top
    addQuad(-x, y, z, 0f, 1f, x, y, z, 1f, 1f, x, y, -z, 1f, 0f, -x, y, -z, 0f, 0f, 0f, 1f, 0f, color, m)
    // -Y bottom
    addQuad(-x, -y, -z, 0f, 1f, x, -y, -z, 1f, 1f, x, -y, z, 1f, 0f, -x, -y, z, 0f, 0f, 0f, -1f, 0f, color, m)
  }

  fun addSphere(
    r: Float,
    color: Int,
    tx: Float = 0f, ty: Float = 0f, tz: Float = 0f,
    sx: Float = 1f, sy: Float = 1f, sz: Float = 1f,
    segsW: Int = 10,
    segsH: Int = 8,
  ) {
    val m = makeTransform(tx, ty, tz, 0f, 0f, 0f, sx, sy, sz)
    val cr = ((color shr 16) and 0xFF) / 255f
    val cg = ((color shr 8) and 0xFF) / 255f
    val cb = (color and 0xFF) / 255f

    for (ih in 0 until segsH) {
      val phi0 = PI.toFloat() * ih / segsH
      val phi1 = PI.toFloat() * (ih + 1) / segsH
      val y0 = cos(phi0)
      val sr0 = sin(phi0)
      val y1 = cos(phi1)
      val sr1 = sin(phi1)
      val v0 = ih.toFloat() / segsH
      val v1 = (ih + 1).toFloat() / segsH

      for (iw in 0 until segsW) {
        val th0 = (2.0 * PI).toFloat() * iw / segsW
        val th1 = (2.0 * PI).toFloat() * (iw + 1) / segsW
        val u0 = iw.toFloat() / segsW
        val u1 = (iw + 1).toFloat() / segsW

        val nx00 = sr0 * cos(th0); val nz00 = sr0 * sin(th0)
        val nx10 = sr0 * cos(th1); val nz10 = sr0 * sin(th1)
        val nx01 = sr1 * cos(th0); val nz01 = sr1 * sin(th0)
        val nx11 = sr1 * cos(th1); val nz11 = sr1 * sin(th1)

        pushVertex(nx00 * r, y0 * r, nz00 * r, nx00, y0, nz00, u0, v0, cr, cg, cb, m)
        pushVertex(nx10 * r, y0 * r, nz10 * r, nx10, y0, nz10, u1, v0, cr, cg, cb, m)
        pushVertex(nx11 * r, y1 * r, nz11 * r, nx11, y1, nz11, u1, v1, cr, cg, cb, m)

        pushVertex(nx00 * r, y0 * r, nz00 * r, nx00, y0, nz00, u0, v0, cr, cg, cb, m)
        pushVertex(nx11 * r, y1 * r, nz11 * r, nx11, y1, nz11, u1, v1, cr, cg, cb, m)
        pushVertex(nx01 * r, y1 * r, nz01 * r, nx01, y1, nz01, u0, v1, cr, cg, cb, m)
      }
    }
  }

  fun addCylinder(
    rTop: Float, rBottom: Float, h: Float,
    color: Int,
    tx: Float = 0f, ty: Float = 0f, tz: Float = 0f,
    rxDeg: Float = 0f, ryDeg: Float = 0f, rzDeg: Float = 0f,
    segs: Int = 10,
  ) {
    val m = makeTransform(tx, ty, tz, rxDeg, ryDeg, rzDeg)
    val cr = ((color shr 16) and 0xFF) / 255f
    val cg = ((color shr 8) and 0xFF) / 255f
    val cb = (color and 0xFF) / 255f
    val hh = h * 0.5f
    val slope = (rBottom - rTop) / h.coerceAtLeast(0.001f)
    val nLen = sqrt(1f + slope * slope)

    for (i in 0 until segs) {
      val a0 = (2.0 * PI).toFloat() * i / segs
      val a1 = (2.0 * PI).toFloat() * (i + 1) / segs
      val c0 = cos(a0); val s0 = sin(a0)
      val c1 = cos(a1); val s1 = sin(a1)
      val u0 = i.toFloat() / segs
      val u1 = (i + 1).toFloat() / segs

      val nx0 = c0 / nLen; val nz0 = s0 / nLen; val ny = slope / nLen
      val nx1 = c1 / nLen; val nz1 = s1 / nLen

      // Side quad
      pushVertex(c0 * rBottom, -hh, s0 * rBottom, nx0, ny, nz0, u0, 1f, cr, cg, cb, m)
      pushVertex(c1 * rBottom, -hh, s1 * rBottom, nx1, ny, nz1, u1, 1f, cr, cg, cb, m)
      pushVertex(c1 * rTop, hh, s1 * rTop, nx1, ny, nz1, u1, 0f, cr, cg, cb, m)

      pushVertex(c0 * rBottom, -hh, s0 * rBottom, nx0, ny, nz0, u0, 1f, cr, cg, cb, m)
      pushVertex(c1 * rTop, hh, s1 * rTop, nx1, ny, nz1, u1, 0f, cr, cg, cb, m)
      pushVertex(c0 * rTop, hh, s0 * rTop, nx0, ny, nz0, u0, 0f, cr, cg, cb, m)

      // Top cap
      if (rTop > 0.001f) {
        pushVertex(0f, hh, 0f, 0f, 1f, 0f, 0.5f, 0.5f, cr, cg, cb, m)
        pushVertex(c1 * rTop, hh, s1 * rTop, 0f, 1f, 0f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f, cr, cg, cb, m)
        pushVertex(c0 * rTop, hh, s0 * rTop, 0f, 1f, 0f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f, cr, cg, cb, m)
      }
      // Bottom cap
      if (rBottom > 0.001f) {
        pushVertex(0f, -hh, 0f, 0f, -1f, 0f, 0.5f, 0.5f, cr, cg, cb, m)
        pushVertex(c0 * rBottom, -hh, s0 * rBottom, 0f, -1f, 0f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f, cr, cg, cb, m)
        pushVertex(c1 * rBottom, -hh, s1 * rBottom, 0f, -1f, 0f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f, cr, cg, cb, m)
      }
    }
  }

  fun addTorus(
    majorR: Float, minorR: Float,
    color: Int,
    tx: Float = 0f, ty: Float = 0f, tz: Float = 0f,
    rxDeg: Float = 0f, ryDeg: Float = 0f, rzDeg: Float = 0f,
    segMaj: Int = 16,
    segMin: Int = 8,
    arc: Float = (2.0 * PI).toFloat(),
  ) {
    val m = makeTransform(tx, ty, tz, rxDeg, ryDeg, rzDeg)
    val cr = ((color shr 16) and 0xFF) / 255f
    val cg = ((color shr 8) and 0xFF) / 255f
    val cb = (color and 0xFF) / 255f

    for (i in 0 until segMaj) {
      val u0 = arc * i / segMaj
      val u1 = arc * (i + 1) / segMaj
      val cu0 = cos(u0); val su0 = sin(u0)
      val cu1 = cos(u1); val su1 = sin(u1)

      for (j in 0 until segMin) {
        val v0 = (2.0 * PI).toFloat() * j / segMin
        val v1 = (2.0 * PI).toFloat() * (j + 1) / segMin
        val cv0 = cos(v0); val sv0 = sin(v0)
        val cv1 = cos(v1); val sv1 = sin(v1)

        val r0 = majorR + minorR * cv0
        val r1 = majorR + minorR * cv1

        val x00 = r0 * cu0; val y00 = r0 * su0; val z00 = minorR * sv0
        val nx00 = cv0 * cu0; val ny00 = cv0 * su0; val nz00 = sv0

        val x10 = r0 * cu1; val y10 = r0 * su1; val z10 = minorR * sv0
        val nx10 = cv0 * cu1; val ny10 = cv0 * su1; val nz10 = sv0

        val x11 = r1 * cu1; val y11 = r1 * su1; val z11 = minorR * sv1
        val nx11 = cv1 * cu1; val ny11 = cv1 * su1; val nz11 = sv1

        val x01 = r1 * cu0; val y01 = r1 * su0; val z01 = minorR * sv1
        val nx01 = cv1 * cu0; val ny01 = cv1 * su0; val nz01 = sv1

        pushVertex(x00, y00, z00, nx00, ny00, nz00, i.toFloat() / segMaj, j.toFloat() / segMin, cr, cg, cb, m)
        pushVertex(x10, y10, z10, nx10, ny10, nz10, (i + 1f) / segMaj, j.toFloat() / segMin, cr, cg, cb, m)
        pushVertex(x11, y11, z11, nx11, ny11, nz11, (i + 1f) / segMaj, (j + 1f) / segMin, cr, cg, cb, m)

        pushVertex(x00, y00, z00, nx00, ny00, nz00, i.toFloat() / segMaj, j.toFloat() / segMin, cr, cg, cb, m)
        pushVertex(x11, y11, z11, nx11, ny11, nz11, (i + 1f) / segMaj, (j + 1f) / segMin, cr, cg, cb, m)
        pushVertex(x01, y01, z01, nx01, ny01, nz01, i.toFloat() / segMaj, (j + 1f) / segMin, cr, cg, cb, m)
      }
    }
  }

  /**
   * Extrudes a convex 2D side profile (in Z-Y plane, width centered on X) with chamfered bevels.
   * Points are (z, y) ordered cleanly around the polygon perimeter.
   */
  fun addCarProfile(points: List<Pair<Float, Float>>, width: Float, bevel: Float, color: Int) {
    val halfW = width * 0.5f
    val innerW = (halfW - bevel).coerceAtLeast(0.01f)
    val n = points.size
    if (n < 3) return

    // Compute centroid for fan triangulation & bevel inset
    var cz = 0f; var cy = 0f
    for (p in points) { cz += p.first; cy += p.second }
    cz /= n; cy /= n

    // Inner shrunken loop for bevel edge
    val bevelPts = points.map { (z, y) ->
      val dz = z - cz; val dy = y - cy
      val len = sqrt(dz * dz + dy * dy).coerceAtLeast(0.001f)
      val scale = ((len - bevel * 0.6f) / len).coerceAtLeast(0.5f)
      Pair(cz + dz * scale, cy + dy * scale)
    }

    // Side faces (+X and -X)
    for (i in 0 until n) {
      val a = points[i]
      val b = points[(i + 1) % n]
      val ab = bevelPts[i]
      val bb = bevelPts[(i + 1) % n]

      // Fan on flat inner-beveled sides
      addTri(halfW, cy, cz, 1f, 0f, 0f, 0.5f, 0.5f,
        halfW, ab.second, ab.first, 1f, 0f, 0f, 0f, 0f,
        halfW, bb.second, bb.first, 1f, 0f, 0f, 1f, 0f, color)
      addTri(-halfW, cy, cz, -1f, 0f, 0f, 0.5f, 0.5f,
        -halfW, bb.second, bb.first, -1f, 0f, 0f, 1f, 0f,
        -halfW, ab.second, ab.first, -1f, 0f, 0f, 0f, 0f, color)

      // Edge strip normal
      val dz = b.first - a.first
      val dy = b.second - a.second
      var eny = dz
      var enz = -dy
      val el = sqrt(eny * eny + enz * enz).coerceAtLeast(0.001f)
      eny /= el; enz /= el
      // Ensure outward normal
      val midY = (a.second + b.second) * 0.5f - cy
      val midZ = (a.first + b.first) * 0.5f - cz
      if (eny * midY + enz * midZ < 0f) { eny = -eny; enz = -enz }

      // Main center strip
      addQuad(
        -innerW, a.second, a.first, 0f, 0f,
        innerW, a.second, a.first, 1f, 0f,
        innerW, b.second, b.first, 1f, 1f,
        -innerW, b.second, b.first, 0f, 1f,
        0f, eny, enz, color
      )
      // +X bevel strip
      addQuad(
        innerW, a.second, a.first, 0f, 0f,
        halfW, ab.second, ab.first, 0.2f, 0f,
        halfW, bb.second, bb.first, 0.2f, 1f,
        innerW, b.second, b.first, 0f, 1f,
        0.55f, eny * 0.83f, enz * 0.83f, color
      )
      // -X bevel strip
      addQuad(
        -halfW, ab.second, ab.first, 0f, 0f,
        -innerW, a.second, a.first, 0.2f, 0f,
        -innerW, b.second, b.first, 0.2f, 1f,
        -halfW, bb.second, bb.first, 0f, 1f,
        -0.55f, eny * 0.83f, enz * 0.83f, color
      )
    }
  }

  fun toFloatArray(): FloatArray = data.copyOf(size)

  fun build(dynamic: Boolean = false): Mesh = Mesh(toFloatArray(), dynamic)
}

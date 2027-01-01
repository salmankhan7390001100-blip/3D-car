package com.example.game.gl

import android.opengl.GLES20

fun compileShader(type: Int, source: String): Int {
  val shader = GLES20.glCreateShader(type)
  GLES20.glShaderSource(shader, source)
  GLES20.glCompileShader(shader)
  val status = IntArray(1)
  GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
  if (status[0] == 0) {
    val log = GLES20.glGetShaderInfoLog(shader)
    GLES20.glDeleteShader(shader)
    throw RuntimeException("Shader compile failed: $log")
  }
  return shader
}

fun linkProgram(vertSrc: String, fragSrc: String): Int {
  val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertSrc)
  val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragSrc)
  val program = GLES20.glCreateProgram()
  GLES20.glAttachShader(program, vs)
  GLES20.glAttachShader(program, fs)
  GLES20.glLinkProgram(program)
  val status = IntArray(1)
  GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
  if (status[0] == 0) {
    val log = GLES20.glGetProgramInfoLog(program)
    GLES20.glDeleteProgram(program)
    throw RuntimeException("Program link failed: $log")
  }
  GLES20.glDeleteShader(vs)
  GLES20.glDeleteShader(fs)
  return program
}

/**
 * Main sunset PBR-lite lit shader with:
 * - Hemisphere sky/ground lighting (#ffc9a8 / #402a40)
 * - Directional warm sunset sunlight (#ffa04d)
 * - Blinn-Phong specular + clearcoat environment reflection tint
 * - Vertex colors + optional texture + emissive + tint
 * - Exponential-smooth warm sunset fog (#e89066, 60m -> 230m)
 */
class LitShaderProgram {
  val program = linkProgram(VERT, FRAG)

  val aPos = GLES20.glGetAttribLocation(program, "aPos")
  val aNormal = GLES20.glGetAttribLocation(program, "aNormal")
  val aUv = GLES20.glGetAttribLocation(program, "aUv")
  val aColor = GLES20.glGetAttribLocation(program, "aColor")

  val uMvp = GLES20.glGetUniformLocation(program, "uMvp")
  val uModel = GLES20.glGetUniformLocation(program, "uModel")
  val uCamPos = GLES20.glGetUniformLocation(program, "uCamPos")
  val uSunDir = GLES20.glGetUniformLocation(program, "uSunDir")
  val uTint = GLES20.glGetUniformLocation(program, "uTint")
  val uEmissive = GLES20.glGetUniformLocation(program, "uEmissive")
  val uShininess = GLES20.glGetUniformLocation(program, "uShininess")
  val uSpecStrength = GLES20.glGetUniformLocation(program, "uSpecStrength")
  val uReflectStrength = GLES20.glGetUniformLocation(program, "uReflectStrength")
  val uUseTexture = GLES20.glGetUniformLocation(program, "uUseTexture")
  val uTex = GLES20.glGetUniformLocation(program, "uTex")
  val uFogEnable = GLES20.glGetUniformLocation(program, "uFogEnable")
  val uAlpha = GLES20.glGetUniformLocation(program, "uAlpha")
  val uWaterShimmer = GLES20.glGetUniformLocation(program, "uWaterShimmer")

  fun use() = GLES20.glUseProgram(program)

  fun setMaterial(
    tintR: Float = 1f, tintG: Float = 1f, tintB: Float = 1f,
    emissiveR: Float = 0f, emissiveG: Float = 0f, emissiveB: Float = 0f,
    shininess: Float = 16f,
    specStrength: Float = 0.12f,
    reflectStrength: Float = 0.0f,
    useTexture: Boolean = false,
    fogEnable: Boolean = true,
    alpha: Float = 1f,
    waterShimmer: Float = 0f,
  ) {
    GLES20.glUniform3f(uTint, tintR, tintG, tintB)
    GLES20.glUniform3f(uEmissive, emissiveR, emissiveG, emissiveB)
    GLES20.glUniform1f(uShininess, shininess)
    GLES20.glUniform1f(uSpecStrength, specStrength)
    GLES20.glUniform1f(uReflectStrength, reflectStrength)
    GLES20.glUniform1f(uUseTexture, if (useTexture) 1f else 0f)
    GLES20.glUniform1f(uFogEnable, if (fogEnable) 1f else 0f)
    GLES20.glUniform1f(uAlpha, alpha)
    GLES20.glUniform1f(uWaterShimmer, waterShimmer)
  }

  fun release() = GLES20.glDeleteProgram(program)

  companion object {
    private const val VERT = """
      uniform mat4 uMvp;
      uniform mat4 uModel;
      attribute vec3 aPos;
      attribute vec3 aNormal;
      attribute vec2 aUv;
      attribute vec3 aColor;
      varying vec3 vWorldPos;
      varying vec3 vNormal;
      varying vec2 vUv;
      varying vec3 vColor;
      void main() {
        vec4 worldPos = uModel * vec4(aPos, 1.0);
        vWorldPos = worldPos.xyz;
        vNormal = normalize(mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz) * aNormal);
        vUv = aUv;
        vColor = aColor;
        gl_Position = uMvp * vec4(aPos, 1.0);
      }
    """

    private const val FRAG = """
      precision mediump float;
      uniform vec3 uCamPos;
      uniform vec3 uSunDir;
      uniform vec3 uTint;
      uniform vec3 uEmissive;
      uniform float uShininess;
      uniform float uSpecStrength;
      uniform float uReflectStrength;
      uniform float uUseTexture;
      uniform sampler2D uTex;
      uniform float uFogEnable;
      uniform float uAlpha;
      uniform float uWaterShimmer;

      varying vec3 vWorldPos;
      varying vec3 vNormal;
      varying vec2 vUv;
      varying vec3 vColor;

      void main() {
        vec3 base = vColor * uTint;
        if (uUseTexture > 0.5) {
          base *= texture2D(uTex, vUv).rgb;
        }
        vec3 N = normalize(vNormal);
        vec3 L = normalize(uSunDir);
        vec3 V = normalize(uCamPos - vWorldPos);
        vec3 H = normalize(L + V);

        // Hemisphere ambient: warm peach sky (#ffc9a8) / deep plum ground (#402a40)
        float hemiMix = N.y * 0.5 + 0.5;
        vec3 hemiColor = mix(vec3(0.25, 0.165, 0.25), vec3(1.0, 0.788, 0.659), hemiMix) * 0.78;

        // Warm sunset directional light (#ffa04d)
        float diff = max(dot(N, L), 0.0);
        vec3 sunColor = vec3(1.0, 0.627, 0.302) * diff * 1.12;

        // Subtle fill light from behind-left dusk sky for crisp silhouettes
        float fill = max(dot(N, normalize(vec3(-0.5, 0.4, -0.7))), 0.0);
        vec3 fillColor = vec3(0.62, 0.45, 0.68) * fill * 0.28;

        // Specular highlight
        float spec = pow(max(dot(N, H), 0.0), uShininess) * uSpecStrength;
        vec3 specColor = vec3(1.0, 0.88, 0.72) * spec;

        // Clearcoat sunset environment reflection approximation
        vec3 R = reflect(-V, N);
        float ry = clamp(R.y * 0.5 + 0.5, 0.0, 1.0);
        vec3 envColor = mix(
          vec3(0.35, 0.22, 0.20),
          mix(vec3(1.0, 0.78, 0.54), vec3(0.416, 0.353, 0.627), smoothstep(0.48, 0.92, ry)),
          smoothstep(0.32, 0.52, ry)
        );
        float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0);
        vec3 reflColor = envColor * uReflectStrength * (0.35 + 0.65 * fresnel);

        // Optional shimmering sunlight sparkle on road puddles
        if (uWaterShimmer > 0.5 && base.b > base.r * 1.15) {
          float ripple = sin(vWorldPos.x * 2.2 + vWorldPos.z * 3.1) * 0.5 + 0.5;
          specColor += vec3(0.55, 0.85, 1.0) * ripple * 0.22;
        }

        vec3 lit = base * (hemiColor + sunColor + fillColor) + specColor + reflColor + uEmissive;

        // Distance-based warm sunset fog (#e89066, 60 -> 230)
        if (uFogEnable > 0.5) {
          float dist = length(vWorldPos - uCamPos);
          float fogFactor = clamp((dist - 58.0) / 172.0, 0.0, 1.0);
          fogFactor = fogFactor * fogFactor * 0.88;
          vec3 fogColor = vec3(0.910, 0.565, 0.400);
          lit = mix(lit, fogColor, fogFactor);
        }

        gl_FragColor = vec4(lit, uAlpha);
      }
    """
  }
}

/**
 * Fullscreen sunset gradient sky shader with glowing sun disc and horizon halo.
 */
class SkyShaderProgram {
  val program = linkProgram(VERT, FRAG)
  val aPos = GLES20.glGetAttribLocation(program, "aPos")
  val uPitchOffset = GLES20.glGetUniformLocation(program, "uPitchOffset")
  val uSunScreenPos = GLES20.glGetUniformLocation(program, "uSunScreenPos")
  val uAspect = GLES20.glGetUniformLocation(program, "uAspect")

  fun use() = GLES20.glUseProgram(program)
  fun release() = GLES20.glDeleteProgram(program)

  companion object {
    private const val VERT = """
      attribute vec2 aPos;
      varying vec2 vUv;
      void main() {
        vUv = aPos * 0.5 + 0.5;
        gl_Position = vec4(aPos, 0.9999, 1.0);
      }
    """
    private const val FRAG = """
      precision mediump float;
      uniform float uPitchOffset;
      uniform vec2 uSunScreenPos;
      uniform float uAspect;
      varying vec2 vUv;
      void main() {
        float y = clamp(vUv.y + uPitchOffset, 0.0, 1.0);
        // Deep violet dusk (#2d1b55) -> Crimson rose (#c8506a) -> Golden apricot (#ffb367)
        vec3 topCol = vec3(0.176, 0.106, 0.333);
        vec3 midCol = vec3(0.784, 0.314, 0.416);
        vec3 lowCol = vec3(1.0, 0.702, 0.404);
        vec3 horizonCol = vec3(0.910, 0.565, 0.400);

        vec3 col;
        if (y > 0.65) {
          col = mix(midCol, topCol, smoothstep(0.65, 1.0, y));
        } else if (y > 0.42) {
          col = mix(lowCol, midCol, smoothstep(0.42, 0.65, y));
        } else {
          col = mix(horizonCol, lowCol, smoothstep(0.28, 0.42, y));
        }

        // Warm sunset sun disc and atmospheric halo
        vec2 diff = vUv - uSunScreenPos;
        diff.x *= uAspect;
        float d = length(diff);
        float halo = exp(-d * 4.5) * 0.55;
        float disc = 1.0 - smoothstep(0.068, 0.082, d);
        col += vec3(1.0, 0.76, 0.45) * halo;
        col = mix(col, vec3(1.0, 0.90, 0.65), disc);

        // Soft wispy sunset clouds
        float cloudBand = smoothstep(0.46, 0.62, y) * (1.0 - smoothstep(0.62, 0.86, y));
        float w = sin(vUv.x * 14.0 + y * 9.0) * sin(vUv.x * 29.0 - y * 5.0);
        col += vec3(1.0, 0.72, 0.56) * max(0.0, w) * cloudBand * 0.11;

        gl_FragColor = vec4(col, 1.0);
      }
    """
  }
}

package com.example.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural real-time audio synthesizer matching Rohi Rally's Web Audio engine:
 * - Filtered sawtooth engine note shifting across gears 1..4 + Reverse
 * - High-Q bandpass tire skid screech when braking at speed on dry road
 * - Water splash hiss when driving through puddles
 * - Crash impact burst noise
 */
class RallyAudioEngine {
  private val sampleRate = 22050
  private val running = AtomicBoolean(false)
  private val muted = AtomicBoolean(false)
  private val engineActive = AtomicBoolean(false)

  // Fixed-point parameters for lock-free updates from game loop
  private val engineFreqX10 = AtomicInteger(550)
  private val engineGainX1000 = AtomicInteger(0)
  private val skidGainX1000 = AtomicInteger(0)
  private val waterGainX1000 = AtomicInteger(0)
  private val crashTrigger = AtomicInteger(0)

  private var audioThread: Thread? = null

  fun start() {
    if (running.getAndSet(true)) return
    val minBuf = AudioTrack.getMinBufferSize(
      sampleRate,
      AudioFormat.CHANNEL_OUT_MONO,
      AudioFormat.ENCODING_PCM_16BIT
    ).coerceAtLeast(1024)

    audioThread = Thread({
      val track = try {
        AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_GAME)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(sampleRate)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build()
          )
          .setBufferSizeInBytes(minBuf * 2)
          .setTransferMode(AudioTrack.MODE_STREAM)
          .build()
      } catch (_: Exception) {
        running.set(false)
        return@Thread
      }

      val chunkSize = 512
      val pcm = ShortArray(chunkSize)
      val rng = Random(1337)

      var phase = 0.0
      var lpState = 0.0
      var bpState = 0.0
      var bpPrev = 0.0
      var crashRemaining = 0
      var crashTotal = (sampleRate * 0.45).toInt()
      var smoothGain = 0.0
      var smoothFreq = 55.0

      try {
        track.play()
        val lpAlpha = (2.0 * PI * 480.0 / sampleRate).coerceIn(0.05, 0.85)
        while (running.get()) {
          val isMuted = muted.get() || !engineActive.get()
          val targetFreq = engineFreqX10.get() / 10.0
          val targetGain = if (isMuted) 0.0 else engineGainX1000.get() / 1000.0
          val skidG = if (isMuted) 0.0 else skidGainX1000.get() / 1000.0
          val waterG = if (isMuted) 0.0 else waterGainX1000.get() / 1000.0

          if (crashTrigger.getAndSet(0) > 0 && !muted.get()) {
            crashRemaining = crashTotal
          }

          for (i in 0 until chunkSize) {
            smoothFreq += (targetFreq - smoothFreq) * 0.006
            smoothGain += (targetGain - smoothGain) * 0.01

            // Sawtooth engine waveform
            phase += smoothFreq / sampleRate
            if (phase >= 1.0) phase -= 1.0
            val saw = phase * 2.0 - 1.0
            // One-pole low-pass filter (~480 Hz warm rumble)
            lpState += lpAlpha * (saw - lpState)
            var sample = lpState * smoothGain

            // Subtle second harmonic growl
            sample += sin(phase * 4.0 * PI) * smoothGain * 0.14

            val white = rng.nextDouble(-1.0, 1.0)

            // Tire skid high-pitched resonant screech
            if (skidG > 0.001) {
              bpState = 0.65 * bpState + 0.35 * (white - bpPrev)
              bpPrev = white
              sample += bpState * skidG * 0.9
            }

            // Water splash hiss
            if (waterG > 0.001) {
              sample += white * waterG * 0.55
            }

            // Crash burst decay
            if (crashRemaining > 0) {
              val env = crashRemaining.toDouble() / crashTotal
              sample += white * env * env * 0.85
              crashRemaining--
            }

            val clamped = max(-0.98, min(0.98, sample))
            pcm[i] = (clamped * 32767.0).toInt().toShort()
          }
          track.write(pcm, 0, chunkSize)
        }
      } catch (_: Exception) {
        // Ignore teardown exceptions
      } finally {
        try {
          track.stop()
          track.release()
        } catch (_: Exception) {
        }
      }
    }, "RohiRallyAudio").also { it.start() }
  }

  fun update(
    speedAbs: Float,
    gear: Int,
    gasPressed: Boolean,
    braking: Boolean,
    inWater: Boolean,
    airborne: Boolean,
    active: Boolean,
  ) {
    engineActive.set(active)
    if (!active) {
      engineGainX1000.set(0)
      skidGainX1000.set(0)
      waterGainX1000.set(0)
      return
    }
    val freq = 50f + (speedAbs - gear * 9f).coerceAtLeast(0f) * 9f + gear * 14f
    val gain = (0.08f + speedAbs / 240f + if (gasPressed) 0.08f else 0f).coerceIn(0f, 0.38f)
    engineFreqX10.set((freq * 10f).toInt())
    engineGainX1000.set((gain * 1000f).toInt())

    val skid = if (braking && !airborne && speedAbs > 6f && !inWater) 0.18f else 0f
    skidGainX1000.set((skid * 1000f).toInt())

    val water = if (inWater && !airborne && speedAbs > 3f) (speedAbs / 45f).coerceIn(0.05f, 0.28f) else 0f
    waterGainX1000.set((water * 1000f).toInt())
  }

  fun triggerCrash() {
    crashTrigger.set(1)
  }

  fun setMuted(isMuted: Boolean) {
    muted.set(isMuted)
  }

  fun stop() {
    running.set(false)
    audioThread?.interrupt()
    audioThread = null
  }
}

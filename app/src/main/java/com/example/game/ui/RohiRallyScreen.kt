package com.example.game.ui

import android.opengl.GLSurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.game.RallyViewModel
import com.example.game.model.GamePhase
import com.example.game.model.HudSnapshot
import com.example.game.world.WorldRenderer
import com.example.ui.theme.AmberGauge
import com.example.ui.theme.BrakeRed
import com.example.ui.theme.DesertSand
import com.example.ui.theme.DuskViolet
import com.example.ui.theme.HudBorder
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudSurfaceStrong
import com.example.ui.theme.JungleGreen
import com.example.ui.theme.OnHud
import com.example.ui.theme.OnHudMuted
import com.example.ui.theme.RallyRed
import com.example.ui.theme.SunGlow
import com.example.ui.theme.SunsetGold
import com.example.ui.theme.WaterCyan
import java.util.Locale

@Composable
fun RohiRallyScreen(viewModel: RallyViewModel) {
  val hud by viewModel.hudState.collectAsStateWithLifecycle()
  val crashPulse by viewModel.crashPulse.collectAsStateWithLifecycle()
  val haptic = LocalHapticFeedback.current
  val lifecycleOwner = LocalLifecycleOwner.current

  LaunchedEffect(crashPulse) {
    if (crashPulse > 0) {
      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
  }

  // Handle back button during gameplay / overlays
  BackHandler(enabled = hud.phase != GamePhase.TITLE) {
    when (hud.phase) {
      GamePhase.PLAYING -> viewModel.togglePause()
      GamePhase.PAUSED -> viewModel.togglePause()
      GamePhase.FINISHED, GamePhase.WRECKED -> viewModel.returnToTitle()
      GamePhase.TITLE -> Unit
    }
  }

  val renderer = remember(viewModel) {
    WorldRenderer(
      sim = viewModel.simulation,
      onHudUpdate = viewModel::onSnapshot,
    )
  }

  val glViewRef = remember { arrayOfNulls<GLSurfaceView>(1) }
  val hasBeenPaused = remember { booleanArrayOf(false) }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isCompactHeight = maxHeight < 520.dp

    // Full-bleed live 3D OpenGL ES world
    AndroidView(
      factory = { context ->
        GLSurfaceView(context).apply {
          holder.setFormat(android.graphics.PixelFormat.OPAQUE)
          setEGLContextClientVersion(2)
          setEGLConfigChooser(8, 8, 8, 0, 16, 0)
          preserveEGLContextOnPause = true
          setRenderer(renderer)
          renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
          glViewRef[0] = this
        }
      },
      modifier = Modifier.fillMaxSize(),
    )

    // Lifecycle sync for GL/Audio/Sensor
    DisposableEffect(lifecycleOwner) {
      val observer = LifecycleEventObserver { _, event ->
        when (event) {
          Lifecycle.Event.ON_RESUME -> {
            if (hasBeenPaused[0]) {
              glViewRef[0]?.onResume()
              hasBeenPaused[0] = false
            }
            viewModel.onResume()
          }
          Lifecycle.Event.ON_PAUSE -> {
            hasBeenPaused[0] = true
            glViewRef[0]?.onPause()
            viewModel.onPause()
          }
          else -> Unit
        }
      }
      lifecycleOwner.lifecycle.addObserver(observer)
      onDispose {
        lifecycleOwner.lifecycle.removeObserver(observer)
      }
    }

    // Top-right quick utility bar + Active Race HUD
    Box(
      modifier = Modifier
        .fillMaxSize()
        .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
      if (hud.phase == GamePhase.PLAYING || hud.phase == GamePhase.FINISHED) {
        ActiveRaceHud(
          hud = hud,
          isCompactHeight = isCompactHeight,
          onPause = viewModel::togglePause,
          onCamera = viewModel::cycleCamera,
          onMute = viewModel::toggleMute,
          onTilt = viewModel::toggleTilt,
        )
      }

      if (hud.phase == GamePhase.PLAYING) {
        RallyControlsOverlay(
          input = viewModel.input,
          tiltEnabled = hud.tiltEnabled,
          isCompactHeight = isCompactHeight,
          modifier = Modifier.align(Alignment.BottomCenter),
        )
      }

      // Title Overlay over live animated sunset highway
      AnimatedVisibility(
        visible = hud.phase == GamePhase.TITLE,
        enter = fadeIn() + scaleIn(initialScale = 0.94f),
        exit = fadeOut() + scaleOut(targetScale = 0.96f),
      ) {
        TitleOverlay(
          hud = hud,
          onStartRace = viewModel::startRace,
          onCycleCamera = viewModel::cycleCamera,
          onToggleMute = viewModel::toggleMute,
          onToggleTilt = viewModel::toggleTilt,
        )
      }

      // Pause Overlay
      AnimatedVisibility(
        visible = hud.phase == GamePhase.PAUSED,
        enter = fadeIn(),
        exit = fadeOut(),
      ) {
        PauseOverlay(
          onResume = viewModel::togglePause,
          onRestart = viewModel::startRace,
          onMenu = viewModel::returnToTitle,
        )
      }

      // Finish Overlay
      AnimatedVisibility(
        visible = hud.phase == GamePhase.FINISHED,
        enter = fadeIn() + scaleIn(initialScale = 0.9f),
        exit = fadeOut(),
      ) {
        FinishOverlay(
          hud = hud,
          onRaceAgain = viewModel::startRace,
          onMenu = viewModel::returnToTitle,
        )
      }

      // Wrecked Overlay
      AnimatedVisibility(
        visible = hud.phase == GamePhase.WRECKED,
        enter = fadeIn() + scaleIn(initialScale = 0.9f),
        exit = fadeOut(),
      ) {
        WreckedOverlay(
          hud = hud,
          onRestart = viewModel::startRace,
          onMenu = viewModel::returnToTitle,
        )
      }
    }
  }
}

@Composable
private fun ActiveRaceHud(
  hud: HudSnapshot,
  isCompactHeight: Boolean,
  onPause: () -> Unit,
  onCamera: () -> Unit,
  onMute: () -> Unit,
  onTilt: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 12.dp, vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      // Left: Biome pill + Car Integrity (HP) bar
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
          color = HudSurface,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.dp, if (hud.isJungle) JungleGreen else DesertSand),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(
              imageVector = if (hud.isJungle) Icons.Rounded.Forest else Icons.Rounded.WbSunny,
              contentDescription = null,
              tint = if (hud.isJungle) JungleGreen else DesertSand,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = stringResource(if (hud.isJungle) R.string.lbl_jungle else R.string.lbl_rohi),
              style = MaterialTheme.typography.labelMedium,
              color = OnHud,
            )
          }
        }

        // HP bar
        Surface(
          color = HudSurface,
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, HudBorder),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.DirectionsCar,
              contentDescription = stringResource(R.string.cd_car_health),
              tint = if (hud.hp < 35) BrakeRed else AmberGauge,
              modifier = Modifier.size(14.dp),
            )
            Box(
              modifier = Modifier
                .width(56.dp)
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0x66000000)),
            ) {
              Box(
                modifier = Modifier
                  .fillMaxWidth(hud.hp / 100f)
                  .height(7.dp)
                  .clip(RoundedCornerShape(4.dp))
                  .background(
                    when {
                      hud.hp < 35 -> BrakeRed
                      hud.hp < 65 -> SunsetGold
                      else -> JungleGreen
                    }
                  ),
              )
            }
            Text(
              text = "${hud.hp}%",
              style = MaterialTheme.typography.labelSmall,
              color = if (hud.hp < 35) BrakeRed else OnHud,
            )
          }
        }
      }

      // Right: Quick action buttons (all >= 48dp touch targets)
      Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        HudIconChip(
          icon = Icons.Rounded.Videocam,
          contentDesc = stringResource(R.string.cd_camera),
          testTag = "camera_button",
          onClick = onCamera,
          active = false,
        )
        HudIconChip(
          icon = Icons.Rounded.ScreenRotation,
          contentDesc = stringResource(R.string.cd_tilt),
          testTag = "tilt_button",
          onClick = onTilt,
          active = hud.tiltEnabled,
        )
        HudIconChip(
          icon = if (hud.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
          contentDesc = stringResource(R.string.cd_sound),
          testTag = "sound_button",
          onClick = onMute,
          active = !hud.muted,
        )
        HudIconChip(
          icon = Icons.Rounded.Pause,
          contentDesc = stringResource(R.string.cd_pause),
          testTag = "pause_button",
          onClick = onPause,
          active = false,
        )
      }
    }

    Spacer(modifier = Modifier.height(if (isCompactHeight) 2.dp else 6.dp))

    // Center Speedometer & Segmented RPM Gauge
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .widthIn(max = 320.dp)
        .fillMaxWidth(),
    ) {
      Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "${hud.speedKmh}",
          style = MaterialTheme.typography.displayMedium.copy(
            fontSize = if (isCompactHeight) 32.sp else 44.sp,
          ),
          color = if (hud.braking) BrakeRed else SunGlow,
        )
        Column(modifier = Modifier.padding(bottom = 5.dp)) {
          Text(
            text = stringResource(R.string.lbl_kmh),
            style = MaterialTheme.typography.labelSmall,
            color = OnHudMuted,
          )
          Text(
            text = "${stringResource(R.string.lbl_gear)} ${hud.gearLabel}",
            style = MaterialTheme.typography.labelMedium,
            color = if (hud.isReverse) SunsetGold else AmberGauge,
          )
        }
      }

      // 16-segment speed/RPM bar
      Row(
        modifier = Modifier
          .fillMaxWidth(0.85f)
          .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        val litCount = (hud.speedRatio * 16f).toInt().coerceIn(0, 16)
        for (i in 0 until 16) {
          val lit = i < litCount
          val segColor = when {
            !lit -> Color(0x44FFFFFF)
            hud.braking -> BrakeRed
            i >= 13 -> Color(0xFFFF5240)
            i >= 9 -> SunsetGold
            else -> AmberGauge
          }
          Box(
            modifier = Modifier
              .weight(1f)
              .height(6.dp)
              .clip(RoundedCornerShape(2.dp))
              .background(segColor),
          )
        }
      }

      // Race Progress Bar + Distance & Gap vs Blue Rival
      RaceProgressRibbon(
        playerProgress = hud.progress,
        rivalProgress = hud.rivalProgress,
        modifier = Modifier
          .fillMaxWidth(0.92f)
          .padding(top = 4.dp),
      )

      Row(
        modifier = Modifier
          .fillMaxWidth(0.92f)
          .padding(top = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = if (hud.playerAhead) "Aap aage: ${hud.gapMeters} m" else "Aap peeche: ${hud.gapMeters} m",
          style = MaterialTheme.typography.labelSmall,
          color = if (hud.playerAhead) AmberGauge else Color(0xFF8EC5FF),
        )
        Text(
          text = "${stringResource(R.string.lbl_tay)}: ${hud.distanceDone} m  |  ${stringResource(R.string.lbl_baqi)}: ${hud.distanceLeft} m",
          style = MaterialTheme.typography.labelSmall,
          color = OnHudMuted,
        )
      }

      // Dynamic water splash / brake / offroad badge
      AnimatedVisibility(visible = hud.inWater || hud.braking || hud.airborne) {
        Row(
          modifier = Modifier.padding(top = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (hud.inWater) {
            StatusPill(text = "SPLASH", color = WaterCyan, icon = Icons.Rounded.WaterDrop)
          }
          if (hud.braking) {
            StatusPill(text = stringResource(R.string.lbl_brake), color = BrakeRed, icon = Icons.Rounded.Warning)
          }
          if (hud.airborne) {
            StatusPill(text = "AIR!", color = SunGlow, icon = Icons.Rounded.SportsScore)
          }
        }
      }
    }
  }
}

@Composable
private fun StatusPill(
  text: String,
  color: Color,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
  Surface(
    color = color.copy(alpha = 0.28f),
    shape = RoundedCornerShape(10.dp),
    border = BorderStroke(1.dp, color),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
      Text(text = text, style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
  }
}

@Composable
private fun HudIconChip(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  contentDesc: String,
  testTag: String,
  onClick: () -> Unit,
  active: Boolean,
) {
  IconButton(
    onClick = onClick,
    modifier = Modifier
      .testTag(testTag)
      .clip(CircleShape)
      .background(if (active) AmberGauge.copy(alpha = 0.28f) else HudSurface)
      .border(1.dp, if (active) AmberGauge else HudBorder, CircleShape),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = contentDesc,
      tint = if (active) AmberGauge else OnHud,
      modifier = Modifier.size(21.dp),
    )
  }
}

@Composable
private fun TitleOverlay(
  hud: HudSnapshot,
  onStartRace: () -> Unit,
  onCycleCamera: () -> Unit,
  onToggleMute: () -> Unit,
  onToggleTilt: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(
            Color(0x661E113A),
            Color.Transparent,
            Color(0x881A0E2B),
          )
        )
      )
      .padding(horizontal = 24.dp, vertical = 28.dp),
  ) {
    // Top-right quick settings row
    Row(
      modifier = Modifier.align(Alignment.TopEnd),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      HudIconChip(
        icon = Icons.Rounded.Videocam,
        contentDesc = stringResource(R.string.cd_camera),
        testTag = "title_camera_button",
        onClick = onCycleCamera,
        active = false,
      )
      HudIconChip(
        icon = Icons.Rounded.ScreenRotation,
        contentDesc = stringResource(R.string.cd_tilt),
        testTag = "title_tilt_button",
        onClick = onToggleTilt,
        active = hud.tiltEnabled,
      )
      HudIconChip(
        icon = if (hud.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
        contentDesc = stringResource(R.string.cd_sound),
        testTag = "title_sound_button",
        onClick = onToggleMute,
        active = !hud.muted,
      )
    }

    // Hero title at upper center so the live cruising sports car shines cleanly below!
    Column(
      modifier = Modifier
        .align(Alignment.TopCenter)
        .padding(top = 56.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Surface(
        color = RallyRed.copy(alpha = 0.85f),
        shape = RoundedCornerShape(20.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Flag,
            contentDescription = null,
            tint = AmberGauge,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = "6000M SUNSET RACE",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
          )
        }
      }
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = "ROHI RALLY",
        style = MaterialTheme.typography.displayLarge.copy(fontSize = 46.sp),
        color = SunGlow,
        textAlign = TextAlign.Center,
      )
      Text(
        text = stringResource(R.string.tagline),
        style = MaterialTheme.typography.titleMedium,
        color = OnHud,
        textAlign = TextAlign.Center,
      )
      hud.bestTimeSec?.let { best ->
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
          color = HudSurfaceStrong,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.dp, AmberGauge),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.EmojiEvents,
              contentDescription = null,
              tint = AmberGauge,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = "${stringResource(R.string.lbl_best)}: ${formatTime(best)}",
              style = MaterialTheme.typography.labelMedium,
              color = AmberGauge,
            )
          }
        }
      }
    }

    // Bottom CTA cluster
    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .widthIn(max = 360.dp)
        .fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Button(
        onClick = onStartRace,
        colors = ButtonDefaults.buttonColors(
          containerColor = RallyRed,
          contentColor = Color.White,
        ),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(2.dp, AmberGauge),
        modifier = Modifier
          .fillMaxWidth()
          .height(58.dp)
          .testTag("start_race_button"),
      ) {
        Icon(imageVector = Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(28.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.btn_start_race),
          style = MaterialTheme.typography.titleLarge,
        )
      }

      Text(
        text = "Camera: ${hud.cameraMode.label}  •  16 Animals  •  Rohi & Jungle",
        style = MaterialTheme.typography.labelSmall,
        color = OnHudMuted,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun PauseOverlay(
  onResume: () -> Unit,
  onRestart: () -> Unit,
  onMenu: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0x88120B1E)),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = HudSurfaceStrong,
      shape = RoundedCornerShape(24.dp),
      border = BorderStroke(1.5.dp, HudBorder),
      modifier = Modifier
        .widthIn(max = 340.dp)
        .padding(24.dp),
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = stringResource(R.string.lbl_paused),
          style = MaterialTheme.typography.headlineMedium,
          color = SunGlow,
        )
        Button(
          onClick = onResume,
          colors = ButtonDefaults.buttonColors(containerColor = RallyRed, contentColor = Color.White),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("resume_button"),
        ) {
          Icon(Icons.Rounded.PlayArrow, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.btn_resume), style = MaterialTheme.typography.labelLarge)
        }
        OutlinedButton(
          onClick = onRestart,
          border = BorderStroke(1.dp, AmberGauge),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("pause_restart_button"),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = null, tint = AmberGauge)
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.btn_race_again), style = MaterialTheme.typography.labelLarge, color = AmberGauge)
        }
        OutlinedButton(
          onClick = onMenu,
          border = BorderStroke(1.dp, HudBorder),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("pause_menu_button"),
        ) {
          Text(stringResource(R.string.btn_menu), style = MaterialTheme.typography.labelLarge, color = OnHud)
        }
      }
    }
  }
}

@Composable
private fun FinishOverlay(
  hud: HudSnapshot,
  onRaceAgain: () -> Unit,
  onMenu: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0x66120B1E)),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = HudSurfaceStrong,
      shape = RoundedCornerShape(26.dp),
      border = BorderStroke(2.dp, if (hud.playerWon == true) AmberGauge else WaterCyan),
      modifier = Modifier
        .widthIn(max = 360.dp)
        .padding(24.dp),
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = if (hud.playerWon == true) Icons.Rounded.EmojiEvents else Icons.Rounded.Flag,
          contentDescription = null,
          tint = if (hud.playerWon == true) AmberGauge else WaterCyan,
          modifier = Modifier.size(48.dp),
        )
        Text(
          text = stringResource(R.string.lbl_finish_title),
          style = MaterialTheme.typography.headlineMedium,
          color = SunGlow,
        )
        Text(
          text = hud.winnerMessage,
          style = MaterialTheme.typography.titleLarge,
          color = if (hud.playerWon == true) AmberGauge else Color(0xFF8EC5FF),
          textAlign = TextAlign.Center,
        )
        if (hud.isNewBest) {
          Surface(
            color = AmberGauge.copy(alpha = 0.22f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, AmberGauge),
          ) {
            Text(
              text = stringResource(R.string.lbl_new_best),
              style = MaterialTheme.typography.labelMedium,
              color = AmberGauge,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            )
          }
        }
        Text(
          text = "Waqt: ${formatTime(hud.timeSec)}   •   HP: ${hud.hp}%",
          style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
          color = OnHud,
        )
        hud.bestTimeSec?.let { best ->
          Text(
            text = "${stringResource(R.string.lbl_best)}: ${formatTime(best)}",
            style = MaterialTheme.typography.labelMedium,
            color = OnHudMuted,
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Button(
          onClick = onRaceAgain,
          colors = ButtonDefaults.buttonColors(containerColor = RallyRed, contentColor = Color.White),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("finish_restart_button"),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.btn_race_again), style = MaterialTheme.typography.labelLarge)
        }
        OutlinedButton(
          onClick = onMenu,
          border = BorderStroke(1.dp, HudBorder),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("finish_menu_button"),
        ) {
          Text(stringResource(R.string.btn_menu), style = MaterialTheme.typography.labelLarge, color = OnHud)
        }
      }
    }
  }
}

@Composable
private fun WreckedOverlay(
  hud: HudSnapshot,
  onRestart: () -> Unit,
  onMenu: () -> Unit,
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0x99200A14)),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = HudSurfaceStrong,
      shape = RoundedCornerShape(26.dp),
      border = BorderStroke(2.dp, BrakeRed),
      modifier = Modifier
        .widthIn(max = 350.dp)
        .padding(24.dp),
    ) {
      Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Warning,
          contentDescription = null,
          tint = BrakeRed,
          modifier = Modifier.size(48.dp),
        )
        Text(
          text = stringResource(R.string.lbl_wrecked),
          style = MaterialTheme.typography.headlineMedium,
          color = BrakeRed,
          textAlign = TextAlign.Center,
        )
        Text(
          text = stringResource(R.string.lbl_wrecked_sub),
          style = MaterialTheme.typography.bodyLarge,
          color = OnHudMuted,
          textAlign = TextAlign.Center,
        )
        Text(
          text = "${stringResource(R.string.lbl_tay)}: ${hud.distanceDone} m / 6000 m",
          style = MaterialTheme.typography.titleMedium,
          color = DuskViolet.copy(alpha = 0f).let { AmberGauge },
        )
        Spacer(modifier = Modifier.height(6.dp))
        Button(
          onClick = onRestart,
          colors = ButtonDefaults.buttonColors(containerColor = RallyRed, contentColor = Color.White),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("wrecked_restart_button"),
        ) {
          Icon(Icons.Rounded.Refresh, contentDescription = null)
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.btn_race_again), style = MaterialTheme.typography.labelLarge)
        }
        OutlinedButton(
          onClick = onMenu,
          border = BorderStroke(1.dp, HudBorder),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("wrecked_menu_button"),
        ) {
          Text(stringResource(R.string.btn_menu), style = MaterialTheme.typography.labelLarge, color = OnHud)
        }
      }
    }
  }
}

private fun formatTime(sec: Float): String {
  val total = sec.coerceAtLeast(0f)
  val mins = (total / 60f).toInt()
  val rem = total - mins * 60f
  return if (mins > 0) {
    String.format(Locale.US, "%d:%04.1f", mins, rem)
  } else {
    String.format(Locale.US, "%.1f sec", rem)
  }
}

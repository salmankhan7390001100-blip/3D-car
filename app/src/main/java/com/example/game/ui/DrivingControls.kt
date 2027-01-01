package com.example.game.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowUp
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.model.InputState
import com.example.ui.theme.AmberGauge
import com.example.ui.theme.BrakeRed
import com.example.ui.theme.HudSurface
import com.example.ui.theme.OnHud
import com.example.ui.theme.RallyRed
import com.example.ui.theme.SunsetGold
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Multi-touch holdable control pad designed specifically for simultaneous
 * steering + accelerating/braking on touch screens.
 */
@Composable
fun HoldControlButton(
  targetFlag: AtomicBoolean,
  label: String,
  icon: ImageVector,
  contentDesc: String,
  testTag: String,
  accentColor: Color,
  modifier: Modifier = Modifier,
  height: Dp = 74.dp,
  width: Dp = 80.dp,
  isPrimary: Boolean = false,
) {
  var pressed by remember { mutableStateOf(false) }

  // Ensure flag resets if composable leaves composition while pressed
  DisposableEffect(targetFlag) {
    onDispose {
      targetFlag.set(false)
    }
  }

  val scale by animateFloatAsState(
    targetValue = if (pressed) 0.93f else 1f,
    animationSpec = spring(stiffness = 700f),
    label = "btn_scale",
  )
  val bgColor by animateColorAsState(
    targetValue = when {
      pressed && isPrimary -> accentColor.copy(alpha = 0.88f)
      pressed -> accentColor.copy(alpha = 0.52f)
      isPrimary -> accentColor.copy(alpha = 0.36f)
      else -> HudSurface
    },
    label = "btn_bg",
  )
  val borderColor by animateColorAsState(
    targetValue = if (pressed) accentColor else accentColor.copy(alpha = 0.60f),
    label = "btn_border",
  )

  Box(
    modifier = modifier
      .scale(scale)
      .width(width)
      .height(height)
      .clip(RoundedCornerShape(18.dp))
      .background(bgColor)
      .border(BorderStroke(if (pressed) 2.5.dp else 1.5.dp, borderColor), RoundedCornerShape(18.dp))
      .semantics { contentDescription = contentDesc }
      .testTag(testTag)
      .pointerInput(targetFlag) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false)
          pressed = true
          targetFlag.set(true)
          waitForUpOrCancellation()
          pressed = false
          targetFlag.set(false)
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (pressed || isPrimary) Color.White else OnHud,
        modifier = Modifier.size(if (label.isEmpty()) 38.dp else 24.dp),
      )
      if (label.isNotEmpty()) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge,
          color = if (pressed || isPrimary) Color.White else OnHud,
        )
      }
    }
  }
}

@Composable
fun RallyControlsOverlay(
  input: InputState,
  tiltEnabled: Boolean,
  isCompactHeight: Boolean,
  modifier: Modifier = Modifier,
) {
  val pedalH = if (isCompactHeight) 62.dp else 76.dp
  val steerW = if (isCompactHeight) 74.dp else 82.dp
  val pedalW = if (isCompactHeight) 76.dp else 86.dp

  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 14.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Bottom,
  ) {
    // Left side: Steering arrows (subtle translucent if tilt steering is active, still usable!)
    Row(
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.Bottom,
    ) {
      HoldControlButton(
        targetFlag = input.left,
        label = "",
        icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
        contentDesc = stringResource(R.string.cd_steer_left),
        testTag = "steer_left_button",
        accentColor = if (tiltEnabled) SunsetGold.copy(alpha = 0.65f) else AmberGauge,
        width = steerW,
        height = pedalH,
      )
      HoldControlButton(
        targetFlag = input.right,
        label = "",
        icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDesc = stringResource(R.string.cd_steer_right),
        testTag = "steer_right_button",
        accentColor = if (tiltEnabled) SunsetGold.copy(alpha = 0.65f) else AmberGauge,
        width = steerW,
        height = pedalH,
      )
    }

    // Right side: Reverse above Race, Brake beside Race
    Column(
      horizontalAlignment = Alignment.End,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      HoldControlButton(
        targetFlag = input.reverse,
        label = stringResource(R.string.lbl_reverse),
        icon = Icons.Rounded.Replay,
        contentDesc = stringResource(R.string.cd_reverse),
        testTag = "reverse_button",
        accentColor = SunsetGold,
        width = pedalW,
        height = 50.dp,
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom,
      ) {
        HoldControlButton(
          targetFlag = input.brake,
          label = stringResource(R.string.lbl_brake),
          icon = Icons.Rounded.Stop,
          contentDesc = stringResource(R.string.cd_brake),
          testTag = "brake_button",
          accentColor = BrakeRed,
          width = pedalW - 6.dp,
          height = pedalH,
        )
        HoldControlButton(
          targetFlag = input.gas,
          label = stringResource(R.string.lbl_race),
          icon = Icons.Rounded.KeyboardDoubleArrowUp,
          contentDesc = stringResource(R.string.cd_gas),
          testTag = "race_button",
          accentColor = RallyRed,
          width = pedalW + 8.dp,
          height = pedalH + 6.dp,
          isPrimary = true,
        )
      }
    }
  }
}

/**
 * Compact horizontal race track ribbon showing both Red (You) and Blue (Rival)
 * cars progressing toward the checkered finish flag.
 */
@Composable
fun RaceProgressRibbon(
  playerProgress: Float,
  rivalProgress: Float,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(14.dp)
      .clip(RoundedCornerShape(7.dp))
      .background(Color(0x66120B1E))
      .border(1.dp, Color(0x44FFD3A0), RoundedCornerShape(7.dp)),
    contentAlignment = Alignment.CenterStart,
  ) {
    // Player progress fill
    Box(
      modifier = Modifier
        .fillMaxWidth(playerProgress.coerceIn(0.02f, 1f))
        .height(6.dp)
        .align(Alignment.CenterStart)
        .padding(horizontal = 4.dp)
        .clip(RoundedCornerShape(3.dp))
        .background(
          Brush.horizontalGradient(
            listOf(Color(0xFFD91420), Color(0xFFFFB367))
          )
        ),
    )

    // Rival blue car marker
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 4.dp),
    ) {
      Row(modifier = Modifier.fillMaxWidth()) {
        val rivalWeight = rivalProgress.coerceIn(0f, 0.99f)
        if (rivalWeight > 0.005f) {
          Box(modifier = Modifier.weight(rivalWeight))
        }
        Box(
          modifier = Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(Color(0xFF1A7BFF))
            .border(1.5.dp, Color.White, CircleShape),
        )
        val remain = (1f - rivalWeight).coerceAtLeast(0.005f)
        Box(modifier = Modifier.weight(remain))
      }
    }

    // Player red car marker (drawn on top)
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 4.dp),
    ) {
      Row(modifier = Modifier.fillMaxWidth()) {
        val pWeight = playerProgress.coerceIn(0f, 0.99f)
        if (pWeight > 0.005f) {
          Box(modifier = Modifier.weight(pWeight))
        }
        Box(
          modifier = Modifier
            .size(12.dp)
            .clip(CircleShape)
            .background(Color(0xFFFF242E))
            .border(2.dp, AmberGauge, CircleShape),
        )
        val remain = (1f - pWeight).coerceAtLeast(0.005f)
        Box(modifier = Modifier.weight(remain))
      }
    }
  }
}

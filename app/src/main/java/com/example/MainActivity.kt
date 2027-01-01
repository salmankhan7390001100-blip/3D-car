package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.game.RallyViewModel
import com.example.game.ui.RohiRallyScreen
import com.example.ui.theme.DuskViolet
import com.example.ui.theme.RohiRallyTheme

class MainActivity : ComponentActivity() {
  private val viewModel: RallyViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    // Keep immersive feel while remaining swipe-accessible for system bars
    WindowCompat.getInsetsController(window, window.decorView).apply {
      systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      hide(WindowInsetsCompat.Type.statusBars())
    }
    setContent {
      RohiRallyTheme {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = DuskViolet,
        ) {
          RohiRallyScreen(viewModel = viewModel)
        }
      }
    }
  }
}

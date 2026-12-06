package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.example.di.SonoraContainer
import com.example.ui.theme.SonoraTheme

class MainActivity : ComponentActivity() {
  private val container by lazy { SonoraContainer(applicationContext) }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // Configure Firebase App Check with launch intent before any UI, ViewModel, or Firebase call
    configureAppCheck(this, intent)

    enableEdgeToEdge()

    val viewModel = ViewModelProvider(
      this,
      SonoraViewModel.Factory(application, container),
    )[SonoraViewModel::class.java]

    setContent {
      SonoraTheme(darkTheme = true) {
        SonoraApp(viewModel = viewModel)
      }
    }
  }
}

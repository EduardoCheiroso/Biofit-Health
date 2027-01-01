package com.biofit.health

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.biofit.health.data.BiofitDatabase
import com.biofit.health.data.BiofitRepository
import com.biofit.health.data.entity.AppThemeMode
import com.biofit.health.ui.BiofitApp
import com.biofit.health.ui.theme.BiofitHealthTheme
import com.biofit.health.ui.theme.BiofitThemePalette

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = BiofitRepository(BiofitDatabase.getInstance(applicationContext))

        setContent {
            val themeMode by repository.observeThemeMode()
                .collectAsStateWithLifecycle(initialValue = AppThemeMode.SYSTEM)
            val themePalette by repository.observeThemePalette()
                .collectAsStateWithLifecycle(initialValue = BiofitThemePalette.DEFAULT)
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            DisposableEffect(darkTheme) {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
                onDispose {}
            }

            BiofitHealthTheme(
                darkTheme = darkTheme,
                palette = themePalette,
            ) {
                BiofitApp(
                    repository = repository,
                    themeMode = themeMode,
                    themePalette = themePalette,
                )
            }
        }
    }
}

package com.example.musicplayerwidget

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import com.example.musicplayerwidget.ui.screens.PlayerScreen
import com.example.musicplayerwidget.ui.theme.MusicPlayerWidgetTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        publishWidgetPreview()
        setContent {
            MusicPlayerWidgetTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PlayerScreen()
                }
            }
        }
    }

    /**
     * Ab Android 15 zeigt der Widget-Picker nur dann die generierte Vorschau
     * (MusicPlayerGlanceWidget.providePreview), wenn sie explizit veröffentlicht wurde.
     */
    private fun publishWidgetPreview() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        lifecycleScope.launch {
            try {
                GlanceAppWidgetManager(applicationContext)
                    .setWidgetPreviews(MusicPlayerGlanceReceiver::class)
            } catch (_: Exception) {
                // Rate-Limit des Systems o.ä. – Vorschau beim nächsten Start erneut versuchen.
            }
        }
    }
}

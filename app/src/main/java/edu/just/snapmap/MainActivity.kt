package edu.just.snapmap

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import edu.just.snapmap.core.designsystem.theme.SnapmapTheme
import edu.just.snapmap.ui.navigation.SnapmapNavHost

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SnapmapTheme {
                SnapmapNavHost()
            }
        }
    }
}

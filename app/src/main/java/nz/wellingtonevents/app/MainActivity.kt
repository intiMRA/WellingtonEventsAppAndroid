package nz.wellingtonevents.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import nz.wellingtonevents.app.ui.WellingtonEventsApp
import nz.wellingtonevents.app.designsystem.WellingtonEventsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WellingtonEventsTheme {
                WellingtonEventsApp(container = (application as WellingtonEventsApplication).container)
            }
        }
    }
}

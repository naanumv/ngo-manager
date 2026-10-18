package mv.mns.ngo

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import mv.mns.ngo.ui.theme.NgoTheme
import mv.mns.ngo.ui.welcome.WelcomeScreen

// AppCompatActivity (not plain ComponentActivity) so in-app language switching works on Android 7 to 12.
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            NgoTheme {
                WelcomeScreen(versionName = BuildConfig.VERSION_NAME)
            }
        }
    }
}

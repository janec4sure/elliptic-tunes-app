package elliptic.android

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import elliptic.*

class TunesApplication : Application() {
    override fun onCreate() { super.onCreate(); initializeAndroid(this) }
}
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TunesApp() }
    }
}

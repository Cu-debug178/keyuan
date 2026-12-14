package top.qianze.campus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import top.qianze.campus.core.datastore.ThemeMode
import top.qianze.campus.core.datastore.UserPreferences
import top.qianze.campus.core.design.theme.CampusChargeTheme
import top.qianze.campus.ui.CampusChargeApp

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        (application as Campus).foreground = true
    }

    override fun onStop() {
        (application as Campus).foreground = false
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as Campus
        setContent {
            val prefs by app.prefs.preferences.collectAsState(initial = UserPreferences())
            val darkTheme = when (prefs.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            CampusChargeTheme(darkTheme = darkTheme) {
                CampusChargeApp()
            }
        }
    }
}

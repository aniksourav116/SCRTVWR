package srv.scrtvwr

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import srv.scrtvwr.preferences.ScrtvwrPreferences
import srv.scrtvwr.ui.components.BaseScaffold
import srv.scrtvwr.ui.dashboard.screens.Downloads
import srv.scrtvwr.ui.theme.SCRTVWRTheme
import srv.scrtvwr.ui.theme.isDark

class DownloadsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val preferences = ScrtvwrPreferences(this)
        setContent {
            val theme by remember { preferences.themeModeChanges() }
                .collectAsStateWithLifecycle(initialValue = preferences.getThemeMode())
            SCRTVWRTheme(darkTheme = theme.isDark()) {
                BaseScaffold(title = getString(R.string.downloads_title), onBackClick = ::finish) { modifier ->
                    Downloads(modifier)
                }
            }
        }
    }
}

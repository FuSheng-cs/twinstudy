package top.tiantaishiju.twinstudy

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import top.tiantaishiju.twinstudy.island.AppForegroundTracker
import top.tiantaishiju.twinstudy.ui.navigation.TwinStudyRoot
import top.tiantaishiju.twinstudy.ui.theme.TwinStudyTheme

class MainActivity : ComponentActivity() {
    private val _requestedTab = MutableStateFlow<String?>(null)
    val requestedTab = _requestedTab.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        // Ensure edge-to-edge cutout clearance works consistently across light/dark ROM themes
        // on vivo X100 (centered punch-hole) and Honor 400 Pro (wide centered dual-camera pill).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        handleDeepLinkIntent(intent)

        val repository = TwinStudyApp.from(this).repository
        setContent {
            TwinStudyTheme {
                TwinStudyRoot(
                    repository = repository,
                    requestedTabFlow = requestedTab,
                    onConsumeRequestedTab = { _requestedTab.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        AppForegroundTracker.setForeground(true)
        val repository = TwinStudyApp.from(this).repository
        if (repository.uiState.value.isAuthenticated) {
            lifecycleScope.launch {
                repository.refreshFocusStateAndHistory()
            }
        }
    }

    override fun onPause() {
        AppForegroundTracker.setForeground(false)
        super.onPause()
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val tab = intent?.getStringExtra(EXTRA_OPEN_TAB)
        if (!tab.isNullOrBlank()) {
            _requestedTab.value = tab
        }
    }

    companion object {
        const val EXTRA_OPEN_TAB = "open_tab"
    }
}

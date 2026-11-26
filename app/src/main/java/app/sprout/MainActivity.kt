package app.sprout

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import app.sprout.advisor.AdvisorViewModel
import app.sprout.ui.SproutNav
import app.sprout.ui.theme.SproutTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as SproutApp).container

        setContent {
            // The ViewModel is created before the theme because the theme needs
            // the chosen language to pick a font family that can actually render
            // the script. Switching to Tamil has to restyle the whole tree.
            val vm: AdvisorViewModel = viewModel(
                factory = AdvisorViewModel.Factory(container)
            )
            val ui by vm.ui.collectAsState()

            SproutTheme(lang = ui.lang, textScale = ui.textScale) {
                Surface(Modifier.fillMaxSize()) {
                    SproutNav(container, vm)
                }
            }
        }
    }
}

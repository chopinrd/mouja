package app.radioreplay

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.radioreplay.ui.AppViewModel
import app.radioreplay.ui.ChannelScreen
import app.radioreplay.ui.HomeScreen
import app.radioreplay.ui.Mouja
import app.radioreplay.ui.MoujaTheme
import app.radioreplay.ui.PlayerScreen
import app.radioreplay.ui.SearchScreen
import app.radioreplay.ui.ShowScreen
import androidx.compose.ui.platform.LocalContext
import app.radioreplay.ui.ZelligeLumiere

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MoujaApp() }
        // The Zellige background is opaque and covers the window: skip the window's own fill.
        window.setBackgroundDrawable(null)
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN) app.radioreplay.ui.RemoteActivity.onKey()
        return super.dispatchKeyEvent(event)
    }
}

@Composable
fun MoujaApp() {
    MoujaTheme {
        Box(Modifier.fillMaxSize()) {
            ZelligeLumiere(Modifier.fillMaxSize())
            val vm: AppViewModel = viewModel()
            val nav = rememberNavController()
            val openPlayer = { nav.navigate("player") { launchSingleTop = true } }
            val openShow = { sid: String, showId: String -> nav.navigate("show/$sid/${Uri.encode(showId)}") }
            val context = LocalContext.current
            // Videos open in their own full-screen screen (see VideoActivity for why).
            val openVideo = { vm.watching.value?.let { VideoActivity.start(context, it) }; Unit }
            NavHost(navController = nav, startDestination = "home") {
                composable("home") {
                    HomeScreen(
                        vm = vm, onOpenShow = openShow, onOpenPlayer = openPlayer,
                        onOpenSearch = { nav.navigate("search") },
                        onWatch = openVideo,
                        onOpenChannel = { nav.navigate("channel/$it") },
                    )
                }
                composable("channel/{id}") { entry ->
                    ChannelScreen(vm = vm, channelId = entry.arguments?.getString("id").orEmpty(), onWatch = openVideo)
                }
                composable("show/{sid}/{id}") { entry ->
                    ShowScreen(
                        vm = vm,
                        stationId = entry.arguments?.getString("sid").orEmpty(),
                        showId = entry.arguments?.getString("id").orEmpty(),
                        onOpenPlayer = openPlayer,
                    )
                }
                composable("search") { SearchScreen(vm = vm, onOpenShow = openShow, onOpenPlayer = openPlayer) }
                composable("player") { PlayerScreen(vm = vm) }
            }
        }
    }
}

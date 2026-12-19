package com.example.vidsnap

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.vidsnap.data.PythonBridge
import com.example.vidsnap.ui.components.SnackBar
import com.example.vidsnap.ui.screens.DownloadsScreen
import com.example.vidsnap.ui.screens.HomeScreen
import com.example.vidsnap.ui.screens.YouTubeScreen
import com.example.vidsnap.ui.theme.VColors
import com.example.vidsnap.ui.theme.VidSnapTheme
import com.example.vidsnap.ui.theme.dpx

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        PythonBridge.init(applicationContext) // menyalakan Python (sekali)
        setContent {
            VidSnapTheme { VidSnapApp(vm) }
        }
    }
}

@Composable
fun VidSnapApp(vm: AppViewModel) {
    BackHandler(enabled = vm.screen != Screen.Home) { vm.back() }

    Box(Modifier.fillMaxSize().background(VColors.Bg)) {
        when (vm.screen) {
            Screen.Home -> HomeScreen(vm)
            Screen.YouTube -> YouTubeScreen(vm)
            Screen.Downloads -> DownloadsScreen(vm)
        }
        SnackBar(
            snack = vm.snack,
            onDismiss = { vm.snack = null },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 60.dpx, vertical = 40.dpx),
        )
    }
}

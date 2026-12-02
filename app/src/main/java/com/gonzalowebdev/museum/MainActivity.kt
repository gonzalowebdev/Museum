package com.gonzalowebdev.museum

import android.content.Intent
import android.graphics.Color as AColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember

class MainActivity : ComponentActivity() {
    private val vm: MainVM by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        handle(intent)
        setContent {
            MuseumTheme {
                val snack = remember { SnackbarHostState() }
                LaunchedEffect(Unit) {
                    vm.messages.collect { snack.showSnackbar(it, duration = SnackbarDuration.Short) }
                }
                BackHandler(enabled = vm.stack.size > 1) { vm.pop() }
                Scaffold(snackbarHost = { SnackbarHost(snack) }, containerColor = Bg) { pad ->
                    when (val s = vm.current) {
                        Screen.Home -> HomeScreen(vm, pad)
                        Screen.Search -> SearchScreen(vm, pad)
                        is Screen.Detail -> DetailScreen(vm, s.id, pad)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        if (i?.action != Intent.ACTION_SEND) return
        val type = i.type ?: return
        if (type.startsWith("image/")) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)
            uri?.let { vm.saveImage(it) }
        } else {
            i.getStringExtra(Intent.EXTRA_TEXT)?.let { vm.saveShared(it) }
        }
        i.action = null
    }
}

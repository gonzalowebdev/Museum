package com.gonzalowebdev.museum

import android.content.Intent
import android.graphics.Color as AColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import java.lang.ref.WeakReference
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember

class MainActivity : ComponentActivity() {
    private val vm: MainVM by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        vm.hostRoot = WeakReference(findViewById<ViewGroup>(android.R.id.content))
        handle(intent)
        setContent {
            val theme by vm.theme.collectAsState()
            val haptics by vm.haptics.collectAsState()
            val dark = when (theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }

            val barsDark = dark || vm.current == Screen.Home
            DisposableEffect(barsDark) {
                val style = if (barsDark) SystemBarStyle.dark(AColor.TRANSPARENT)
                else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }

            MuseumTheme(dark, haptics) {
                val snack = remember { SnackbarHostState() }
                LaunchedEffect(Unit) {
                    vm.messages.collect { snack.showSnackbar(it, duration = SnackbarDuration.Short) }
                }
                BackHandler(enabled = vm.stack.size > 1) { vm.pop() }
                Scaffold(snackbarHost = { SnackbarHost(snack) }, containerColor = Bg) { pad ->
                    when (val s = vm.current) {
                        Screen.Home -> PileScreen(vm)
                        Screen.Grid -> HomeScreen(vm, pad)
                        Screen.Search -> SearchScreen(vm, pad)
                        Screen.Settings -> SettingsScreen(vm, pad)
                        Screen.Focus -> FocusScreen(vm, pad)
                        Screen.Record -> RecordScreen(vm, pad)
                        is Screen.Detail -> DetailScreen(vm, s.id, pad)
                        is Screen.Viewer -> ViewerScreen(vm, s.id)
                        is Screen.Note -> NoteScreen(vm, s.id, pad)
                        is Screen.Cassette -> CassetteScreen(vm, s.id, pad)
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
        if (i == null) return
        val openId = i.getLongExtra("item_id", -1L)
        if (openId >= 0) {
            vm.openById(openId)
            i.removeExtra("item_id")
            return
        }
        if (i.action != Intent.ACTION_SEND) return
        val type = i.type ?: return
        if (type.startsWith("video/")) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)
            uri?.let { vm.saveVideo(it) }
        } else if (type.startsWith("image/")) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)
            uri?.let { vm.saveImage(it) }
        } else {
            i.getStringExtra(Intent.EXTRA_TEXT)?.let { vm.saveShared(it) }
        }
        i.action = null
    }
}

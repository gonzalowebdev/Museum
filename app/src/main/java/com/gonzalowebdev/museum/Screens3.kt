package com.gonzalowebdev.museum

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import coil.size.Size
import kotlinx.coroutines.delay

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Pantalla completa y limpia: solo el recuerdo, sin barras ni marcos. */
@Composable
fun ViewerScreen(vm: MainVM, id: Long) {
    val flow = remember(id) { vm.item(id) }
    val item by flow.collectAsState(initial = null)
    val ctx = LocalContext.current
    var chrome by remember { mutableStateOf(true) }

    DisposableEffect(Unit) {
        val w = ctx.findActivity()?.window
        val c = w?.let { WindowCompat.getInsetsController(it, it.decorView) }
        c?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { c?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        item?.let {
            if (it.isVideoFile) VideoPlayer(it.url, chrome) { chrome = !chrome }
            else ZoomableImage(it) { chrome = !chrome }
        }
        if (chrome) {
            Box(
                Modifier.statusBarsPadding().padding(16.dp).size(44.dp).align(Alignment.TopStart)
                    .background(Color(0x66000000), CircleShape).clickable { vm.pop() },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.Close, "Cerrar", tint = Color.White) }
        }
    }
}

@Composable
private fun ZoomableImage(item: Item, onTap: () -> Unit) {
    val ctx = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var off by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }

    fun clamp(o: Offset, s: Float): Offset {
        val mx = box.width * (s - 1f) / 2f
        val my = box.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }

    Box(
        Modifier.fillMaxSize().onSizeChanged { box = it }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val ns = (scale * zoom).coerceIn(1f, 6f)
                    scale = ns
                    off = if (ns <= 1f) Offset.Zero else clamp(off + pan, ns)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1f) { scale = 1f; off = Offset.Zero } else scale = 2.6f
                    }
                )
            }
    ) {
        AsyncImage(
            model = ImageRequest.Builder(ctx).data(imageModel(item)).size(Size(2400, 2400)).scale(Scale.FIT).build(),
            contentDescription = null, contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale; scaleY = scale; translationX = off.x; translationY = off.y
            }
        )
    }
}

@Composable
private fun BoxScope.VideoPlayer(path: String, chrome: Boolean, onTap: () -> Unit) {
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableFloatStateOf(0f) }
    var dur by remember { mutableFloatStateOf(1f) }
    val holder = remember { arrayOfNulls<VideoView>(1) }

    AndroidView(
        factory = { c ->
            FrameLayout(c).apply {
                val v = VideoView(c)
                addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER))
                v.setVideoPath(path)
                v.setOnPreparedListener { mp ->
                    dur = mp.duration.toFloat().coerceAtLeast(1f)
                    v.start()
                    playing = true
                }
                v.setOnCompletionListener { playing = false }
                holder[0] = v
            }
        },
        modifier = Modifier.fillMaxSize()
    )
    DisposableEffect(Unit) { onDispose { holder[0]?.stopPlayback() } }
    LaunchedEffect(playing) {
        while (playing) { pos = (holder[0]?.currentPosition ?: 0).toFloat(); delay(200) }
    }
    LaunchedEffect(chrome, playing) {
        if (chrome && playing) { delay(3500); onTap() }
    }

    Box(Modifier.fillMaxSize().clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { onTap() })
    if (chrome) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x88000000))
                .navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Slider(
                value = pos.coerceIn(0f, dur),
                onValueChange = { pos = it; holder[0]?.seekTo(it.toInt()) },
                valueRange = 0f..dur,
                colors = SliderDefaults.colors(thumbColor = Yellow, activeTrackColor = Yellow, inactiveTrackColor = Color(0x55FFFFFF))
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(mmss(pos.toLong()) + " / " + mmss(dur.toLong()), color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(
                    if (playing) "❚❚  Pausar" else "▶  Reproducir", color = Black, fontSize = 15.sp,
                    modifier = Modifier.background(Yellow, androidx.compose.foundation.shape.RoundedCornerShape(999.dp))
                        .clickable {
                            val v = holder[0] ?: return@clickable
                            if (v.isPlaying) { v.pause(); playing = false } else { v.start(); playing = true }
                        }.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }
    }
}

package io.sphynix.client

import android.app.Activity
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.sphynix.client.theme.IriOpticTheme
import io.sphynix.client.ui.FPSMonitor
import io.sphynix.client.ui.FloatingOverlayInput
import io.sphynix.client.ui.MenuPrefs
import io.sphynix.client.ui.MinecraftImportNotification
import io.sphynix.client.ui.ModMenu
import io.sphynix.client.ui.ShaderBridge
import io.sphynix.client.ui.ZoomBridge
import io.sphynix.client.ui.rememberSystemStats
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.lang.ref.WeakReference
import kotlin.math.roundToInt

/**
 * Capa de Compose encima del juego (botón de menú, botón de zoom, FPS, avisos).
 * libSphynix.so llama a [inject] por JNI cuando el juego ya tiene superficie.
 */
object ComposeOverlay {
    private var activityRef: WeakReference<Activity>? = null
    private var injectedInto: WeakReference<Activity>? = null
    internal var importName by mutableStateOf<String?>(null)

    /** MinecraftActivity se registra aquí (sustituye a buscar la actividad por reflexión). */
    @JvmStatic
    fun attach(activity: Activity) {
        activityRef = WeakReference(activity)
    }

    @JvmStatic
    fun showImport(name: String) {
        importName = name.ifBlank { null }
    }

    @JvmStatic
    fun inject() {
        val activity = activityRef?.get() ?: return
        activity.runOnUiThread { injectNow(activity) }
    }

    private fun injectNow(activity: Activity) {
        try {
            if (injectedInto?.get() === activity) return          // ya inyectado en esta actividad
            val decor = activity.window.decorView as? ViewGroup ?: return
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)

            val compose = ComposeView(activity).apply {
                isFocusable = false
                isFocusableInTouchMode = false
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setContent { IriOpticTheme(darkTheme = true) { OverlayRoot() } }
            }
            val frame = FrameLayout(activity).apply {
                isMotionEventSplittingEnabled = true
                isFocusable = false
                isFocusableInTouchMode = false
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                addView(compose)
            }
            decor.addView(frame, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            injectedInto = WeakReference(activity)
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }
}

@Composable
private fun OverlayRoot() {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    val showFps = remember { mutableStateOf(MenuPrefs.showFps(context)) }

    FloatingOverlayInput.onMenuTap = { menuOpen = true }
    FloatingOverlayInput.zoomButtonShown = MenuPrefs.zoomButton(context)

    val showHud = remember { mutableStateOf(MenuPrefs.showHud(context)) }
    // Relee las preferencias (el menú las cambia) para mostrar/ocultar el HUD
    LaunchedEffect(Unit) {
        while (true) {
            showFps.value = MenuPrefs.showFps(context)
            showHud.value = MenuPrefs.showHud(context)
            delay(500)
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (FloatingOverlayInput.controlsEnabled) {
            FloatingButton(
                offsetOf = { FloatingOverlayInput.menuButtonOffset },
                onOffset = { FloatingOverlayInput.menuButtonOffset = it },
                onTap = { menuOpen = true }
            ) { Icon(Icons.Filled.Menu, contentDescription = "Menú", tint = Color.White) }

            if (FloatingOverlayInput.zoomButtonShown) {
                val zooming = ZoomBridge.zoomingState
                FloatingButton(
                    offsetOf = { FloatingOverlayInput.zoomButtonOffset },
                    onOffset = { FloatingOverlayInput.zoomButtonOffset = it },
                    onTap = { ZoomBridge.toggle() },
                    background = if (zooming) Color(0xCC03DAC5) else Color(0x99000000)
                ) { Icon(Icons.Filled.ZoomIn, contentDescription = "Zoom", tint = Color.White) }
            }
        }

        if (showFps.value || showHud.value) {
            StatsHud(showHud.value, Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
        }

        val name = ComposeOverlay.importName
        if (name != null) {
            MinecraftImportNotification(
                name = name,
                onDone = { ComposeOverlay.importName = null },
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
            )
        }
    }

    if (menuOpen) ModMenu(onDismiss = { menuOpen = false })
}

@Composable
private fun StatsHud(full: Boolean, modifier: Modifier) {
    val st = rememberSystemStats()
    val text = buildString {
        append("${st.fps} FPS")
        if (full) {
            append("  ·  CPU ${st.cpuPercent}%")
            append("  ·  GPU ${st.gpuPercent?.let { "$it%" } ?: "N/D"}")
            st.tempC?.let { append("  ·  ${it.toInt()}°C") }
        }
    }
    Text(
        text, color = Color.White, fontSize = 12.sp,
        modifier = modifier.clip(CircleShape).background(Color(0x99000000)).padding(horizontal = 12.dp, vertical = 3.dp)
    )
}

@Composable
private fun FloatingButton(
    offsetOf: () -> androidx.compose.ui.geometry.Offset,
    onOffset: (androidx.compose.ui.geometry.Offset) -> Unit,
    onTap: () -> Unit,
    background: Color = Color(0x99000000),
    icon: @Composable () -> Unit
) {
    val o = offsetOf()
    Box(
        modifier = Modifier
            .offset { IntOffset(o.x.roundToInt(), o.y.roundToInt()) }
            .size(48.dp)
            .clip(CircleShape)
            .background(background)
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    onOffset(offsetOf() + androidx.compose.ui.geometry.Offset(drag.x, drag.y))
                }
            }
            .clickable { onTap() },
        contentAlignment = Alignment.Center
    ) { icon() }
}

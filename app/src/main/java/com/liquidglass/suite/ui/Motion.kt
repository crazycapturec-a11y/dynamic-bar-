package com.liquidglass.suite.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The animation clock Compose uses when a screen wants motion regardless of
 * Android's animator duration scale.
 */
internal object NormalMotion : MotionDurationScale {
    /** Simple UI uses the platform's immediate-animation behaviour for launcher decoration. */
    override val scaleFactor: Float
        get() = if (UiPrefs.simple) 0f else 1f
}

/**
 * The system island is functional UI, not launcher decoration. Keep its own
 * full-speed clock so Simple UI can simplify the launcher without removing the
 * island's springs, pressed feedback, or swipe tracking.
 */
internal object IslandMotionClock : MotionDurationScale {
    override val scaleFactor: Float = 1f
}

/**
 * Like `setContent`, but the screen gets its own [Recomposer] with an explicit
 * animation clock. Full UI runs at normal speed; Simple UI uses immediate
 * animation instead of relying on the device's accessibility setting.
 *
 * Android lets the animator duration scale be 0, which Samsung does in power
 * saving and which Accessibility → "Remove animations" also does. Compose reads
 * that scale from the animation's coroutine context, and at 0 every
 * `animate*AsState`, `Animatable` and `AnimatedContent` jumps straight to its
 * end state: the island snaps open, motion blur never gets a frame to show, and
 * cards and pages appear instantly. That reads as "no animation, no blur, and
 * laggy". The island overlay has always used a recomposer of its own for this
 * reason; the app's screens now do the same, so the settings previews and every
 * transition behave like the island.
 */
fun ComponentActivity.setMotionContent(content: @Composable () -> Unit) {
    val context = AndroidUiDispatcher.CurrentThread + NormalMotion
    val recomposer = Recomposer(context)
    val job = CoroutineScope(context).launch { recomposer.runRecomposeAndApplyChanges() }
    val view = ComposeView(this).apply {
        setViewTreeLifecycleOwner(this@setMotionContent)
        setViewTreeViewModelStoreOwner(this@setMotionContent)
        setViewTreeSavedStateRegistryOwner(this@setMotionContent)
        // Our recomposer, so Compose cannot fall back to the window's scale.
        setParentCompositionContext(recomposer)
        setContent(content)
    }
    setContentView(view)
    lifecycle.addObserver(object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) {
            recomposer.cancel()
            job.cancel()
        }
    })
}

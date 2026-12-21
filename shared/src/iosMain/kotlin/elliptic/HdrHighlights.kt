package elliptic

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import platform.UIKit.UIView

interface HdrOverlayDriver {
    fun available(): Boolean
    fun createView(): UIView
    fun update(view: UIView, notes: List<HighlightNote>)
}

object HdrOverlay {
    var driver: HdrOverlayDriver? = null
}

@OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)
@Composable
actual fun HdrHighlights(modifier: Modifier, notes: List<HighlightNote>) {
    val driver = HdrOverlay.driver
    if (driver != null && driver.available()) {
        UIKitView(factory = { driver.createView() }, modifier = modifier,
            properties = UIKitInteropProperties(interactionMode = null),
            update = { driver.update(it, notes) })
    }
}

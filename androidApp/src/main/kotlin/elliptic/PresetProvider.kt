package elliptic.android

import android.net.Uri
import androidx.core.content.FileProvider

const val PRESET_MIME = "application/vnd.elliptictunes.preset+json"

/** Android's MIME map does not know the custom extension. */
class PresetProvider : FileProvider() {
    override fun getType(uri: Uri): String? =
        if (uri.lastPathSegment?.endsWith(".etpreset", ignoreCase = true) == true) PRESET_MIME
        else super.getType(uri)
}

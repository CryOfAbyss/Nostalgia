package com.swordfish.lemuroid.app.mobile.feature.home.xmb

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.swordfish.lemuroid.lib.android.RetrogradeLocale
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Run 39: user-chosen XMB background (still image or animated GIF),
 * mirroring the custom-background feature of the user's Dolphin fork.
 *
 * The choice is persisted in the same dedicated `nostalgia_prefs`
 * SharedPreferences file the language override uses (NOT the harmony
 * preferences the stock settings screens bind to). The picked image is
 * copied into filesDir as a single managed file, so the gallery
 * original (and any permission on it) is never needed again; picking a
 * new image replaces the previous copy.
 */
data class XmbBackgroundState(
    val mode: String,
    val display: String,
    val fileName: String?,
) {
    val isCustom: Boolean
        get() = mode == XmbBackgroundStore.MODE_CUSTOM

    /** The managed copy on disk, or null when unset or already gone. */
    fun file(context: Context): File? =
        fileName?.let { File(context.filesDir, it) }?.takeIf { it.exists() }
}

object XmbBackgroundStore {
    const val KEY_MODE = "bg_mode"
    const val KEY_DISPLAY = "bg_display"
    const val KEY_FILE = "bg_file"

    const val MODE_DEFAULT = "default"
    const val MODE_CUSTOM = "custom"

    const val DISPLAY_FILL = "fill"
    const val DISPLAY_FIT = "fit"
    const val DISPLAY_STRETCH = "stretch"

    private const val FILE_BASE_NAME = "xmb_background"
    private val SUPPORTED_EXTENSIONS = setOf("gif", "png", "jpg", "webp")

    private fun prefs(context: Context) =
        context.getSharedPreferences(RetrogradeLocale.PREFERENCES_FILE, Context.MODE_PRIVATE)

    fun read(context: Context): XmbBackgroundState {
        val prefs = prefs(context)
        return XmbBackgroundState(
            mode = prefs.getString(KEY_MODE, MODE_DEFAULT) ?: MODE_DEFAULT,
            display = prefs.getString(KEY_DISPLAY, DISPLAY_FILL) ?: DISPLAY_FILL,
            fileName = prefs.getString(KEY_FILE, null),
        )
    }

    fun writeMode(
        context: Context,
        mode: String,
    ): XmbBackgroundState {
        prefs(context).edit().putString(KEY_MODE, mode).apply()
        return read(context)
    }

    fun writeDisplay(
        context: Context,
        display: String,
    ): XmbBackgroundState {
        prefs(context).edit().putString(KEY_DISPLAY, display).apply()
        return read(context)
    }

    /**
     * Copies the picked image into filesDir as the single managed
     * background file (replacing any previous one) and selects it:
     * bg_file records the stored name and bg_mode flips to custom.
     * Returns the updated state, or null when the image could not be
     * read at all (the previous background is left untouched then).
     */
    suspend fun importImage(
        context: Context,
        uri: Uri,
    ): XmbBackgroundState? =
        withContext(Dispatchers.IO) {
            val bytes =
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            if (bytes == null || bytes.isEmpty()) {
                return@withContext null
            }
            val extension = extensionFor(context, uri)
            val fileName = if (extension.isEmpty()) FILE_BASE_NAME else "$FILE_BASE_NAME.$extension"
            // Single managed file: drop every previous copy (any
            // extension variant) before writing the new one.
            context.filesDir
                .listFiles { file -> file.name.startsWith(FILE_BASE_NAME) }
                ?.forEach { it.delete() }
            File(context.filesDir, fileName).writeBytes(bytes)
            prefs(context)
                .edit()
                .putString(KEY_FILE, fileName)
                .putString(KEY_MODE, MODE_CUSTOM)
                .apply()
            read(context)
        }

    /**
     * Extension for the stored copy: from the resolver's mime type
     * first, then from the URI's own file name; only the formats the
     * feature promises (gif/png/jpg/webp) are kept, anything else is
     * stored without an extension (Coil sniffs the real format from
     * the bytes when loading).
     */
    private fun extensionFor(
        context: Context,
        uri: Uri,
    ): String {
        val fromMime =
            context.contentResolver.getType(uri)
                ?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
                ?.lowercase()
                ?.let { if (it == "jpeg") "jpg" else it }
        if (fromMime in SUPPORTED_EXTENSIONS) {
            return fromMime!!
        }
        val fromName =
            uri.lastPathSegment
                ?.substringAfterLast('.', "")
                ?.lowercase()
        return if (fromName in SUPPORTED_EXTENSIONS) fromName!! else ""
    }
}

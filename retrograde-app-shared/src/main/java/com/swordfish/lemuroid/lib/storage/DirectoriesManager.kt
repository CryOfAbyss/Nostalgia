package com.swordfish.lemuroid.lib.storage

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import java.io.File

class DirectoriesManager(private val appContext: Context) {
    @Deprecated("Use the external states directory")
    fun getInternalStatesDirectory(): File =
        File(appContext.filesDir, "states").apply {
            mkdirs()
        }

    fun getCoresDirectory(): File =
        File(appContext.filesDir, "cores").apply {
            mkdirs()
        }

    fun getSystemDirectory(): File =
        File(appContext.filesDir, "system").apply {
            mkdirs()
        }

    fun getStatesDirectory(): File =
        File(appContext.getExternalFilesDir(null), "states").apply {
            mkdirs()
        }

    fun getStatesPreviewDirectory(): File =
        File(appContext.getExternalFilesDir(null), "state-previews").apply {
            mkdirs()
        }

    fun getSavesDirectory(): File =
        nostalgiaSaveDataDirectory() ?: File(appContext.getExternalFilesDir(null), "saves").apply {
            mkdirs()
        }

    // Nostalgia: memory-card saves live in the user-visible
    // NOSTALGIA-Emulator/SaveData folder whenever the app folder exists
    // and broad storage access is granted; otherwise fall back to the
    // app-private directory (upstream behavior).
    private fun nostalgiaSaveDataDirectory(): File? {
        val granted =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                appContext.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
            }
        if (!granted) return null
        val base = File(Environment.getExternalStorageDirectory(), "NOSTALGIA-Emulator")
        if (!base.isDirectory) return null
        val dir = File(base, "SaveData")
        return if (dir.isDirectory || dir.mkdirs()) dir else null
    }

    fun getInternalRomsDirectory(): File =
        File(appContext.getExternalFilesDir(null), "roms").apply {
            mkdirs()
        }
}

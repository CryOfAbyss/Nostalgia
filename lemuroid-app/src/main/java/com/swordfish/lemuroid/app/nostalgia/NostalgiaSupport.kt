package com.swordfish.lemuroid.app.nostalgia

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.io.File
import java.io.PrintWriter
import java.security.MessageDigest
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Nostalgia (CryOfAbyssTEAM) support code: the shared NOSTALGIA-Emulator
 * folder on external storage, append-only logging into its Logs subfolder,
 * and a crash handler that records failures before the process dies.
 * Everything here is defensive: a logging or storage failure must never
 * crash the app itself.
 */
object NostalgiaStorage {
    private const val ROOT_NAME = "NOSTALGIA-Emulator"
    private val SUBFOLDERS = listOf("Game", "SaveData", "Logs", "BIOS", "Textures")

    fun hasAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        }

    fun rootDir(): File = File(Environment.getExternalStorageDirectory(), ROOT_NAME)

    /** Idempotent: creates the folder tree if missing, never touches existing content. */
    @Synchronized
    fun ensureFolders(context: Context): File? {
        if (!hasAccess(context)) return null
        return try {
            val root = rootDir()
            SUBFOLDERS.forEach { File(root, it).mkdirs() }
            if (root.isDirectory) {
                defaultRomsFolder(context, File(root, "Game"))
                root
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Points the library at the Game folder until the user picks another one. */
    private fun defaultRomsFolder(
        context: Context,
        gameFolder: File,
    ) {
        try {
            val prefs =
                com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper
                    .getLegacySharedPreferences(context)
            val key =
                context.getString(
                    com.swordfish.lemuroid.lib.R.string.pref_key_legacy_external_folder,
                )
            if (prefs.getString(key, null) == null) {
                prefs.edit().putString(key, gameFolder.absolutePath).apply()
            }
        } catch (e: Exception) {
            // The folder picker in the app remains available as a fallback.
        }
    }

    /** External Logs folder when reachable, app-private fallback otherwise. */
    fun logsDir(context: Context): File {
        ensureFolders(context)?.let { root ->
            val logs = File(root, "Logs")
            if (logs.isDirectory) return logs
        }
        val fallback = File(context.filesDir, "nostalgia-logs")
        fallback.mkdirs()
        return fallback
    }

    fun appendLog(
        context: Context,
        message: String,
    ) {
        try {
            File(logsDir(context), "nostalgia.log").appendText("${timestamp()}  $message\n")
        } catch (e: Exception) {
            // Logging must never take the app down.
        }
    }

    /** Sends the user to the all-files-access settings page once, on first run. */
    fun requestAccessOnce(activity: Activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        if (Environment.isExternalStorageManager()) return
        val prefs = activity.getSharedPreferences("nostalgia", Context.MODE_PRIVATE)
        if (prefs.getBoolean("access_requested", false)) return
        prefs.edit().putBoolean("access_requested", true).apply()
        try {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
            intent.data = Uri.parse("package:${activity.packageName}")
            activity.startActivity(intent)
        } catch (e: Exception) {
            try {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            } catch (e2: Exception) {
                // No settings page available; folders are retried on every start.
            }
        }
    }

    // Stage 4b: copy user BIOS dumps from NOSTALGIA-Emulator/BIOS into the
    // libretro system directory the cores actually read. Idempotent:
    // copies only when the target is missing or the size differs, and
    // never deletes anything. PSX bios files are not in upstream's
    // SUPPORTED_BIOS pruning list, so synced files survive library scans.
    fun syncBiosFiles(
        context: Context,
        systemDir: File,
    ) {
        if (!hasAccess(context)) return
        val biosDir = File(rootDir(), "BIOS")
        val sources =
            biosDir.listFiles { f -> f.isFile && f.extension.equals("bin", ignoreCase = true) }
                ?: emptyArray()
        if (sources.isEmpty()) {
            appendLog(context, "BIOS check: no .bin files in NOSTALGIA-Emulator/BIOS")
        }
        for (source in sources) {
            val target = File(systemDir, source.name)
            if (!target.exists() || target.length() != source.length()) {
                runCatching {
                    source.copyTo(target, overwrite = true)
                    appendLog(context, "BIOS synced: ${source.name}")
                }
            }
        }
        // Black-screen diagnostics: record exactly which files the cores can
        // see in the libretro system directory. .bin files (the BIOS images)
        // also carry an MD5 fingerprint (run 38) so a file can be identified
        // by its CONTENT — genuine Sony dump vs OpenBIOS vs junk — and not
        // just by its name.
        val systemFiles =
            systemDir.listFiles()?.filter { it.isFile }
                ?.joinToString(", ") { file ->
                    if (file.extension.equals("bin", ignoreCase = true)) {
                        "${file.name} (${file.length()} B, md5 ${md5Hex(file) ?: "?"})"
                    } else {
                        "${file.name} (${file.length()} B)"
                    }
                }
                ?: "<unreadable>"
        appendLog(context, "BIOS check: system dir = $systemFiles")
    }

    // Run 40: mirror user HD texture packs from NOSTALGIA-Emulator/Textures
    // into <system dir>/swanstation/textures, the only place SwanStation
    // looks for them. Packs are folder trees keyed by game serial, so the
    // copy is recursive and preserves relative paths. Copies only new or
    // changed files (size compared first, then lastModified), skips
    // zero-byte files, and never deletes anything — neither in the source
    // nor in the destination.
    fun syncTextureFiles(
        context: Context,
        systemDir: File,
    ) {
        if (!hasAccess(context)) return
        val texturesDir = File(rootDir(), "Textures")
        if (!texturesDir.isDirectory) return
        val destRoot = File(File(systemDir, "swanstation"), "textures")
        var copied = 0
        var total = 0
        runCatching {
            texturesDir.walkTopDown()
                .filter { it.isFile }
                .forEach { source ->
                    if (source.length() == 0L) return@forEach
                    total++
                    val target = File(destRoot, source.relativeTo(texturesDir).path)
                    val stale =
                        !target.exists() ||
                            target.length() != source.length() ||
                            target.lastModified() < source.lastModified()
                    if (stale) {
                        runCatching {
                            target.parentFile?.mkdirs()
                            source.copyTo(target, overwrite = true)
                            // Keep the destination mtime in step with the
                            // source so the next start can tell an untouched
                            // copy from a changed pack file by timestamp.
                            target.setLastModified(source.lastModified())
                            copied++
                        }
                    }
                }
        }
        appendLog(
            context,
            "Textures check: copied $copied file(s), $total present in NOSTALGIA-Emulator/Textures",
        )
    }

    /** Full lowercase MD5 hex of a file's bytes, or null if it cannot be read. */
    private fun md5Hex(file: File): String? =
        try {
            val digest = MessageDigest.getInstance("MD5")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            null
        }

    // Stage 4b: one-way, non-destructive migration of memory-card saves
    // from the old app-private saves directory into SaveData. Existing
    // files in SaveData are never overwritten.
    fun migrateSaves(
        context: Context,
        savesDir: File,
    ) {
        val legacyDir = File(context.getExternalFilesDir(null), "saves")
        if (!legacyDir.isDirectory) return
        if (legacyDir.canonicalPath == savesDir.canonicalPath) return
        var copied = 0
        legacyDir.listFiles { f -> f.isFile }?.forEach { source ->
            val target = File(savesDir, source.name)
            if (!target.exists()) {
                runCatching { source.copyTo(target, overwrite = false) }
                    .onSuccess { copied++ }
            }
        }
        if (copied > 0) {
            appendLog(context, "Migrated $copied save file(s) to SaveData")
        }
    }

    fun timestamp(): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

    fun fileTimestamp(): String = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
}

/**
 * Run 42: in-memory mirror of this process's own logcat stream.
 * Libretro cores and LibretroDroid write their diagnostics to the
 * Android system log under this process; the session log file never
 * sees them, which is why load failures used to surface only as a
 * generic message. While a game runs, the mirror keeps a rolling
 * buffer of the most recent lines; the game activity flushes the
 * buffer into Logs/nostalgia.log when the session ends, so a failure
 * report carries the core's own last words. Everything is defensive:
 * if logcat cannot be read on the device, the mirror stays empty and
 * the rest of the logging is unaffected.
 */
object NostalgiaLogcatCapture {
    private const val MAX_LINES = 300
    private const val MAX_LINE_LENGTH = 512

    private val lock = Any()
    private val buffer = ArrayDeque<String>()

    @Volatile
    private var active = false

    @Volatile
    private var process: Process? = null

    fun start() {
        if (active) return
        active = true
        val thread =
            Thread {
                try {
                    val started =
                        Runtime.getRuntime().exec(
                            arrayOf(
                                "logcat",
                                "-v",
                                "threadtime",
                                "--pid=${android.os.Process.myPid()}",
                            ),
                        )
                    process = started
                    started.inputStream.bufferedReader().forEachLine { line ->
                        if (!active) return@forEachLine
                        synchronized(lock) {
                            buffer.addLast(line.take(MAX_LINE_LENGTH))
                            while (buffer.size > MAX_LINES) buffer.removeFirst()
                        }
                    }
                } catch (e: Exception) {
                    // Logcat unavailable on this device: fail silently.
                } finally {
                    process = null
                }
            }
        thread.isDaemon = true
        thread.name = "nostalgia-logcat-capture"
        thread.start()
    }

    /** Writes the buffered lines into the session log, then stops the capture. */
    fun flushToLog(
        context: Context,
        reason: String,
    ) {
        if (!active) return
        active = false
        val lines =
            synchronized(lock) {
                val snapshot = buffer.toList()
                buffer.clear()
                snapshot
            }
        stop()
        if (lines.isEmpty()) {
            NostalgiaStorage.appendLog(
                context,
                "--- core/system log: no lines captured (session end: $reason) ---",
            )
            return
        }
        val block =
            buildString {
                append("--- core/system log (last ${lines.size} lines, session end: $reason) ---\n")
                lines.forEach { append(it).append('\n') }
                append("--- end core/system log ---")
            }
        NostalgiaStorage.appendLog(context, block)
    }

    private fun stop() {
        try {
            process?.destroy()
        } catch (e: Exception) {
            // Best effort only.
        }
        process = null
    }
}

object NostalgiaCrashLogger {
    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val report =
                    buildString {
                        append("NOSTALGIA CRASH ").append(NostalgiaStorage.timestamp()).append('\n')
                        append("thread: ").append(thread.name).append('\n')
                        append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                        append(" (Android ").append(Build.VERSION.RELEASE).append(")\n")
                        append(sw.toString())
                    }
                val file =
                    File(
                        NostalgiaStorage.logsDir(appContext),
                        "crash-${NostalgiaStorage.fileTimestamp()}.txt",
                    )
                file.writeText(report)
                NostalgiaStorage.appendLog(
                    appContext,
                    "CRASH recorded in ${file.name}: ${throwable.javaClass.simpleName}: ${throwable.message}",
                )
            } catch (e: Exception) {
                // The original handler still runs below.
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            }
        }
    }
}

/**
 * Asks for the notification permission as part of the first-run permission
 * flow (once storage access is in place), so it never has to surface as a
 * card on the Home screen.
 */
fun Activity.requestNostalgiaNotificationsOnce() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    if (!NostalgiaStorage.hasAccess(this)) return
    val granted =
        ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    if (granted) return
    val prefs = getSharedPreferences("nostalgia", Context.MODE_PRIVATE)
    if (prefs.getBoolean("notif_requested", false)) return
    prefs.edit().putBoolean("notif_requested", true).apply()
    androidx.core.app.ActivityCompat.requestPermissions(
        this,
        arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
        1001,
    )
}

/** Immersive fullscreen: system bars hidden, revealed briefly by an edge swipe. */
fun Activity.applyNostalgiaImmersive() {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    val controller = WindowInsetsControllerCompat(window, window.decorView)
    controller.hide(WindowInsetsCompat.Type.systemBars())
    controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
}

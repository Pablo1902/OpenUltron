package com.ultron.phone

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageInfo
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import app.tauri.annotation.Command
import app.tauri.annotation.InvokeArg
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Channel
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSArray
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

@InvokeArg
class UpdateArgs {
    var url: String = ""
    var sha256: String = ""
    lateinit var onData: Channel
}

/**
 * Ultron's own updates (frontend/src/lib/update.ts finds them): downloads the app from this project's
 * releases on GitHub, and hands it to Android's installer, which asks you. Android itself refuses an
 * update that isn't signed with the key of the app you have.
 */
@TauriPlugin
class UpdatePlugin(private val activity: Activity) : Plugin(activity) {
    private val work = Executors.newSingleThreadExecutor()
    private val file get() = File(activity.cacheDir, "update/Ultron.apk") // private: no other app can change it

    /** The version you have, the kinds of phone chip it runs on, and the version waiting to be installed. */
    @Command
    fun state(invoke: Invoke) {
        val mine = activity.packageManager.getPackageInfo(activity.packageName, 0)
        val waiting = newer(file, mine)
        if (waiting == null) file.delete() // installed already, or half a file
        invoke.resolve(JSObject().apply {
            put("version", mine.versionName)
            put("abis", JSArray().apply { Build.SUPPORTED_ABIS.forEach { put(it) } })
            put("ready", waiting?.versionName ?: "")
        })
    }

    @Command
    fun get(invoke: Invoke) {
        val a = invoke.parseArgs(UpdateArgs::class.java)
        if (!UpdateRules.allowed(a.url, a.sha256)) return invoke.reject("That isn't an Ultron update.")
        work.execute {
            val part = File(activity.cacheDir, "update/Ultron.part")
            var c: HttpURLConnection? = null
            try {
                part.parentFile?.mkdirs()
                c = URL(a.url).openConnection() as HttpURLConnection // GitHub sends it on to its own storage, https only
                c.connectTimeout = 15_000
                c.readTimeout = 30_000
                if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
                val size = c.contentLength.toLong()
                if (size > UpdateRules.MAX) throw IOException("too big")
                if (activity.cacheDir.usableSpace < maxOf(size, 0) * 3) return@execute invoke.reject("Your phone is almost full. Free some space and try again.")
                val sha = MessageDigest.getInstance("SHA-256")
                var done = 0L
                var told = -1
                c.inputStream.use { from ->
                    part.outputStream().use { to ->
                        val buf = ByteArray(1 shl 16)
                        while (true) {
                            val n = from.read(buf)
                            if (n < 0) break
                            done += n
                            if (done > UpdateRules.MAX) throw IOException("too big")
                            sha.update(buf, 0, n)
                            to.write(buf, 0, n)
                            val percent = if (size > 0) (done * 100 / size).toInt() else 0
                            if (percent != told) { told = percent; a.onData.send(JSObject().apply { put("percent", percent) }) }
                        }
                    }
                }
                val mine = activity.packageManager.getPackageInfo(activity.packageName, 0)
                if (sha.digest().joinToString("") { "%02x".format(it) } != a.sha256 || newer(part, mine) == null || !part.renameTo(file)) {
                    return@execute invoke.reject("The download was damaged. Please try again.")
                }
                invoke.resolve()
            } catch (_: IOException) {
                invoke.reject("The download stopped. Check your internet and try again.")
            } finally {
                c?.disconnect()
                part.delete()
            }
        }
    }

    /** Android shows its own install screen. The first time, it asks to allow installs from Ultron. */
    @Command
    fun install(invoke: Invoke) {
        if (newer(file, activity.packageManager.getPackageInfo(activity.packageName, 0)) == null) return invoke.reject("Please download the update again.")
        try {
            activity.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file), "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            invoke.resolve()
        } catch (_: Exception) {
            invoke.reject("Your phone didn't open its installer.")
        }
    }

    /** The app in that file, if it is a newer Ultron. */
    private fun newer(apk: File, mine: PackageInfo): PackageInfo? =
        (if (apk.exists()) activity.packageManager.getPackageArchiveInfo(apk.path, 0) else null)
            ?.takeIf { it.packageName == mine.packageName && PackageInfoCompat.getLongVersionCode(it) > PackageInfoCompat.getLongVersionCode(mine) }
}

object UpdateRules {
    const val MAX = 300_000_000L
    private val FROM = Regex("https://github\\.com/codeWithNitish01/OpenUltron/releases/download/android-v[0-9A-Za-z.-]+/[0-9A-Za-z.-]+\\.apk")

    /** Only this project's own Android releases, and only with the fingerprint GitHub gives for the file. */
    fun allowed(url: String, sha256: String) = FROM.matches(url) && Regex("[0-9a-f]{64}").matches(sha256)
}

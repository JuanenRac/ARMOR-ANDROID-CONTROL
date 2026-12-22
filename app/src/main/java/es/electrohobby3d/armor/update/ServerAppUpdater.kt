// =============================================================================
// ARMOR-ANDROID-CONTROL - app/src/main/java/es/electrohobby3d/armor/update/ServerAppUpdater.kt
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D) <electrohobby3d@gmail.com>
// GPL-3.0-or-later - see LICENSE
// =============================================================================
// ARMOR-ANDROID-CONTROL - the update that comes from ARMOR-SERVER on the local network, without GitHub, and the one of the watch that goes through this phone.
// Copyright (C) 2026 JuanenRac (Electro Hobby 3D). GPL-3.0-or-later.
//
// The server is a source, not an authority: a file is kept only when it has the size and SHA-256 the server announced, is this application, has that version code
// and is signed with a certificate of the installed app. Android's installer checks the signature again and asks the person.
package es.electrohobby3d.armor.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import es.electrohobby3d.armor.WatchRelay
import es.electrohobby3d.armor.network.ArmorApiClient
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class ServerAppUpdater(context: Context, private val api: ArmorApiClient = ArmorApiClient()) {
    private val app = context.applicationContext

    fun apps(origin: String): List<ServerApp> = ServerAppParser.parse(api.appReleases(origin))

    val packageName: String get() = app.packageName
    fun installedVersionCode(): Long = versionCode(installed())
    fun installedSigners(): Set<String> = signers(installed())

    /** Where the file of [release] is kept: the folder the installer is allowed to read (res/xml/update_file_paths.xml). */
    private fun fileOf(release: ServerApp) = File(File(app.cacheDir, FOLDER).apply { mkdirs() }, "ARMOR-from-server-${release.app}.apk")

    /** Downloads [release] and returns the file only when it passes every check; null otherwise, with nothing left on the disk. Throws when the server cannot be reached. */
    fun download(origin: String, release: ServerApp, onProgress: (Int) -> Unit): File? {
        val apk = fileOf(release)
        val part = File(apk.path + ".part")
        part.delete()
        apk.delete()
        val connection = api.appFile(origin, release.app)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var received = 0L
            var shown = -1
            connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        received += read
                        if (received > release.size) break   // more than was announced is never written
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        val percent = (received * 100 / release.size).toInt()
                        if (percent != shown) { shown = percent; onProgress(percent) }
                    }
                }
            }
            val whole = received == release.size && digest.digest().joinToString("") { "%02x".format(it) } == release.sha256
            if (!whole || !part.renameTo(apk)) return null
        } finally {
            connection.disconnect()
            part.delete()
        }
        if (!passes(apk, release)) { apk.delete(); return null }
        return apk
    }

    /** The downloaded file of [release] when it is still there and still passes: used when the person comes back from the permission screen. */
    fun downloaded(release: ServerApp): File? = fileOf(release).takeIf { it.isFile && passes(it, release) }

    private fun passes(apk: File, release: ServerApp): Boolean {
        val candidate = archive(apk) ?: return false
        val newer = release.app == ServerAppParser.WATCH || versionCode(candidate) > installedVersionCode()
        // Stricter than for a release of GitHub: a file whose certificate cannot be read is not taken.
        return candidate.packageName == app.packageName && versionCode(candidate) == release.versionCode && newer && signers(candidate).any { it in installedSigners() }
    }

    /** The watches that have the watch app, else the connected ones. Waits for the Data Layer: never on the main thread. */
    fun watches(): List<String> = try {
        val capable = try {
            Tasks.await(Wearable.getCapabilityClient(app).getCapability(WatchRelay.CAPABILITY_WATCH, CapabilityClient.FILTER_REACHABLE), TIMEOUT_S, TimeUnit.SECONDS).nodes
        } catch (_: Exception) { emptySet() }
        WatchRelay.targets(capable, Tasks.await(Wearable.getNodeClient(app).connectedNodes, TIMEOUT_S, TimeUnit.SECONDS)).map { it.id }
    } catch (_: Exception) { emptyList() }

    /** Sends the offer of [release] to the watch [node]. */
    fun offer(node: String, release: ServerApp): Boolean {
        val message = WatchUpdateProtocol.offer(release) ?: return false
        return try {
            Tasks.await(Wearable.getMessageClient(app).sendMessage(node, WatchUpdateProtocol.PATH_OFFER, message.toByteArray(Charsets.UTF_8)), TIMEOUT_S, TimeUnit.SECONDS)
            true
        } catch (_: Exception) { false }
    }

    /** Writes the file into a channel to the watch [node], which asked for it. The watch closes the channel once it has read it. */
    fun sendFile(node: String, apk: File): Boolean = try {
        val client = Wearable.getChannelClient(app)
        val channel = Tasks.await(client.openChannel(node, WatchUpdateProtocol.PATH_APK), TIMEOUT_S * 3, TimeUnit.SECONDS)
        try {
            Tasks.await(client.getOutputStream(channel), TIMEOUT_S * 3, TimeUnit.SECONDS).use { output -> apk.inputStream().use { it.copyTo(output) } }
            true
        } catch (error: IOException) {
            client.close(channel)
            false
        }
    } catch (_: Exception) { false }

    @Suppress("DEPRECATION")
    private fun flags(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun installed(): PackageInfo = app.packageManager.getPackageInfo(app.packageName, flags())

    @Suppress("DEPRECATION")
    private fun archive(apk: File): PackageInfo? = app.packageManager.getPackageArchiveInfo(apk.absolutePath, flags())

    @Suppress("DEPRECATION")
    private fun versionCode(info: PackageInfo): Long = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signing = info.signingInfo ?: return emptySet()
            if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory
        } else info.signatures
        return signatures.orEmpty().map { SignerCheck.digest(it.toByteArray()) }.toSet()
    }

    private companion object {
        const val FOLDER = "updates"
        const val TIMEOUT_S = 5L
    }
}

package com.apkupdater.util

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.PendingIntent.FLAG_MUTABLE
import android.app.PendingIntent.FLAG_UPDATE_CURRENT
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.core.net.toUri
import com.apkupdater.data.ui.AppInstallStatus
import com.apkupdater.data.ui.AppInstallProgress
import com.apkupdater.prefs.Prefs
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

class SessionInstaller(
    private val context: Context,
    private val installLog: InstallLog,
    private val prefs: Prefs,
) {
    companion object {
        const val INSTALL_ACTION = "com.apkupdater.INSTALL_ACTION"
        const val EXTRA_INSTALL_ID = "com.apkupdater.extra.INSTALL_ID"
    }

    private data class ApkEntry(val file: File, val installerName: String)

    private val activeSessions = ConcurrentHashMap<Int, Int>()
    private val packageNamePattern = Regex("""[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+""")

    fun checkPermission(): Boolean {
        if (Build.VERSION.SDK_INT < 26) return true
        return context.packageManager.canRequestPackageInstalls()
    }

    fun isRootInstallActive(): Boolean =
        prefs.rootInstall.get() && runCatching { Shell.getShell().isRoot }.getOrDefault(defaultValue = false)

    fun openInstallSettings() {
        if (Build.VERSION.SDK_INT >= 26) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = "package:${context.packageName}".toUri()
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun cancel(id: Int) {
        activeSessions.remove(id)?.let { sessionId ->
            runCatching { context.packageManager.packageInstaller.abandonSession(sessionId) }
        }
    }

    fun complete(id: Int) {
        activeSessions.remove(id)
    }

    suspend fun install(id: Int, packageName: String, stream: InputStream): Boolean {
        val tempFile = File(getTempDir(), "install_${id}_${System.currentTimeMillis()}.tmp")
        return try {
            withContext(Dispatchers.IO) {
                copyWithProgress(id, stream, tempFile)
            }
            install(id, packageName, tempFile)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e("SessionInstaller", "Install failed", error)
            installLog.logError("Install failed", error)
            installLog.emitStatus(
                AppInstallStatus(
                    success = false,
                    id = id,
                    snack = true,
                    errorMessage = "Install Error: ${error.message}",
                ),
            )
            false
        } finally {
            tempFile.delete()
        }
    }

    suspend fun install(id: Int, packageName: String, file: File): Boolean =
        if (isZipWithApks(file)) {
            installLog.log("Detected Bundle/XAPK for $packageName")
            installXapkFile(id, packageName, file)
        } else {
            install(id, packageName, listOf(file))
        }

    private fun isZipWithApks(file: File): Boolean =
        runCatching {
            ZipFile(file).use { zip ->
                zip.entries().asSequence().any {
                    it.name.endsWith(".apk", ignoreCase = true) && !it.isDirectory
                }
            }
        }.getOrDefault(defaultValue = false)

    private suspend fun installXapkFile(id: Int, packageName: String, file: File): Boolean {
        installLog.log("Extracting XAPK for $packageName")
        val tempDir = File(getTempDir(), "xapk_ext_${id}_${System.currentTimeMillis()}")

        return try {
            val (apks, obbs) = withContext(Dispatchers.IO) {
                extractXapkArchive(file, tempDir)
            }

            if (apks.isEmpty()) {
                throw IOException("No APK files found in bundle")
            }
            if (obbs.isNotEmpty()) {
                if (!isRootInstallActive()) {
                    throw IOException(
                        "This XAPK includes OBB expansion data. Android protects Android/obb from regular apps; " +
                            "enable Root Installation or use an installer that can install OBB data."
                    )
                }
                installObbFiles(packageName, obbs)
            }

            install(id, packageName, apks)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e("SessionInstaller", "XAPK installation failed", error)
            installLog.logError("XAPK installation failed for $packageName", error)
            installLog.emitStatus(
                AppInstallStatus(
                    success = false,
                    id = id,
                    snack = true,
                    errorMessage = "Bundle Error: ${error.message ?: "Unknown XAPK error"}",
                ),
            )
            false
        } finally {
            withContext(Dispatchers.IO) { tempDir.deleteRecursively() }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun installObbFiles(packageName: String, obbs: List<ExtractedObb>) = withContext(Dispatchers.IO) {
        if (!packageNamePattern.matches(packageName)) {
            throw IOException("XAPK contains an invalid package name")
        }

        val destination = "${Environment.getExternalStorageDirectory().absolutePath}/Android/obb/$packageName"
        val directoryResult = Shell.cmd("mkdir -p '$destination'").exec()
        if (!directoryResult.isSuccess) {
            throw IOException(
                (directoryResult.out + directoryResult.err).joinToString("\n").ifBlank {
                    "Could not create the OBB directory"
                }
            )
        }

        obbs.forEach { obb ->
            val target = "$destination/${obb.fileName}"
            val result = Shell.cmd("cp '${obb.file.absolutePath}' '$target' && chmod 644 '$target'").exec()
            if (!result.isSuccess) {
                throw IOException(
                    (result.out + result.err).joinToString("\n").ifBlank {
                        "Could not copy XAPK expansion data"
                    }
                )
            }
        }
    }

    suspend fun install(id: Int, packageName: String, files: List<File>): Boolean {
        if (!packageNamePattern.matches(packageName)) {
            installLog.emitStatus(
                AppInstallStatus(
                    success = false,
                    id = id,
                    snack = true,
                    errorMessage = "Invalid APK bundle: package name is invalid"
                )
            )
            return false
        }

        val entries = try {
            createApkEntries(packageName, files)
        } catch (error: Exception) {
            installLog.logError("Invalid APK bundle", error)
            installLog.emitStatus(
                AppInstallStatus(
                    success = false,
                    id = id,
                    snack = true,
                    errorMessage = "Invalid APK bundle: ${error.message}"
                )
            )
            return false
        }

        return if (isRootInstallActive()) {
            installLog.log("Using Root installer for $packageName")
            runRootInstallFiles(id, packageName, entries)
        } else {
            installLog.log("Using PackageInstaller for $packageName")
            installNew(id, packageName, entries)
        }
    }

    private fun createApkEntries(packageName: String, files: List<File>): List<ApkEntry> {
        if (files.isEmpty()) throw IOException("No APK files found")

        val entries = files.map { file ->
            val info = context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
            if (info == null) {
                val fallbackInstallerName = fallbackInstallerName(file)
                    ?: throw IOException("Could not read APK: ${file.name}")
                if (!isApkArchive(file)) {
                    throw IOException("Invalid split APK: ${file.name}")
                }
                ApkEntry(file, fallbackInstallerName)
            } else {
                if (info.packageName != packageName) {
                    throw IOException("APK package ${info.packageName} does not match $packageName")
                }

                @Suppress("UNNECESSARY_SAFE_CALL")
                val splitName = info.splitNames?.firstOrNull()?.takeIf(String::isNotBlank)
                if (splitName != null && !splitName.matches(Regex("[A-Za-z0-9_.-]+"))) {
                    throw IOException("Invalid APK split name")
                }
                ApkEntry(file, splitName?.let { "$it.apk" } ?: "base.apk")
            }
        }

        if (entries.none { it.installerName == "base.apk" }) {
            throw IOException("Bundle is missing its base APK")
        }
        if (entries.map { it.installerName }.toSet().size != entries.size) {
            throw IOException("Bundle contains duplicate APK splits")
        }
        return entries
    }

    private fun fallbackInstallerName(file: File): String? {
        val archiveName = file.name
        if (!archiveName.endsWith(".apk", ignoreCase = true)) return null

        val baseName = archiveName.dropLast(".apk".length)
        val installerName = when {
            baseName.equals("base", ignoreCase = true) -> "base.apk"
            baseName.startsWith("split_", ignoreCase = true) -> "$baseName.apk"
            baseName.startsWith("config.", ignoreCase = true) ||
                baseName.startsWith("config_", ignoreCase = true) -> "split_$baseName.apk"
            else -> return null
        }
        return installerName.takeIf { it.matches(Regex("[A-Za-z0-9_.-]+\\.apk", RegexOption.IGNORE_CASE)) }
    }

    private fun isApkArchive(file: File): Boolean =
        runCatching {
            ZipFile(file).use { zip -> zip.getEntry("AndroidManifest.xml") != null }
        }.getOrDefault(defaultValue = false)

    private fun copyWithProgress(id: Int, input: InputStream, output: File) {
        val buffer = ByteArray(128 * 1024)
        var totalRead = 0L
        var lastEmitted = 0L
        input.use { inStream ->
            output.outputStream().use { outStream ->
                var bytes = inStream.read(buffer)
                while (bytes >= 0) {
                    outStream.write(buffer, 0, bytes)
                    totalRead += bytes
                    if ((totalRead - lastEmitted) > 512 * 1024) {
                        installLog.emitProgress(AppInstallProgress(id, totalRead))
                        lastEmitted = totalRead
                    }
                    bytes = inStream.read(buffer)
                }
                installLog.emitProgress(AppInstallProgress(id, totalRead))
                outStream.flush()
            }
        }
        if (totalRead == 0L) throw IOException("Empty stream")
    }

    private suspend fun runRootInstallFiles(
        id: Int,
        packageName: String,
        entries: List<ApkEntry>
    ): Boolean = withContext(Dispatchers.IO) {
        val tempPaths = mutableListOf<String>()
        try {
            entries.forEachIndexed { index, entry ->
                val tempPath = "/data/local/tmp/apkupdater_${id}_$index.apk"
                tempPaths.add(tempPath)

                Shell.cmd("rm -f '$tempPath'").exec()
                val copy = Shell.cmd(
                    "cp '${entry.file.absolutePath}' '$tempPath' || cat '${entry.file.absolutePath}' > '$tempPath'"
                ).exec()
                if (!copy.isSuccess) {
                    throw IOException((copy.out + copy.err).joinToString("\n").ifBlank { "Could not copy APK for root install" })
                }
                val chmod = Shell.cmd("chmod 666 '$tempPath'").exec()
                if (!chmod.isSuccess) {
                    throw IOException((chmod.out + chmod.err).joinToString("\n").ifBlank { "Could not prepare APK for root install" })
                }
            }

            val flags = "-r -d -t"
            val bypassFlag = if (Build.VERSION.SDK_INT >= 34) " --bypass-low-target-sdk-block" else ""
            installLog.log("Root: Installing $packageName (${entries.size} files)")

            val result = if (entries.size == 1) {
                val direct = Shell.cmd("pm install $flags$bypassFlag '${tempPaths.first()}'").exec()
                if (direct.isSuccess) direct else runSessionRootInstall(
                    entries.mapIndexed { index, entry ->
                        entry.installerName.removeSuffix(".apk") to tempPaths[index]
                    },
                    bypassFlag
                )
            } else {
                runSessionRootInstall(
                    entries.mapIndexed { index, entry ->
                        entry.installerName.removeSuffix(".apk") to tempPaths[index]
                    },
                    bypassFlag
                )
            }

            if (!result.isSuccess) {
                val rawError = (result.out + result.err).joinToString("\n")
                installLog.log("Root Error: $packageName - $rawError")
                installLog.emitStatus(
                    AppInstallStatus(
                        success = false,
                        id = id,
                        snack = true,
                        errorMessage = "Root failed: ${friendlyRootError(rawError)}"
                    )
                )
            } else {
                installLog.log("Root: $packageName success")
                installLog.emitStatus(AppInstallStatus(success = true, id = id, snack = true))
            }
            result.isSuccess
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            installLog.logError("Root install error for $packageName", error)
            installLog.emitStatus(
                AppInstallStatus(
                    success = false,
                    id = id,
                    snack = true,
                    errorMessage = "Root Crash: ${error.message}",
                ),
            )
            false
        } finally {
            tempPaths.forEach { Shell.cmd("rm -f '$it'").exec() }
        }
    }

    private fun friendlyRootError(message: String): String = when {
        message.contains("REJECTED_BY_BUILDTYPE", true) ||
            message.contains("UPDATE_INCOMPATIBLE", true) ||
            message.contains("signatures do not match", true) ||
            message.contains("-3001") ->
            "Signature Mismatch: Update signature does not match installed version. Uninstall the app first to update."

        message.contains("INSTALL_FAILED_MISSING_SHARED_LIBRARY", true) ->
            "Missing shared library (e.g. TrichromeLibrary)"

        message.contains("is a persistent app", true) ->
            "Persistent system apps cannot be updated this way"

        message.contains("VERIFICATION_FAILURE", true) || message.contains("BLOCKED", true) ->
            "Blocked by Google Play Protect. Tap 'More details' -> 'Install anyway' in system popup."

        else -> message
    }

    private fun runSessionRootInstall(
        entries: List<Pair<String, String>>,
        bypassFlag: String
    ): Shell.Result {
        val flags = "-r -d -t"
        val createResult = Shell.cmd("pm install-create $flags$bypassFlag").exec()
        val sessionId = createResult.out.firstOrNull { it.contains("Success: created install session [") }
            ?.substringAfter("[")
            ?.substringBefore("]")

        if (sessionId == null) return createResult

        entries.forEach { (splitName, path) ->
            val writeResult = Shell.cmd("pm install-write $sessionId '$splitName' '$path'").exec()
            if (!writeResult.isSuccess) {
                Shell.cmd("pm install-abandon $sessionId").exec()
                return writeResult
            }
        }

        val commitResult = Shell.cmd("pm install-commit $sessionId").exec()
        if (!commitResult.isSuccess) Shell.cmd("pm install-abandon $sessionId").exec()
        return commitResult
    }

    private fun getTempDir(): File {
        val base = context.externalCacheDir ?: context.cacheDir
        return File(base, "installer_temp").apply { mkdirs() }
    }

    @SuppressLint("RequestInstallPackagesPolicy")
    private fun installNew(
        id: Int,
        packageName: String,
        entries: List<ApkEntry>
    ): Boolean {
        val packageInstaller = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)

        try {
            val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
            params.setAppLabel(appInfo.loadLabel(context.packageManager))
        } catch (_: Exception) {
            params.setAppLabel(packageName)
        }

        params.setAppPackageName(packageName)
        if (Build.VERSION.SDK_INT >= 33) params.setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE)
        params.setSize(entries.sumOf { it.file.length() })

        var createdSessionId: Int? = null
        return try {
            val sessionId = packageInstaller.createSession(params)
            createdSessionId = sessionId
            activeSessions[id] = sessionId
            installLog.currentInstallId = id

            packageInstaller.openSession(sessionId).use { session ->
                entries.forEach { entry ->
                    entry.file.inputStream().use { input ->
                        session.openWrite(entry.installerName, 0, entry.file.length()).use { output ->
                            input.copyTo(output)
                            session.fsync(output)
                        }
                    }
                }

                val broadcastIntent = Intent(context, InstallReceiver::class.java).apply {
                    action = INSTALL_ACTION
                    putExtra(EXTRA_INSTALL_ID, id)
                    putExtra(PackageInstaller.EXTRA_SESSION_ID, sessionId)
                }
                val pending = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    broadcastIntent,
                    FLAG_UPDATE_CURRENT or FLAG_MUTABLE
                )
                session.commit(pending.intentSender)
            }
            true
        } catch (error: Exception) {
            createdSessionId?.let { sessionId ->
                activeSessions.remove(id, sessionId)
                runCatching { packageInstaller.abandonSession(sessionId) }
            }
            Log.e("SessionInstaller", "Session failed", error)
            installLog.logError("PackageInstaller session failed", error)
            installLog.emitStatus(
                AppInstallStatus(
                    success = false,
                    id = id,
                    snack = true,
                    errorMessage = "Session failure: ${error.message}"
                )
            )
            false
        }
    }
}

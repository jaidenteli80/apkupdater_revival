package com.apkupdater.util

import com.google.gson.JsonParser
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.zip.ZipFile

internal data class ExtractedObb(
    val file: File,
    val fileName: String,
)

internal data class ExtractedXapk(
    val apks: List<File>,
    val obbs: List<ExtractedObb>,
)

internal fun extractXapkArchive(archive: File, destination: File): ExtractedXapk {
    if (!destination.mkdirs() && !destination.isDirectory) {
        throw IOException("Could not create temporary extraction directory")
    }

    return ZipFile(archive).use { zip ->
        val splitNames = readSplitNames(zip)
        val apks = mutableListOf<File>()
        val obbs = mutableListOf<ExtractedObb>()
        val apkNames = mutableSetOf<String>()
        val installerNames = mutableSetOf<String>()
        val obbNames = mutableSetOf<String>()
        val entries = zip.entries()

        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            if (entry.isDirectory) continue

            val normalizedName = normalizeArchivePath(entry.name)
                ?: throw IOException("XAPK contains an invalid archive path")
            val lowercaseName = normalizedName.lowercase(Locale.ROOT)
            when {
                lowercaseName.endsWith(".apk") -> {
                    val fileName = normalizedName.substringAfterLast('/')
                    if (!fileName.matches(Regex("[A-Za-z0-9_.-]+\\.apk", RegexOption.IGNORE_CASE))) {
                        throw IOException("XAPK contains an invalid APK file name")
                    }
                    if (!apkNames.add(fileName.lowercase(Locale.ROOT))) {
                        throw IOException("XAPK contains duplicate APK file names")
                    }

                    val installerName = splitNames[normalizedName.lowercase(Locale.ROOT)] ?: fileName
                    if (!installerName.matches(Regex("[A-Za-z0-9_.-]+\\.apk", RegexOption.IGNORE_CASE))) {
                        throw IOException("XAPK contains an invalid split name")
                    }
                    if (!installerNames.add(installerName.lowercase(Locale.ROOT))) {
                        throw IOException("XAPK contains duplicate APK split names")
                    }

                    // XAPK manifests can give generic files such as apk_1.apk their real split IDs.
                    val output = File(destination, installerName)
                    zip.getInputStream(entry).use { input ->
                        output.outputStream().use { outputStream -> input.copyTo(outputStream) }
                    }
                    apks.add(output)
                }

                lowercaseName.endsWith(".obb") -> {
                    val fileName = normalizedName.substringAfterLast('/')
                    if (!fileName.matches(Regex("[A-Za-z0-9_.-]+\\.obb", RegexOption.IGNORE_CASE))) {
                        throw IOException("XAPK contains an invalid OBB file name")
                    }
                    if (!obbNames.add(fileName.lowercase(Locale.ROOT))) {
                        throw IOException("XAPK contains duplicate OBB file names")
                    }

                    val output = File(destination, "obb_${obbs.size}_$fileName")
                    zip.getInputStream(entry).use { input ->
                        output.outputStream().use { outputStream -> input.copyTo(outputStream) }
                    }
                    obbs.add(ExtractedObb(output, fileName))
                }
            }
        }

        ExtractedXapk(apks, obbs)
    }
}

private fun readSplitNames(zip: ZipFile): Map<String, String> {
    val manifestEntry = zip.entries().asSequence().firstOrNull { entry ->
        normalizeArchivePath(entry.name)?.substringAfterLast('/')?.equals("manifest.json", ignoreCase = true) == true
    } ?: return emptyMap()

    val manifest = try {
        zip.getInputStream(manifestEntry).bufferedReader(Charsets.UTF_8).use {
            JsonParser.parseReader(it).asJsonObject
        }
    } catch (error: Exception) {
        throw IOException("Could not read XAPK manifest", error)
    }
    val splitApks = manifest.getAsJsonArray("split_apks") ?: return emptyMap()
    val splitNames = mutableMapOf<String, String>()

    splitApks.forEach { split ->
        if (!split.isJsonObject) throw IOException("XAPK manifest contains an invalid APK entry")
        val details = split.asJsonObject
        val file = details["file"]?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
            ?: throw IOException("XAPK manifest is missing an APK file name")
        val splitId = details["id"]?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
            ?: throw IOException("XAPK manifest is missing a split ID")
        val normalizedFile = normalizeArchivePath(file)
            ?: throw IOException("XAPK manifest contains an invalid APK path")
        val normalizedId = splitId.trim()
        if (!normalizedId.matches(Regex("[A-Za-z0-9_.-]+"))) {
            throw IOException("XAPK manifest contains an invalid split ID")
        }

        val installerName = if (normalizedId.equals("base", ignoreCase = true)) {
            "base.apk"
        } else {
            "${if (normalizedId.startsWith("split_", ignoreCase = true)) normalizedId else "split_$normalizedId"}.apk"
        }
        if (splitNames.put(normalizedFile.lowercase(Locale.ROOT), installerName) != null) {
            throw IOException("XAPK manifest contains duplicate APK entries")
        }
    }

    return splitNames
}

private fun normalizeArchivePath(path: String): String? {
    val segments = path.replace('\\', '/')
        .split('/')
        .filterNot { it.isEmpty() }
        .filterNot { it == "." }
    if (segments.isEmpty() || segments.any { it == ".." }) return null
    return segments.joinToString("/")
}

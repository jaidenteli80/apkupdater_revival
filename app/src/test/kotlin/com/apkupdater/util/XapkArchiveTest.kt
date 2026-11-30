package com.apkupdater.util

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XapkArchiveTest {

    @Test
    fun extractsBaseAndSplitApksAndObbFilesWithoutUsingArchivePaths() {
        val root = Files.createTempDirectory("xapk-test").toFile()
        try {
            val archive = File(root, "bundle.xapk")
            ZipOutputStream(archive.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("base.apk"))
                zip.write("base".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("split_config.arm64_v8a.apk"))
                zip.write("split".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("Android/obb/com.example.game/main.12.com.example.game.obb"))
                zip.write("obb".toByteArray())
                zip.closeEntry()
            }

            val (apks, obbs) = extractXapkArchive(archive, File(root, "temp"))

            assertEquals(2, apks.size)
            assertEquals("base.apk", apks.first().name)
            assertEquals("split_config.arm64_v8a.apk", apks.last().name)
            assertEquals("base", apks.first().readText())
            assertEquals("main.12.com.example.game.obb", obbs.single().fileName)
            assertEquals("obb", obbs.single().file.readText())
            assertTrue(obbs.single().file.parentFile == File(root, "temp"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun usesManifestSplitIdsForGenericApkFileNames() {
        val root = Files.createTempDirectory("xapk-test-manifest").toFile()
        try {
            val archive = File(root, "bundle.xapk")
            ZipOutputStream(archive.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write(
                    """{"split_apks":[{"file":"apk_1.apk","id":"base"},{"file":"apk_2.apk","id":"config.arm64_v8a"}]}"""
                        .toByteArray(),
                )
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("apk_1.apk"))
                zip.write("base".toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("apk_2.apk"))
                zip.write("split".toByteArray())
                zip.closeEntry()
            }

            val (apks, _) = extractXapkArchive(archive, File(root, "temp"))

            assertEquals(listOf("base.apk", "split_config.arm64_v8a.apk"), apks.map { it.name })
            assertEquals(listOf("base", "split"), apks.map { it.readText() })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test(expected = java.io.IOException::class)
    fun rejectsDuplicateObbNames() {
        val root = Files.createTempDirectory("xapk-test-duplicate").toFile()
        try {
            val archive = File(root, "bundle.xapk")
            ZipOutputStream(archive.outputStream()).use { zip ->
                listOf("first/main.1.com.example.game.obb", "second/main.1.com.example.game.obb").forEach { name ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(byteArrayOf(1))
                    zip.closeEntry()
                }
            }

            extractXapkArchive(archive, File(root, "temp"))
        } finally {
            root.deleteRecursively()
        }
    }
}

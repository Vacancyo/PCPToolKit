package com.pcptoolkit.app.core.file

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class PcpFileUtilsTest {
    private fun tempDir(): File = Files.createTempDirectory("pcp-file-test").toFile()

    @Test
    fun availableNameKeepsOriginalOrAddsSequencePerStrategy() {
        val existing = setOf("a.txt", "a (1).txt")
        assertEquals("a.txt", availableName("a.txt", true) { false })
        assertEquals("a (2).txt", availableName("a.txt", true) { it in existing })
        assertEquals("a (1).txt", availableName("a.txt", false) { it in setOf("a.txt") })
        assertEquals("README (1)", availableName("README", true) { it == "README" })
        assertEquals(".env (1)", availableName(".env", true) { it == ".env" })
        assertEquals(
            "a_1.txt",
            availableName(
                "a.txt",
                true,
                format = { b, i, e -> "${b}_$i$e" },
                exists = { it == "a.txt" }
            )
        )
    }

    @Test
    fun metadataAndPermissionsPreserveExistingFormat() {
        assertEquals("0 B", formatFileSize(0))
        assertEquals("1023 B", formatFileSize(1023))
        assertEquals("1.0 KB", formatFileSize(1024))
        assertEquals("1.5 MB", formatFileSize(1536L * 1024))
        assertEquals("—", formatModifiedTime(0))
        assertEquals("rwxr-xr--", formatUnixPermissions(0b111_101_100))
        assertEquals("---------", formatUnixPermissions(0))
    }

    @Test
    fun containedRejectsSiblingPrefixAndAbsoluteEscape() {
        val base = tempDir()
        try {
            val root = File(base, "root").apply { mkdirs() }
            val child = File(root, "child/file").apply { parentFile?.mkdirs(); writeText("x") }
            val sibling = File(base, "root2/file").apply { parentFile?.mkdirs(); writeText("x") }
            assertTrue(isContained(root, child, allowRoot = true))
            assertTrue(isContained(root, child, allowRoot = false))
            assertTrue(isContained(root, root, allowRoot = true))
            assertFalse(isContained(root, root, allowRoot = false))
            assertFalse(isContained(root, sibling, allowRoot = true))
            assertFalse(isContained(root, File(root, "../root2/file"), allowRoot = true))
        } finally {
            base.deleteRecursively()
        }
    }

    @Test
    fun jobDirectoriesAreIndependentAndCreated() {
        val base = tempDir()
        try {
            val first = createJobDirectory(File(base, "conversion"), "rton-")
            val second = createJobDirectory(File(base, "conversion"), "rton-")
            assertTrue(first.isDirectory)
            assertTrue(second.isDirectory)
            assertTrue(first.name.startsWith("rton-"))
            assertFalse(first.absolutePath == second.absolutePath)
            first.deleteRecursively()
            assertTrue(second.isDirectory)
        } finally {
            base.deleteRecursively()
        }
    }

    @Test
    fun parallelJobDirectoriesNeverShareOrDeleteEachOther() {
        val base = tempDir()
        val pool = Executors.newFixedThreadPool(8)
        try {
            val jobs = (1..64).map {
                pool.submit<File> { createJobDirectory(File(base, "conversion"), "job-") }
            }.map { it.get() }
            assertEquals(64, jobs.map { it.absolutePath }.toSet().size)
            assertTrue(jobs.all { it.isDirectory })
            jobs.forEach { job -> File(job, "out.txt").writeText(job.name) }
            jobs.take(32).forEach { it.deleteRecursively() }
            assertTrue(jobs.drop(32).all { job ->
                job.isDirectory && File(job, "out.txt").readText() == job.name
            })
        } finally {
            pool.shutdownNow()
            base.deleteRecursively()
        }
    }

    @Test
    fun zipTreePreservesOrderNamesAndDirectorySlashes() {
        val base = tempDir()
        try {
            val root = File(base, "dir").apply { mkdirs() }
            File(root, "b.txt").writeText("bbb")
            File(root, "sub").mkdirs()
            File(root, "sub/a.txt").writeText("aaa")
            val out = File(base, "out.zip")
            ZipOutputStream(out.outputStream()).use { zip ->
                zip.addZipTree(root) { child ->
                    if (child == root) "top"
                    else "top/" + child.relativeTo(root).invariantSeparatorsPath
                }
            }
            val entries = linkedMapOf<String, String>()
            ZipInputStream(out.inputStream()).use { input ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    entries[entry.name] = if (entry.isDirectory) "" else input.readBytes().decodeToString()
                }
            }
            assertEquals(
                listOf("top/", "top/b.txt", "top/sub/", "top/sub/a.txt"),
                entries.keys.toList()
            )
            assertEquals("bbb", entries["top/b.txt"])
            assertEquals("aaa", entries["top/sub/a.txt"])
        } finally {
            base.deleteRecursively()
        }
    }

    @Test
    fun fileMetadataFallbackKeepsSizeTimeAndUnknownPermissions() {
        val base = tempDir()
        try {
            val file = File(base, "sample.pcs").apply { writeText("sample") }
            val metadata = readFileProperties(file)
            assertEquals(file.name, metadata.name)
            assertFalse(metadata.isDirectory)
            assertEquals(file.length(), metadata.size)
            assertEquals(file.lastModified(), metadata.lastModified)
            assertEquals("---------", metadata.permissions)
            assertEquals("?", metadata.owner)
            assertEquals("?", metadata.group)
            val directory = readFileProperties(base, zeroDirectorySize = true)
            assertTrue(directory.isDirectory)
            assertEquals(0L, directory.size)
        } finally {
            base.deleteRecursively()
        }
    }

    @Test
    fun shareCopyPreservesRequestedNameAndBinaryContents() {
        val base = tempDir()
        try {
            val bytes = ByteArray(1024 * 1024 + 17) { (it % 251).toByte() }
            val source = File(base, "source").apply { writeBytes(bytes) }
            val directory = File(base, "share").apply { mkdirs() }
            val copy = copyShareFile(source, directory, "export.pcs")
            assertEquals(File(directory, "export.pcs"), copy)
            org.junit.Assert.assertArrayEquals(bytes, copy.readBytes())
            org.junit.Assert.assertArrayEquals(bytes, source.readBytes())
            val error = org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
                copyShareFile(base, directory, "folder")
            }
            assertEquals("not_a_file", error.message)
            assertFalse(File(directory, "folder").exists())
        } finally {
            base.deleteRecursively()
        }
    }

    @Test
    fun requestGateRejectsStaleAndInvalidatedTokens() {
        val gate = LatestRequestGate<String>()
        val first = gate.begin("A")
        val second = gate.begin("B")
        assertFalse(gate.isCurrent(first, "A"))
        assertTrue(gate.isCurrent(second, "B"))
        assertFalse(gate.isCurrent(second, "A"))
        gate.invalidate()
        assertFalse(gate.isCurrent(second, "B"))
    }
}

package com.pcptoolkit.sandbox.utils;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Random;

import static org.junit.Assert.*;

public class UtilityRegressionTest {
    @Test public void triePreservesFirstMatchingPrefixAndUnmatchedPaths() {
        TrieTree trie = new TrieTree();
        trie.addAll(Arrays.asList("/data/data/game", "/data", "/storage/emulated/0",
                "", "汉字"));
        trie.add("/data");
        assertEquals("/data", trie.search("/data/data/game/save"));
        assertEquals("/storage/emulated/0", trie.search("/storage/emulated/0/Android/data"));
        assertEquals("汉字", trie.search("汉字/文件"));
        assertNull(trie.search(""));
        assertNull(trie.search("/unknown"));
        assertNull(trie.search("/dat"));
    }

    @Test public void arrayMatchingRemainsExactAndSequenceStartsAtOne() {
        Object[] values = {null, "first", 1, "second", 2L};
        assertEquals(1, ArrayUtils.indexOfFirst(values, String.class));
        assertEquals(3, ArrayUtils.indexOfLast(values, String.class));
        assertEquals(3, ArrayUtils.indexOf(values, String.class, 2));
        assertEquals(-1, ArrayUtils.indexOf(values, String.class, 0));
        assertEquals(-1, ArrayUtils.indexOf(values, String.class, 3));
        assertEquals(-1, ArrayUtils.indexOfFirst(values, Number.class));
        assertEquals(-1, ArrayUtils.indexOfFirst(null, String.class));
        assertArrayEquals(new String[]{"a", null}, ArrayUtils.trimToSize(new String[]{"a"}, 2));
    }

    @Test public void fileCopyPreservesBytesAndFailedJarCopyKeepsTarget() throws Exception {
        File directory = Files.createTempDirectory("pcp-utils").toFile();
        try {
            File source = new File(directory, "source.bin");
            File target = new File(directory, "target.bin");
            byte[] data = new byte[1024 * 1024 + 19];
            new Random(81).nextBytes(data);
            FileUtils.writeToFile(data, source);
            FileUtils.copyFile(source, target);
            assertArrayEquals(data, Files.readAllBytes(target.toPath()));
            try (InputStream in = Files.newInputStream(source.toPath())) {
                JarUtils.copyFileWithProgress(in, target, "source.bin");
            }
            assertArrayEquals(data, Files.readAllBytes(target.toPath()));
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder expected = new StringBuilder();
            for (byte value : hash) expected.append(String.format("%02x", value & 0xff));
            assertEquals(expected.toString(), JarUtils.calculateFileHash(target));
            try {
                JarUtils.copyFileWithProgress(new InputStream() {
                    @Override public int read() throws IOException {
                        throw new IOException("test input failure");
                    }
                }, target, "failed.bin");
                fail("Copy should report a failed input");
            } catch (IOException expectedFailure) {
                assertArrayEquals(data, Files.readAllBytes(target.toPath()));
            }
        } finally {
            FileUtils.deleteDir(directory);
        }
    }

    @Test public void md5OutputIsUnchanged() {
        assertEquals("900150983cd24fb0d6963f7d28e17f72", Md5Utils.md5("abc"));
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", Md5Utils.md5(""));
        assertNull(Md5Utils.md5(null));
    }
}

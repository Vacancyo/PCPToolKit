package com.pcptoolkit.sandbox.core.system.pm;

import com.pcptoolkit.sandbox.utils.FileUtils;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public class ZipEntryCopyTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test public void copiesExactBytes() throws Exception {
        File zipFile = folder.newFile("valid.zip");
        byte[] bytes = {1, 2, 3, 4};
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(zipFile.toPath()))) {
            zip.putNextEntry(new ZipEntry("split.apk"));
            zip.write(bytes);
            zip.closeEntry();
        }
        File output = folder.newFile("split.apk");
        try (ZipFile zip = new ZipFile(zipFile)) {
            FileUtils.copyZipEntry(zip, zip.getEntry("split.apk"), output);
        }
        assertArrayEquals(bytes, Files.readAllBytes(output.toPath()));
    }

    @Test public void crcMismatchFailsRatherThanAcceptCorruptSplit() throws Exception {
        File zipFile = folder.newFile("corrupt.zip");
        byte[] bytes = {12, 34, 56, 78};
        CRC32 crc = new CRC32();
        crc.update(bytes);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(zipFile.toPath()))) {
            ZipEntry entry = new ZipEntry("split.apk");
            entry.setMethod(ZipEntry.STORED);
            entry.setSize(bytes.length);
            entry.setCompressedSize(bytes.length);
            entry.setCrc(crc.getValue());
            zip.putNextEntry(entry);
            zip.write(bytes);
            zip.closeEntry();
        }
        byte[] archive = Files.readAllBytes(zipFile.toPath());
        // Local ZIP header: 30 bytes followed by name and optional extra.
        int nameSize = (archive[26] & 255) | ((archive[27] & 255) << 8);
        int extraSize = (archive[28] & 255) | ((archive[29] & 255) << 8);
        archive[30 + nameSize + extraSize] ^= 1;
        Files.write(zipFile.toPath(), archive);
        try (ZipFile zip = new ZipFile(zipFile)) {
            try {
                FileUtils.copyZipEntry(zip, zip.getEntry("split.apk"), folder.newFile("out.apk"));
                fail("Expected corrupt entry to fail");
            } catch (IOException expected) {
                assertNotNull(expected.getMessage());
            }
        }
    }
}

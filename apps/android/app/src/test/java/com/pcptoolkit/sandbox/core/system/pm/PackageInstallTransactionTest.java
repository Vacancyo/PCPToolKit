package com.pcptoolkit.sandbox.core.system.pm;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.*;

public class PackageInstallTransactionTest {
    private static final String PKG = "com.example.game";
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private File root() throws IOException { return folder.newFolder("app"); }
    private File live(File root) { return new File(root, PKG); }
    private File stage(File root) { return new File(root, ".install-stage-" + PKG); }
    private File backup(File root) { return new File(root, ".install-backup-" + PKG); }

    private void version(File dir, String tag) throws IOException {
        PackageInstallTransaction.ensureDirectory(dir);
        for (String name : new String[]{"base.apk", "package.conf"}) {
            Files.write(new File(dir, name).toPath(), tag.getBytes(StandardCharsets.UTF_8));
        }
    }

    private void assertVersion(File dir, String tag) throws IOException {
        for (String name : new String[]{"base.apk", "package.conf"}) {
            assertEquals(tag, new String(Files.readAllBytes(new File(dir, name).toPath()), StandardCharsets.UTF_8));
        }
    }

    @Test public void failedPreparationKeepsOldCodeAndSave() throws Exception {
        File root = root();
        version(live(root), "old");
        File userData = folder.newFile("save");
        Files.write(userData.toPath(), new byte[]{7, 9});
        try (PackageInstallTransaction tx = new PackageInstallTransaction(root, PKG)) {
            Files.write(new File(tx.stageDirectory(), "base.apk").toPath(), new byte[]{1});
            throw new IOException("simulated split/config write failure");
        } catch (IOException expected) {
            assertEquals("simulated split/config write failure", expected.getMessage());
        }
        assertVersion(live(root), "old");
        assertArrayEquals(new byte[]{7, 9}, Files.readAllBytes(userData.toPath()));
        assertFalse(stage(root).exists());
        assertFalse(backup(root).exists());
    }

    @Test public void newInstallFailureDoesNotCreateLiveEntry() throws Exception {
        File root = root();
        try (PackageInstallTransaction tx = new PackageInstallTransaction(root, PKG)) {
            version(tx.stageDirectory(), "new");
            // No commit; metadata could not be published.
        }
        assertFalse(live(root).exists());
        assertFalse(stage(root).exists());
    }

    @Test public void swapThenPublicationFailureRestoresOldVersion() throws Exception {
        File root = root();
        version(live(root), "old");
        try (PackageInstallTransaction tx = new PackageInstallTransaction(root, PKG)) {
            version(tx.stageDirectory(), "new");
            tx.swap();
            assertVersion(live(root), "new");
            assertVersion(backup(root), "old");
        }
        assertVersion(live(root), "old");
        assertFalse(backup(root).exists());
        assertFalse(stage(root).exists());
    }

    @Test public void failedFirstPublicationRemovesLiveEntry() throws Exception {
        File root = root();
        try (PackageInstallTransaction tx = new PackageInstallTransaction(root, PKG)) {
            version(tx.stageDirectory(), "new");
            tx.swap();
        }
        assertFalse(live(root).exists());
        assertFalse(stage(root).exists());
    }

    @Test public void commitReplacesCodeAndMetadataTogether() throws Exception {
        File root = root();
        version(live(root), "old");
        File staleSplit = new File(live(root), "obsolete.apk");
        assertTrue(staleSplit.createNewFile());
        try (PackageInstallTransaction tx = new PackageInstallTransaction(root, PKG)) {
            version(tx.stageDirectory(), "new");
            tx.swap();
            tx.commit();
        }
        assertVersion(live(root), "new");
        assertFalse(staleSplit.exists());
        assertFalse(stage(root).exists());
        assertFalse(backup(root).exists());
    }

    @Test public void restartBeforeSwapDiscardsIncompleteStage() throws Exception {
        File root = root();
        version(live(root), "old");
        version(stage(root), "new");
        PackageInstallTransaction.recoverAll(root);
        assertVersion(live(root), "old");
        assertFalse(stage(root).exists());
    }

    @Test public void restartBetweenRenamesRestoresBackup() throws Exception {
        File root = root();
        version(backup(root), "old");
        version(stage(root), "new");
        PackageInstallTransaction.recoverAll(root);
        assertVersion(live(root), "old");
        assertFalse(backup(root).exists());
        assertFalse(stage(root).exists());
    }

    @Test public void restartAfterSwapKeepsNewVersion() throws Exception {
        File root = root();
        version(backup(root), "old");
        version(live(root), "new");
        PackageInstallTransaction.recoverAll(root);
        assertVersion(live(root), "new");
        assertFalse(backup(root).exists());
    }

    @Test public void missingStagingDirectoryCannotDestroyOldVersion() throws Exception {
        File root = root();
        version(live(root), "old");
        try (PackageInstallTransaction tx = new PackageInstallTransaction(root, PKG)) {
            assertTrue(tx.stageDirectory().delete());
            try {
                tx.swap();
                fail("Expected failed rename");
            } catch (IOException expected) {
                assertVersion(live(root), "old");
            }
        }
        assertVersion(live(root), "old");
    }

    @Test public void uninstallWithOldBackupDoesNotResurrect() throws Exception {
        File root = root();
        version(live(root), "current");
        version(backup(root), "old");
        PackageInstallTransaction.recoverPackage(root, PKG);
        File removed = PackageInstallTransaction.moveToRemoved(root, PKG);
        assertVersion(removed, "current");
        assertFalse(live(root).exists());
        PackageInstallTransaction.recoverAll(root);
        assertFalse(live(root).exists());
        assertFalse(removed.exists());
    }

    @Test public void internalDirectoriesAreNeverPackageNames() {
        assertTrue(PackageInstallTransaction.isPackageDirectory(PKG));
        assertFalse(PackageInstallTransaction.isPackageDirectory(".install-stage-" + PKG));
        assertFalse(PackageInstallTransaction.isPackageDirectory(".install-backup-" + PKG));
        assertFalse(PackageInstallTransaction.isPackageDirectory(".uninstall-" + PKG));
        assertFalse(PackageInstallTransaction.isPackageDirectory("../" + PKG));
    }
}

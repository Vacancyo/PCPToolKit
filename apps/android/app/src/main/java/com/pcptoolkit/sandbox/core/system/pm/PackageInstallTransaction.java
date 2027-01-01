package com.pcptoolkit.sandbox.core.system.pm;

import java.io.File;
import java.io.IOException;

import com.pcptoolkit.sandbox.utils.FileUtils;

/**
 * Same-filesystem directory swap. The live directory contains both code and package.conf.
 * A live directory wins over a backup after restart; if live is absent, restore the backup.
 * Staging is never interpreted as an installed package.
 */
final class PackageInstallTransaction implements AutoCloseable {
    private static final String STAGE = ".install-stage-";
    private static final String BACKUP = ".install-backup-";
    private static final String REMOVED = ".uninstall-";

    private final File live;
    private final File stage;
    private final File backup;
    private final boolean originalPresent;
    private boolean swapped;
    private boolean committed;

    PackageInstallTransaction(File root, String packageName) throws IOException {
        validateName(packageName);
        live = new File(root, packageName);
        stage = new File(root, STAGE + packageName);
        backup = new File(root, BACKUP + packageName);
        recover(live, stage, backup);
        remove(new File(root, REMOVED + packageName));
        originalPresent = live.exists();
        ensureDirectory(stage);
    }

    File stageDirectory() {
        return stage;
    }

    void swap() throws IOException {
        if (swapped || committed) throw new IllegalStateException("Already swapped");
        if (live.exists()) rename(live, backup);
        try {
            rename(stage, live);
            swapped = true;
        } catch (IOException failure) {
            try {
                if (backup.exists()) rename(backup, live);
            } catch (IOException restoreFailure) {
                failure.addSuppressed(restoreFailure);
            }
            throw failure;
        }
    }

    void commit() {
        if (!swapped) throw new IllegalStateException("Not swapped");
        committed = true;
    }

    @Override
    public void close() throws IOException {
        if (committed) {
            // A failed cleanup cannot invalidate a committed installation.
            remove(backup);
            return;
        }
        if (swapped) {
            // Move the new version out of the way before restoring the old one.
            rename(live, stage);
            swapped = false;
        }
        recover(live, stage, backup);
    }

    boolean originalIsLive() {
        return !swapped && !backup.exists() && live.exists() == originalPresent;
    }

    static boolean isPackageDirectory(String name) {
        return name != null && name.matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)*");
    }

    static void recoverAll(File root) throws IOException {
        ensureDirectory(root);
        File[] dirs = root.listFiles();
        if (dirs == null) throw new IOException("Cannot list " + root);
        // Recover each package independently; artifacts are excluded from normal package scanning.
        IOException failure = null;
        for (File dir : dirs) {
            String name = dir.getName();
            String prefix = name.startsWith(BACKUP) ? BACKUP : name.startsWith(STAGE) ? STAGE
                    : name.startsWith(REMOVED) ? REMOVED : null;
            if (prefix == null) continue;
            String pkg = name.substring(prefix.length());
            if (!isPackageDirectory(pkg)) continue;
            try {
                recoverPackage(root, pkg);
            } catch (IOException e) {
                if (failure == null) failure = e;
                else failure.addSuppressed(e);
            }
        }
        if (failure != null) throw failure;
    }

    static void recoverPackage(File root, String pkg) throws IOException {
        validateName(pkg);
        recover(new File(root, pkg), new File(root, STAGE + pkg), new File(root, BACKUP + pkg));
        remove(new File(root, REMOVED + pkg));
    }

    // Move code and metadata out together; cleanup after the registry commit.
    static File moveToRemoved(File root, String pkg) throws IOException {
        validateName(pkg);
        File live = new File(root, pkg);
        File removed = new File(root, REMOVED + pkg);
        if (live.exists()) rename(live, removed);
        return removed;
    }

    private static void validateName(String pkg) throws IOException {
        if (!isPackageDirectory(pkg)) throw new IOException("Invalid package directory");
    }

    private static void recover(File live, File stage, File backup) throws IOException {
        if (backup.exists()) {
            if (live.exists()) remove(backup);
            else rename(backup, live);
        }
        remove(stage);
    }

    static void ensureDirectory(File file) throws IOException {
        if (!file.isDirectory() && !file.mkdirs() && !file.isDirectory()) {
            throw new IOException("Cannot create directory " + file);
        }
    }

    static void remove(File file) throws IOException {
        FileUtils.deleteDir(file);
        if (file.exists()) throw new IOException("Cannot remove " + file);
    }

    private static void rename(File from, File to) throws IOException {
        if (to.exists() || !from.renameTo(to)) {
            throw new IOException("Cannot rename " + from + " to " + to);
        }
    }
}

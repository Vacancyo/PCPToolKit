package com.pcptoolkit.sandbox.media;

import java.io.File;
import java.io.IOException;

/** Scope media file operations to the two designated gallery roots. */
final class SandboxMediaPaths {
    private SandboxMediaPaths() {}

    static boolean isInside(File external, String relativeRoot, File file, boolean allowRoot) {
        try {
            File declaredRoot = new File(external, relativeRoot).getAbsoluteFile();
            File canonicalRoot = new File(external.getCanonicalFile(), relativeRoot).getAbsoluteFile();
            // Do not accept a gallery root that is itself redirected to another directory.
            if (!canonicalRoot.equals(declaredRoot.getCanonicalFile())) return false;
            String path = file.getAbsolutePath();
            if (!within(declaredRoot.getPath(), path, allowRoot)) return false;
            String suffix = path.substring(declaredRoot.getPath().length());
            String actual = file.getCanonicalPath();
            // Also reject traversal and aliases within a gallery root, rather than
            // performing file creation/deletion through a caller-supplied alias.
            return within(canonicalRoot.getPath(), actual, allowRoot)
                    && (canonicalRoot.getPath() + suffix).equals(actual);
        } catch (IOException | SecurityException e) {
            return false;
        }
    }

    private static boolean within(String root, String path, boolean allowRoot) {
        return (allowRoot && path.equals(root)) || path.startsWith(root + File.separator);
    }

    // Skip links during walks, including directory cycles and links outside the root.
    static boolean isDirectChild(File parent, File child) {
        try {
            return new File(parent.getCanonicalFile(), child.getName()).equals(child.getCanonicalFile());
        } catch (IOException | SecurityException e) {
            return false;
        }
    }
}

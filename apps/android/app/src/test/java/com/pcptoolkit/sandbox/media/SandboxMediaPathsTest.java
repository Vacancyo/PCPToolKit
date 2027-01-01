package com.pcptoolkit.sandbox.media;

import java.io.File;
import java.io.IOException;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class SandboxMediaPathsTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();
    private static final String IMAGES = "DCIM/SandboxGallery/";

    @Test public void acceptsGalleryRootAndNestedMediaOnlyWithAppropriateMode() throws IOException {
        File external = folder.newFolder("external");
        File root = new File(external, IMAGES);
        File image = new File(root, "screenshots/picture.png");
        assertTrue(SandboxMediaPaths.isInside(external, IMAGES, root, true));
        assertFalse(SandboxMediaPaths.isInside(external, IMAGES, root, false));
        assertTrue(SandboxMediaPaths.isInside(external, IMAGES, image, false));
    }

    @Test public void rejectsSiblingGameDataAndLookalikeRoot() throws IOException {
        File external = folder.newFolder("external");
        assertFalse(SandboxMediaPaths.isInside(external, IMAGES,
                new File(external, "Android/data/game/save.dat"), false));
        assertFalse(SandboxMediaPaths.isInside(external, IMAGES,
                new File(external, "DCIM/SandboxGalleryOther/image.png"), false));
        assertFalse(SandboxMediaPaths.isInside(external, IMAGES,
                new File(external, "Movies/SandboxGallery/video.mp4"), false));
    }

    @Test public void rejectsTraversalEvenIfItReturnsToGallery() throws IOException {
        File external = folder.newFolder("external");
        File root = new File(external, IMAGES);
        assertTrue(root.mkdirs());
        assertFalse(SandboxMediaPaths.isInside(external, IMAGES,
                new File(root, "../../Android/data/game/save.dat"), false));
        assertFalse(SandboxMediaPaths.isInside(external, IMAGES,
                new File(root, "../SandboxGallery/picture.png"), false));
        assertFalse(SandboxMediaPaths.isInside(external, IMAGES,
                new File(root, "."), true));
    }

    @Test public void walkerAllowsOrdinaryChildrenButNotOtherDirectories() throws IOException {
        File parent = folder.newFolder("parent");
        File child = new File(parent, "child.png");
        assertTrue(child.createNewFile());
        assertTrue(SandboxMediaPaths.isDirectChild(parent, child));
        File other = folder.newFolder("other");
        assertFalse(SandboxMediaPaths.isDirectChild(parent, new File(other, "child.png")));
    }
}

package com.pcptoolkit.sandbox.media;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.provider.MediaStore;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class SandboxMediaProviderTest {
    @Test public void writesQueriesUpdatesOpensAndDeletesAnIsolatedImage() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        ContentResolver resolver = context.getContentResolver();
        // Do not touch user 0 or any existing sandbox directory.
        int userId = Integer.MAX_VALUE;
        while (SandboxEnvironment.getExternalUserDir(userId).exists()) {
            userId--;
        }
        File external = SandboxEnvironment.getExternalUserDir(userId);
        Uri collection = Uri.parse("content://" + context.getPackageName()
                + ".sandbox.MediaProvider/external/images/media")
                .buildUpon().appendQueryParameter("sandbox_user_id", String.valueOf(userId)).build();
        String name = "pcp-test-" + UUID.randomUUID() + ".png";
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "image/png");

        Uri item = null;
        try {
            item = resolver.insert(collection, values);
            assertNotNull(item);

            byte[] expected;
            Bitmap image = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            try (ByteArrayOutputStream encoded = new ByteArrayOutputStream()) {
                assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, encoded));
                expected = encoded.toByteArray();
            } finally {
                image.recycle();
            }
            try (OutputStream output = resolver.openOutputStream(item)) {
                assertNotNull(output);
                output.write(expected);
            }

            String path;
            try (Cursor cursor = resolver.query(item, new String[]{
                    MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATA
            }, null, null, null)) {
                assertNotNull(cursor);
                assertTrue(cursor.moveToFirst());
                assertEquals(name, cursor.getString(0));
                path = cursor.getString(1);
                assertTrue(SandboxMediaPaths.isInside(external, "DCIM/SandboxGallery/", new File(path), false));
            }

            ContentValues invalid = new ContentValues();
            invalid.put(MediaStore.MediaColumns.DATA, new File(external, "Android/data/fixture/save.dat").getPath());
            assertEquals(0, resolver.update(item, invalid, null, null));

            ContentValues metadata = new ContentValues();
            metadata.put(MediaStore.MediaColumns.TITLE, "fixture");
            assertEquals(1, resolver.update(item, metadata, null, null));
            try (Cursor cursor = resolver.query(item, new String[]{
                    MediaStore.MediaColumns.TITLE, MediaStore.MediaColumns.DATA
            }, null, null, null)) {
                assertNotNull(cursor);
                assertTrue(cursor.moveToFirst());
                assertEquals("fixture", cursor.getString(0));
                assertEquals(path, cursor.getString(1));
            }

            try (InputStream input = resolver.openInputStream(item);
                 ByteArrayOutputStream actual = new ByteArrayOutputStream()) {
                assertNotNull(input);
                byte[] buffer = new byte[4096];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    actual.write(buffer, 0, count);
                }
                assertArrayEquals(expected, actual.toByteArray());
            }

            assertEquals(1, resolver.delete(item, null, null));
            assertFalse(new File(path).exists());
            item = null;
        } finally {
            if (item != null) resolver.delete(item, null, null);
            // Only remove empty test directories; never recursively delete user data.
            new File(external, "DCIM/SandboxGallery").delete();
            new File(external, "Movies/SandboxGallery").delete();
            new File(external, "DCIM").delete();
            new File(external, "Movies").delete();
            external.delete();
        }
    }
}

package com.pcptoolkit.sandbox.utils;

import android.os.Parcel;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

public class FileUtils {

    private static final int IO_BUFFER_SIZE = 8192;

    public static boolean renameTo(File origFile, File newFile) {
        return origFile != null && newFile != null && origFile.renameTo(newFile);
    }

    public static boolean isSymlink(File file) throws IOException {
        if (file == null)
            throw new NullPointerException("File must not be null");
        File canon;
        if (file.getParent() == null) {
            canon = file;
        } else {
            File canonDir = file.getParentFile().getCanonicalFile();
            canon = new File(canonDir, file.getName());
        }
        return !canon.getCanonicalFile().equals(canon.getAbsoluteFile());
    }


    public static void writeParcelToOutput(Parcel p, FileOutputStream fos) throws IOException {
        fos.write(p.marshall());
    }

    public static byte[] toByteArray(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            return toByteArray(in);
        }
    }

    public static byte[] toByteArray(InputStream inStream) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        pump(inStream, out);
        return out.toByteArray();
    }

    public static int deleteDir(File dir) {
        if (dir == null || !dir.exists()) {
            return 0;
        }

        int deleted = 0;
        if (dir.isDirectory() && !isDirectorySymlinkQuietly(dir)) {
            File[] files = dir.listFiles();
            if (files != null) {
                for (File child : files) {
                    deleted += deleteDir(child);
                }
            }
        }

        if (dir.delete()) {
            deleted++;
        }
        return deleted;
    }

    public static int deleteDir(String dir) {
        return deleteDir(new File(dir));
    }

    public static void writeToFile(InputStream dataIns, File target) throws IOException {
        try (BufferedOutputStream output = new BufferedOutputStream(new FileOutputStream(target))) {
            pump(dataIns, output);
        }
    }

    public static void writeToFile(byte[] data, File target) throws IOException {
        if (data == null) throw new NullPointerException("data");
        try (FileOutputStream out = new FileOutputStream(target)) {
            out.write(data);
        }
    }

    public static void copyFile(InputStream inputStream, File target) {
        if (inputStream == null || target == null) {
            return;
        }
        try (OutputStream output = new FileOutputStream(target)) {
            pump(inputStream, output);
            output.flush();
        } catch (Throwable ignored) {
        } finally {
            closeQuietly(inputStream);
        }
    }

    public static void copyFile(File source, File target) throws IOException {
        if (source == null || target == null) {
            return;
        }
        try (FileInputStream in = new FileInputStream(source);
             FileOutputStream out = new FileOutputStream(target);
             FileChannel src = in.getChannel();
             FileChannel dst = out.getChannel()) {
            long size = src.size();
            long pos = 0L;
            while (pos < size) {
                long copied = src.transferTo(pos, size - pos, dst);
                if (copied <= 0) {
                    // Some filesystems cannot transferTo; finish with bounded buffered I/O.
                    src.position(pos);
                    ByteBuffer buffer = ByteBuffer.allocate(IO_BUFFER_SIZE);
                    while (pos < size) {
                        buffer.clear();
                        buffer.limit((int) Math.min(buffer.capacity(), size - pos));
                        int read = src.read(buffer);
                        if (read <= 0) throw new IOException("Incomplete file read: " + source);
                        buffer.flip();
                        while (buffer.hasRemaining()) {
                            if (dst.write(buffer) <= 0) {
                                throw new IOException("Incomplete file write: " + target);
                            }
                        }
                        pos += read;
                    }
                    break;
                }
                pos += copied;
            }
        }
    }

    public static void closeQuietly(Closeable closeable) {
        if (closeable != null) {
            try {
                closeable.close();
            } catch (Exception ignored) {
            }
        }
    }


    private static void pump(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[IO_BUFFER_SIZE];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
    }

    private static boolean isDirectorySymlinkQuietly(File dir) {
        try {
            return isSymlink(dir);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void mkdirs(File path) {
        if (path != null && !path.exists()) {
            path.mkdirs();
        }
    }

    public static void mkdirs(String path) {
        mkdirs(new File(path));
    }

    public static boolean isExist(String path) {
        return new File(path).exists();
    }

}

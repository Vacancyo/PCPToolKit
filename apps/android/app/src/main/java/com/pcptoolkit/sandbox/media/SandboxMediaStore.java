package com.pcptoolkit.sandbox.media;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.database.SQLException;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.pcptoolkit.sandbox.core.env.SandboxEnvironment;
import com.pcptoolkit.sandbox.utils.FileUtils;
import com.pcptoolkit.sandbox.utils.Slog;

public final class SandboxMediaStore {
    private static final String TAG = "SandboxMediaStore";
    private static final String DATABASE_NAME = "media-index.db";
    private static final int DATABASE_VERSION = 1;

    private static final Object DB_LOCK = new Object();
    private static SQLiteDatabase sDatabase;

    private SandboxMediaStore() {
    }

    public static File getImagesRoot(int userId) {
        return new File(SandboxEnvironment.getExternalUserDir(userId), SandboxMediaContract.ROOT_IMAGES);
    }

    public static File getVideosRoot(int userId) {
        return new File(SandboxEnvironment.getExternalUserDir(userId), SandboxMediaContract.ROOT_VIDEOS);
    }

    public static List<SandboxMediaEntry> listMediaEntries(int userId) {
        ensureFresh(userId, MediaStore.Files.FileColumns.MEDIA_TYPE_NONE);
        synchronized (DB_LOCK) {
            return queryEntriesLocked(getDatabaseLocked(),
                    SandboxMediaContract.COL_USER_ID + "=?",
                    new String[]{String.valueOf(userId)},
                    SandboxMediaContract.COL_DATE_MODIFIED + " DESC, " + SandboxMediaContract.COL_ID + " DESC");
        }
    }

    public static SandboxMediaEntry getEntry(int userId, long id) {
        ensureFresh(userId, MediaStore.Files.FileColumns.MEDIA_TYPE_NONE);
        synchronized (DB_LOCK) {
            List<SandboxMediaEntry> entries = queryEntriesLocked(
                    getDatabaseLocked(),
                    SandboxMediaContract.COL_USER_ID + "=? AND " + SandboxMediaContract.COL_ID + "=?",
                    new String[]{String.valueOf(userId), String.valueOf(id)},
                    null
            );
            return entries.isEmpty() ? null : entries.get(0);
        }
    }

    public static SandboxMediaEntry importMedia(Context context, int userId, Uri sourceUri, String mimeHint) throws IOException {
        if (sourceUri == null) {
            throw new IOException("Missing source URI");
        }
        ensureRoots(userId);
        String resolvedMime = context.getContentResolver().getType(sourceUri);
        if (TextUtils.isEmpty(resolvedMime)) {
            resolvedMime = mimeHint;
        }
        String displayName = queryDisplayName(context, sourceUri);
        if (TextUtils.isEmpty(displayName)) {
            displayName = "shared_" + System.currentTimeMillis();
        }
        if (TextUtils.isEmpty(resolvedMime)) {
            resolvedMime = guessMimeFromName(displayName);
        }
        int mediaType = SandboxMediaContract.mediaTypeForMime(resolvedMime);
        if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_NONE) {
            throw new IOException("Only images and videos are supported");
        }

        File targetDir = mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                ? getVideosRoot(userId)
                : getImagesRoot(userId);
        if (!targetDir.exists()) {
            FileUtils.mkdirs(targetDir);
        }

        String safeName = buildSafeDisplayName(displayName, resolvedMime, mediaType);
        File target = uniqueFile(targetDir, safeName);
        InputStream inputStream = context.getContentResolver().openInputStream(sourceUri);
        if (inputStream == null) {
            throw new IOException("Unable to open source URI");
        }
        FileUtils.copyFile(inputStream, target);
        SandboxMediaEntry entry = upsertFile(userId, target, mediaType, resolvedMime);
        refreshStoredState(userId, entry.getMediaType());
        return entry;
    }

    public static void rescanUser(int userId) {
        ensureRoots(userId);
        synchronized (DB_LOCK) {
            SQLiteDatabase database = getDatabaseLocked();
            scanRootLocked(database, userId, MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE, getImagesRoot(userId));
            scanRootLocked(database, userId, MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO, getVideosRoot(userId));
        }
    }

    public static Cursor query(int userId, Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        int mediaType = resolveMediaType(uri);
        ensureFresh(userId, mediaType);
        synchronized (DB_LOCK) {
            SQLiteDatabase database = getDatabaseLocked();
            String finalSelection = buildSelection(uri, userId, mediaType, selection);
            String[] finalSelectionArgs = buildSelectionArgs(uri, userId, selectionArgs);
            String orderBy = TextUtils.isEmpty(sortOrder)
                    ? SandboxMediaContract.COL_DATE_MODIFIED + " DESC, " + SandboxMediaContract.COL_ID + " DESC"
                    : sortOrder;
            try {
                return database.query(
                        SandboxMediaContract.TABLE_MEDIA,
                        normalizeProjection(projection),
                        finalSelection,
                        finalSelectionArgs,
                        null,
                        null,
                        orderBy
                );
            } catch (Throwable firstError) {
                Slog.w(TAG, "Media query fallback for projection/selection: " + firstError.getMessage());
                try {
                    List<SandboxMediaEntry> entries = queryEntriesLocked(database, finalSelection, finalSelectionArgs, null);
                    return buildCompatCursor(projection, entries);
                } catch (Throwable secondError) {
                    Slog.w(TAG, "Media query broad fallback: " + secondError.getMessage());
                    String broadSelection = buildSelection(uri, userId, mediaType, null);
                    List<SandboxMediaEntry> entries = queryEntriesLocked(database, broadSelection, null, null);
                    return buildCompatCursor(projection, entries);
                }
            }
        }
    }

    private static String[] normalizeProjection(String[] projection) {
        if (projection == null || projection.length == 0) {
            return null;
        }
        ArrayList<String> supported = new ArrayList<>();
        for (String column : projection) {
            if (isStoredColumn(column)) {
                supported.add(column);
            }
        }
        if (supported.size() == projection.length) {
            return projection;
        }
        return null;
    }

    private static boolean isStoredColumn(String column) {
        if (TextUtils.isEmpty(column)) {
            return false;
        }
        return SandboxMediaContract.COL_ID.equals(column)
                || SandboxMediaContract.COL_USER_ID.equals(column)
                || SandboxMediaContract.COL_MEDIA_TYPE.equals(column)
                || SandboxMediaContract.COL_DISPLAY_NAME.equals(column)
                || SandboxMediaContract.COL_TITLE.equals(column)
                || SandboxMediaContract.COL_MIME_TYPE.equals(column)
                || SandboxMediaContract.COL_SIZE.equals(column)
                || SandboxMediaContract.COL_DATE_ADDED.equals(column)
                || SandboxMediaContract.COL_DATE_MODIFIED.equals(column)
                || SandboxMediaContract.COL_DATE_TAKEN.equals(column)
                || SandboxMediaContract.COL_RELATIVE_PATH.equals(column)
                || SandboxMediaContract.COL_BUCKET_DISPLAY_NAME.equals(column)
                || SandboxMediaContract.COL_BUCKET_ID.equals(column)
                || SandboxMediaContract.COL_WIDTH.equals(column)
                || SandboxMediaContract.COL_HEIGHT.equals(column)
                || SandboxMediaContract.COL_DURATION.equals(column)
                || SandboxMediaContract.COL_IS_PENDING.equals(column)
                || SandboxMediaContract.COL_DATA.equals(column)
                || SandboxMediaContract.COL_CANONICAL_PATH.equals(column)
                || SandboxMediaContract.COL_ROOT_PATH.equals(column);
    }

    private static Cursor buildCompatCursor(String[] projection, List<SandboxMediaEntry> entries) {
        String[] columns = projection != null && projection.length > 0 ? projection : defaultProjection();
        MatrixCursor cursor = new MatrixCursor(columns);
        if (entries == null) {
            return cursor;
        }
        for (SandboxMediaEntry entry : entries) {
            Object[] row = new Object[columns.length];
            for (int i = 0; i < columns.length; i++) {
                row[i] = valueForColumn(entry, columns[i]);
            }
            cursor.addRow(row);
        }
        return cursor;
    }

    private static String[] defaultProjection() {
        return new String[]{
                SandboxMediaContract.COL_ID,
                SandboxMediaContract.COL_MEDIA_TYPE,
                SandboxMediaContract.COL_DISPLAY_NAME,
                SandboxMediaContract.COL_MIME_TYPE,
                SandboxMediaContract.COL_SIZE,
                SandboxMediaContract.COL_DATE_MODIFIED,
                SandboxMediaContract.COL_DATA
        };
    }

    private static Object valueForColumn(SandboxMediaEntry entry, String column) {
        if (entry == null || column == null) return null;
        switch (column) {
            case SandboxMediaContract.COL_ID:
                return entry.getId();
            case SandboxMediaContract.COL_USER_ID:
                return entry.getUserId();
            case SandboxMediaContract.COL_MEDIA_TYPE:
                return entry.getMediaType();
            case SandboxMediaContract.COL_DISPLAY_NAME:
                return entry.getDisplayName();
            case SandboxMediaContract.COL_TITLE:
                return entry.getTitle();
            case SandboxMediaContract.COL_MIME_TYPE:
                return entry.getMimeType();
            case SandboxMediaContract.COL_SIZE:
                return entry.getSize();
            case SandboxMediaContract.COL_DATE_ADDED:
                return entry.getDateAdded();
            case SandboxMediaContract.COL_DATE_MODIFIED:
                return entry.getDateModified();
            case SandboxMediaContract.COL_DATE_TAKEN:
                return entry.getDateTaken();
            case SandboxMediaContract.COL_RELATIVE_PATH:
                return entry.getRelativePath();
            case SandboxMediaContract.COL_BUCKET_DISPLAY_NAME:
                return entry.getBucketDisplayName();
            case SandboxMediaContract.COL_BUCKET_ID:
                return entry.getBucketId();
            case SandboxMediaContract.COL_WIDTH:
                return entry.getWidth();
            case SandboxMediaContract.COL_HEIGHT:
                return entry.getHeight();
            case SandboxMediaContract.COL_DURATION:
                return entry.getDuration();
            case SandboxMediaContract.COL_IS_PENDING:
                return entry.getIsPending();
            case SandboxMediaContract.COL_DATA:
                return entry.getFilePath();
            case SandboxMediaContract.COL_CANONICAL_PATH:
                return entry.getCanonicalPath();
            case SandboxMediaContract.COL_ROOT_PATH:
                return entry.getRootPath();
            case "orientation":
            case "is_favorite":
            case "is_trashed":
                return 0;
            case "volume_name":
                return SandboxMediaContract.EXTERNAL_VOLUME;
            case "owner_package_name":
                return "";
            default:
                return null;
        }
    }

    public static Uri insert(int userId, Uri uri, ContentValues values) throws IOException {
        int mediaType = resolveMediaType(uri);
        if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_NONE) {
            mediaType = values.getAsInteger(SandboxMediaContract.COL_MEDIA_TYPE) != null
                    ? values.getAsInteger(SandboxMediaContract.COL_MEDIA_TYPE)
                    : SandboxMediaContract.mediaTypeForMime(values.getAsString(SandboxMediaContract.COL_MIME_TYPE));
        }
        if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_NONE) {
            throw new IOException("Unsupported media type");
        }
        ensureRoots(userId);

        String displayName = values.getAsString(SandboxMediaContract.COL_DISPLAY_NAME);
        if (TextUtils.isEmpty(displayName)) {
            displayName = "media_" + System.currentTimeMillis();
        }
        String mimeType = values.getAsString(SandboxMediaContract.COL_MIME_TYPE);
        if (TextUtils.isEmpty(mimeType)) {
            mimeType = guessMimeFromName(displayName);
        }
        String safeName = buildSafeDisplayName(displayName, mimeType, mediaType);
        String relativePath = normalizeRelativePath(values.getAsString(SandboxMediaContract.COL_RELATIVE_PATH), mediaType);
        File targetDir = resolveTargetDir(userId, relativePath, mediaType);
        FileUtils.mkdirs(targetDir);
        File targetFile = uniqueFile(targetDir, safeName);
        if (!targetFile.exists() && !targetFile.createNewFile()) {
            throw new IOException("Failed to create media file");
        }

        long nowSeconds = System.currentTimeMillis() / 1000L;
        ContentValues rowValues = new ContentValues();
        rowValues.put(SandboxMediaContract.COL_USER_ID, userId);
        rowValues.put(SandboxMediaContract.COL_MEDIA_TYPE, mediaType);
        rowValues.put(SandboxMediaContract.COL_DISPLAY_NAME, targetFile.getName());
        rowValues.put(SandboxMediaContract.COL_TITLE, titleFromDisplayName(targetFile.getName()));
        rowValues.put(SandboxMediaContract.COL_MIME_TYPE, mimeType);
        rowValues.put(SandboxMediaContract.COL_SIZE, targetFile.length());
        rowValues.put(SandboxMediaContract.COL_DATE_ADDED, values.getAsLong(SandboxMediaContract.COL_DATE_ADDED) != null
                ? values.getAsLong(SandboxMediaContract.COL_DATE_ADDED)
                : nowSeconds);
        rowValues.put(SandboxMediaContract.COL_DATE_MODIFIED, values.getAsLong(SandboxMediaContract.COL_DATE_MODIFIED) != null
                ? values.getAsLong(SandboxMediaContract.COL_DATE_MODIFIED)
                : nowSeconds);
        rowValues.put(SandboxMediaContract.COL_DATE_TAKEN, values.getAsLong(SandboxMediaContract.COL_DATE_TAKEN) != null
                ? values.getAsLong(SandboxMediaContract.COL_DATE_TAKEN)
                : targetFile.lastModified());
        rowValues.put(SandboxMediaContract.COL_RELATIVE_PATH, relativePath);
        rowValues.put(SandboxMediaContract.COL_BUCKET_DISPLAY_NAME, bucketDisplayName(relativePath));
        rowValues.put(SandboxMediaContract.COL_BUCKET_ID, bucketId(relativePath));
        rowValues.put(SandboxMediaContract.COL_WIDTH, values.getAsInteger(SandboxMediaContract.COL_WIDTH) != null
                ? values.getAsInteger(SandboxMediaContract.COL_WIDTH)
                : 0);
        rowValues.put(SandboxMediaContract.COL_HEIGHT, values.getAsInteger(SandboxMediaContract.COL_HEIGHT) != null
                ? values.getAsInteger(SandboxMediaContract.COL_HEIGHT)
                : 0);
        rowValues.put(SandboxMediaContract.COL_DURATION, values.getAsLong(SandboxMediaContract.COL_DURATION) != null
                ? values.getAsLong(SandboxMediaContract.COL_DURATION)
                : 0L);
        rowValues.put(SandboxMediaContract.COL_IS_PENDING, values.getAsInteger(SandboxMediaContract.COL_IS_PENDING) != null
                ? values.getAsInteger(SandboxMediaContract.COL_IS_PENDING)
                : 0);
        rowValues.put(SandboxMediaContract.COL_DATA, targetFile.getAbsolutePath());
        rowValues.put(SandboxMediaContract.COL_CANONICAL_PATH, canonicalPath(targetFile));
        rowValues.put(SandboxMediaContract.COL_ROOT_PATH, mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                ? getVideosRoot(userId).getAbsolutePath()
                : getImagesRoot(userId).getAbsolutePath());

        synchronized (DB_LOCK) {
            SQLiteDatabase database = getDatabaseLocked();
            long rowId = database.insertOrThrow(SandboxMediaContract.TABLE_MEDIA, null, rowValues);
            refreshStoredState(userId, mediaType);
            return SandboxMediaContract.buildPrivateItemUri(mediaType, rowId, userId);
        }
    }

    public static int update(int userId, Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        int mediaType = resolveMediaType(uri);
        synchronized (DB_LOCK) {
            SQLiteDatabase database = getDatabaseLocked();
            String finalSelection = buildSelection(uri, userId, mediaType, selection);
            String[] finalSelectionArgs = buildSelectionArgs(uri, userId, selectionArgs);
            int updated = database.update(SandboxMediaContract.TABLE_MEDIA, values, finalSelection, finalSelectionArgs);
            if (updated > 0) {
                refreshStoredState(userId, mediaType);
            }
            return updated;
        }
    }

    public static int delete(int userId, Uri uri, String selection, String[] selectionArgs) {
        int mediaType = resolveMediaType(uri);
        synchronized (DB_LOCK) {
            SQLiteDatabase database = getDatabaseLocked();
            String finalSelection = buildSelection(uri, userId, mediaType, selection);
            String[] finalSelectionArgs = buildSelectionArgs(uri, userId, selectionArgs);
            List<SandboxMediaEntry> entries = queryEntriesLocked(database, finalSelection, finalSelectionArgs, null);
            for (SandboxMediaEntry entry : entries) {
                FileUtils.deleteDir(entry.getFilePath());
            }
            int deleted = database.delete(SandboxMediaContract.TABLE_MEDIA, finalSelection, finalSelectionArgs);
            if (deleted > 0) {
                refreshStoredState(userId, mediaType);
            }
            return deleted;
        }
    }

    public static ParcelFileDescriptor openFile(int userId, Uri uri, String mode) throws IOException {
        SandboxMediaEntry entry = getEntry(userId, SandboxMediaContract.getIdFromUri(uri));
        if (entry == null) {
            throw new IOException("Media entry not found");
        }
        File file = new File(entry.getFilePath());
        if (!file.exists()) {
            throw new IOException("Media file is missing");
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode));
    }

    public static String getType(int userId, Uri uri) {
        SandboxMediaEntry entry = getEntry(userId, SandboxMediaContract.getIdFromUri(uri));
        if (entry == null) {
            int mediaType = resolveMediaType(uri);
            if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE) {
                return "vnd.android.cursor.dir/image";
            }
            if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO) {
                return "vnd.android.cursor.dir/video";
            }
            return "vnd.android.cursor.dir/file";
        }
        return entry.getMimeType();
    }

    private static void ensureFresh(int userId, int mediaType) {
        synchronized (DB_LOCK) {
            SQLiteDatabase database = getDatabaseLocked();
            if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE || mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_NONE) {
                maybeRescanRootLocked(database, userId, MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE, getImagesRoot(userId));
            }
            if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO || mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_NONE) {
                maybeRescanRootLocked(database, userId, MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO, getVideosRoot(userId));
            }
        }
    }

    private static void maybeRescanRootLocked(SQLiteDatabase database, int userId, int mediaType, File root) {
        ensureRootExists(root);
        RootState currentState = RootState.compute(root);
        RootState storedState = loadStoredStateLocked(database, userId, root.getAbsolutePath());
        if (!currentState.sameAs(storedState)) {
            scanRootLocked(database, userId, mediaType, root);
        }
    }

    private static void scanRootLocked(SQLiteDatabase database, int userId, int mediaType, File root) {
        ensureRootExists(root);
        List<File> files = collectMediaFiles(root, mediaType);
        Set<String> seenCanonicalPaths = new HashSet<>();
        database.beginTransaction();
        try {
            for (File file : files) {
                SandboxMediaEntry entry = upsertFileLocked(database, userId, file, mediaType, null);
                seenCanonicalPaths.add(entry.getCanonicalPath());
            }
            cleanupMissingRowsLocked(database, userId, root.getAbsolutePath(), seenCanonicalPaths);
            saveRootStateLocked(database, userId, root.getAbsolutePath(), RootState.compute(root));
            database.setTransactionSuccessful();
        } finally {
            database.endTransaction();
        }
    }

    private static void cleanupMissingRowsLocked(SQLiteDatabase database, int userId, String rootPath, Set<String> seenCanonicalPaths) {
        try (Cursor cursor = database.query(
                SandboxMediaContract.TABLE_MEDIA,
                new String[]{SandboxMediaContract.COL_ID, SandboxMediaContract.COL_CANONICAL_PATH},
                SandboxMediaContract.COL_USER_ID + "=? AND " + SandboxMediaContract.COL_ROOT_PATH + "=?",
                new String[]{String.valueOf(userId), rootPath},
                null,
                null,
                null
        )) {
            while (cursor.moveToNext()) {
                long rowId = cursor.getLong(0);
                String canonicalPath = cursor.getString(1);
                if (!seenCanonicalPaths.contains(canonicalPath)) {
                    database.delete(
                            SandboxMediaContract.TABLE_MEDIA,
                            SandboxMediaContract.COL_ID + "=?",
                            new String[]{String.valueOf(rowId)}
                    );
                }
            }
        }
    }

    private static SandboxMediaEntry upsertFile(int userId, File file, int mediaType, String forcedMimeType) {
        synchronized (DB_LOCK) {
            return upsertFileLocked(getDatabaseLocked(), userId, file, mediaType, forcedMimeType);
        }
    }

    private static SandboxMediaEntry upsertFileLocked(SQLiteDatabase database, int userId, File file, int mediaType, String forcedMimeType) {
        ensureRootExists(file.getParentFile());
        String canonicalPath = canonicalPath(file);
        String relativePath = buildRelativePath(userId, file, mediaType);
        MediaMetadata metadata = readMetadata(file, mediaType, forcedMimeType);
        long nowSeconds = Math.max(1L, file.lastModified() / 1000L);

        ContentValues values = new ContentValues();
        values.put(SandboxMediaContract.COL_USER_ID, userId);
        values.put(SandboxMediaContract.COL_MEDIA_TYPE, mediaType);
        values.put(SandboxMediaContract.COL_DISPLAY_NAME, file.getName());
        values.put(SandboxMediaContract.COL_TITLE, titleFromDisplayName(file.getName()));
        values.put(SandboxMediaContract.COL_MIME_TYPE, metadata.mimeType);
        values.put(SandboxMediaContract.COL_SIZE, file.length());
        values.put(SandboxMediaContract.COL_DATE_ADDED, nowSeconds);
        values.put(SandboxMediaContract.COL_DATE_MODIFIED, nowSeconds);
        values.put(SandboxMediaContract.COL_DATE_TAKEN, file.lastModified());
        values.put(SandboxMediaContract.COL_RELATIVE_PATH, relativePath);
        values.put(SandboxMediaContract.COL_BUCKET_DISPLAY_NAME, bucketDisplayName(relativePath));
        values.put(SandboxMediaContract.COL_BUCKET_ID, bucketId(relativePath));
        values.put(SandboxMediaContract.COL_WIDTH, metadata.width);
        values.put(SandboxMediaContract.COL_HEIGHT, metadata.height);
        values.put(SandboxMediaContract.COL_DURATION, metadata.duration);
        values.put(SandboxMediaContract.COL_IS_PENDING, 0);
        values.put(SandboxMediaContract.COL_DATA, file.getAbsolutePath());
        values.put(SandboxMediaContract.COL_CANONICAL_PATH, canonicalPath);
        values.put(SandboxMediaContract.COL_ROOT_PATH, mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                ? getVideosRoot(userId).getAbsolutePath()
                : getImagesRoot(userId).getAbsolutePath());

        Long existingId = findRowIdByCanonicalPathLocked(database, userId, canonicalPath);
        long rowId;
        if (existingId != null) {
            database.update(
                    SandboxMediaContract.TABLE_MEDIA,
                    values,
                    SandboxMediaContract.COL_ID + "=?",
                    new String[]{String.valueOf(existingId)}
            );
            rowId = existingId;
        } else {
            rowId = database.insertOrThrow(SandboxMediaContract.TABLE_MEDIA, null, values);
        }
        return new SandboxMediaEntry(
                rowId,
                userId,
                mediaType,
                file.getName(),
                titleFromDisplayName(file.getName()),
                metadata.mimeType,
                file.length(),
                nowSeconds,
                nowSeconds,
                file.lastModified(),
                relativePath,
                bucketDisplayName(relativePath),
                bucketId(relativePath),
                metadata.width,
                metadata.height,
                metadata.duration,
                0,
                file.getAbsolutePath(),
                canonicalPath,
                values.getAsString(SandboxMediaContract.COL_ROOT_PATH)
        );
    }

    private static List<SandboxMediaEntry> queryEntriesLocked(SQLiteDatabase database, String selection, String[] selectionArgs, String sortOrder) {
        List<SandboxMediaEntry> entries = new ArrayList<>();
        try (Cursor cursor = database.query(
                SandboxMediaContract.TABLE_MEDIA,
                null,
                selection,
                selectionArgs,
                null,
                null,
                sortOrder
        )) {
            while (cursor.moveToNext()) {
                entries.add(readEntry(cursor));
            }
        }
        return entries;
    }

    private static SandboxMediaEntry readEntry(Cursor cursor) {
        return new SandboxMediaEntry(
                cursor.getLong(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_ID)),
                cursor.getInt(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_USER_ID)),
                cursor.getInt(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_MEDIA_TYPE)),
                cursor.getString(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_DISPLAY_NAME)),
                cursor.getString(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_TITLE)),
                cursor.getString(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_MIME_TYPE)),
                cursor.getLong(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_SIZE)),
                cursor.getLong(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_DATE_ADDED)),
                cursor.getLong(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_DATE_MODIFIED)),
                cursor.getLong(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_DATE_TAKEN)),
                cursor.getString(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_RELATIVE_PATH)),
                cursor.getString(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_BUCKET_DISPLAY_NAME)),
                cursor.getInt(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_BUCKET_ID)),
                cursor.getInt(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_WIDTH)),
                cursor.getInt(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_HEIGHT)),
                cursor.getLong(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_DURATION)),
                cursor.getInt(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_IS_PENDING)),
                cursor.getString(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_DATA)),
                cursor.getString(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_CANONICAL_PATH)),
                cursor.getString(cursor.getColumnIndexOrThrow(SandboxMediaContract.COL_ROOT_PATH))
        );
    }

    private static String buildSelection(Uri uri, int userId, int mediaType, String selection) {
        StringBuilder builder = new StringBuilder();
        builder.append(SandboxMediaContract.COL_USER_ID).append("=").append(userId);
        if (mediaType != MediaStore.Files.FileColumns.MEDIA_TYPE_NONE) {
            builder.append(" AND ").append(SandboxMediaContract.COL_MEDIA_TYPE).append("=").append(mediaType);
        }
        long rowId = SandboxMediaContract.getIdFromUri(uri);
        if (rowId > 0) {
            builder.append(" AND ").append(SandboxMediaContract.COL_ID).append("=").append(rowId);
        }
        if (!TextUtils.isEmpty(selection)) {
            builder.append(" AND (").append(selection).append(")");
        }
        return builder.toString();
    }

    private static String[] buildSelectionArgs(Uri uri, int userId, String[] selectionArgs) {
        return selectionArgs;
    }

    private static int resolveMediaType(Uri uri) {
        if (SandboxMediaContract.isImagesUri(uri)) {
            return MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE;
        }
        if (SandboxMediaContract.isVideosUri(uri)) {
            return MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO;
        }
        return MediaStore.Files.FileColumns.MEDIA_TYPE_NONE;
    }

    private static Long findRowIdByCanonicalPathLocked(SQLiteDatabase database, int userId, String canonicalPath) {
        try (Cursor cursor = database.query(
                SandboxMediaContract.TABLE_MEDIA,
                new String[]{SandboxMediaContract.COL_ID},
                SandboxMediaContract.COL_USER_ID + "=? AND " + SandboxMediaContract.COL_CANONICAL_PATH + "=?",
                new String[]{String.valueOf(userId), canonicalPath},
                null,
                null,
                null
        )) {
            if (cursor.moveToFirst()) {
                return cursor.getLong(0);
            }
        }
        return null;
    }

    private static RootState loadStoredStateLocked(SQLiteDatabase database, int userId, String rootPath) {
        try (Cursor cursor = database.query(
                SandboxMediaContract.TABLE_SCAN_STATE,
                null,
                SandboxMediaContract.STATE_COL_USER_ID + "=? AND " + SandboxMediaContract.STATE_COL_ROOT_PATH + "=?",
                new String[]{String.valueOf(userId), rootPath},
                null,
                null,
                null
        )) {
            if (cursor.moveToFirst()) {
                return new RootState(
                        cursor.getLong(cursor.getColumnIndexOrThrow(SandboxMediaContract.STATE_COL_ROOT_LAST_MODIFIED)),
                        cursor.getInt(cursor.getColumnIndexOrThrow(SandboxMediaContract.STATE_COL_FILE_COUNT)),
                        cursor.getLong(cursor.getColumnIndexOrThrow(SandboxMediaContract.STATE_COL_MAX_MODIFIED))
                );
            }
        }
        return RootState.EMPTY;
    }

    private static void saveRootStateLocked(SQLiteDatabase database, int userId, String rootPath, RootState state) {
        ContentValues values = new ContentValues();
        values.put(SandboxMediaContract.STATE_COL_USER_ID, userId);
        values.put(SandboxMediaContract.STATE_COL_ROOT_PATH, rootPath);
        values.put(SandboxMediaContract.STATE_COL_ROOT_LAST_MODIFIED, state.rootLastModified);
        values.put(SandboxMediaContract.STATE_COL_FILE_COUNT, state.fileCount);
        values.put(SandboxMediaContract.STATE_COL_MAX_MODIFIED, state.maxModified);
        int updated = database.update(
                SandboxMediaContract.TABLE_SCAN_STATE,
                values,
                SandboxMediaContract.STATE_COL_USER_ID + "=? AND " + SandboxMediaContract.STATE_COL_ROOT_PATH + "=?",
                new String[]{String.valueOf(userId), rootPath}
        );
        if (updated == 0) {
            database.insert(SandboxMediaContract.TABLE_SCAN_STATE, null, values);
        }
    }

    private static void refreshStoredState(int userId, int mediaType) {
        synchronized (DB_LOCK) {
            SQLiteDatabase database = getDatabaseLocked();
            if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE || mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_NONE) {
                saveRootStateLocked(database, userId, getImagesRoot(userId).getAbsolutePath(), RootState.compute(getImagesRoot(userId)));
            }
            if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO || mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_NONE) {
                saveRootStateLocked(database, userId, getVideosRoot(userId).getAbsolutePath(), RootState.compute(getVideosRoot(userId)));
            }
        }
    }

    private static SQLiteDatabase getDatabaseLocked() {
        if (sDatabase != null && sDatabase.isOpen()) {
            return sDatabase;
        }
        SandboxEnvironment.load();
        File databaseFile = new File(SandboxEnvironment.getSystemDir(), DATABASE_NAME);
        sDatabase = SQLiteDatabase.openOrCreateDatabase(databaseFile, null);
        ensureSchemaLocked(sDatabase);
        return sDatabase;
    }

    private static void ensureSchemaLocked(SQLiteDatabase database) {
        if (database.getVersion() == DATABASE_VERSION) {
            return;
        }
        database.execSQL(
                "CREATE TABLE IF NOT EXISTS " + SandboxMediaContract.TABLE_MEDIA + " ("
                        + SandboxMediaContract.COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + SandboxMediaContract.COL_USER_ID + " INTEGER NOT NULL, "
                        + SandboxMediaContract.COL_MEDIA_TYPE + " INTEGER NOT NULL, "
                        + SandboxMediaContract.COL_DISPLAY_NAME + " TEXT NOT NULL, "
                        + SandboxMediaContract.COL_TITLE + " TEXT, "
                        + SandboxMediaContract.COL_MIME_TYPE + " TEXT, "
                        + SandboxMediaContract.COL_SIZE + " INTEGER NOT NULL DEFAULT 0, "
                        + SandboxMediaContract.COL_DATE_ADDED + " INTEGER NOT NULL DEFAULT 0, "
                        + SandboxMediaContract.COL_DATE_MODIFIED + " INTEGER NOT NULL DEFAULT 0, "
                        + SandboxMediaContract.COL_DATE_TAKEN + " INTEGER NOT NULL DEFAULT 0, "
                        + SandboxMediaContract.COL_RELATIVE_PATH + " TEXT NOT NULL, "
                        + SandboxMediaContract.COL_BUCKET_DISPLAY_NAME + " TEXT, "
                        + SandboxMediaContract.COL_BUCKET_ID + " INTEGER NOT NULL DEFAULT 0, "
                        + SandboxMediaContract.COL_WIDTH + " INTEGER NOT NULL DEFAULT 0, "
                        + SandboxMediaContract.COL_HEIGHT + " INTEGER NOT NULL DEFAULT 0, "
                        + SandboxMediaContract.COL_DURATION + " INTEGER NOT NULL DEFAULT 0, "
                        + SandboxMediaContract.COL_IS_PENDING + " INTEGER NOT NULL DEFAULT 0, "
                        + SandboxMediaContract.COL_DATA + " TEXT NOT NULL, "
                        + SandboxMediaContract.COL_CANONICAL_PATH + " TEXT NOT NULL, "
                        + SandboxMediaContract.COL_ROOT_PATH + " TEXT NOT NULL"
                        + ")"
        );
        database.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS idx_media_user_path ON "
                        + SandboxMediaContract.TABLE_MEDIA + "("
                        + SandboxMediaContract.COL_USER_ID + ", "
                        + SandboxMediaContract.COL_CANONICAL_PATH + ")"
        );
        database.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_media_user_type ON "
                        + SandboxMediaContract.TABLE_MEDIA + "("
                        + SandboxMediaContract.COL_USER_ID + ", "
                        + SandboxMediaContract.COL_MEDIA_TYPE + ")"
        );
        database.execSQL(
                "CREATE TABLE IF NOT EXISTS " + SandboxMediaContract.TABLE_SCAN_STATE + " ("
                        + SandboxMediaContract.STATE_COL_USER_ID + " INTEGER NOT NULL, "
                        + SandboxMediaContract.STATE_COL_ROOT_PATH + " TEXT NOT NULL, "
                        + SandboxMediaContract.STATE_COL_ROOT_LAST_MODIFIED + " INTEGER NOT NULL DEFAULT 0, "
                        + SandboxMediaContract.STATE_COL_FILE_COUNT + " INTEGER NOT NULL DEFAULT 0, "
                        + SandboxMediaContract.STATE_COL_MAX_MODIFIED + " INTEGER NOT NULL DEFAULT 0, "
                        + "PRIMARY KEY (" + SandboxMediaContract.STATE_COL_USER_ID + ", " + SandboxMediaContract.STATE_COL_ROOT_PATH + ")"
                        + ")"
        );
        database.setVersion(DATABASE_VERSION);
    }

    private static void ensureRoots(int userId) {
        ensureRootExists(getImagesRoot(userId));
        ensureRootExists(getVideosRoot(userId));
    }

    private static void ensureRootExists(File root) {
        if (root != null && !root.exists()) {
            FileUtils.mkdirs(root);
        }
    }

    private static String canonicalPath(File file) {
        try {
            return file.getCanonicalPath();
        } catch (IOException e) {
            return file.getAbsolutePath();
        }
    }

    private static List<File> collectMediaFiles(File root, int mediaType) {
        List<File> files = new ArrayList<>();
        if (root == null || !root.exists()) {
            return files;
        }
        ArrayDeque<File> stack = new ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty()) {
            File current = stack.pop();
            File[] children = current.listFiles();
            if (children == null) {
                continue;
            }
            for (File child : children) {
                if (child.isDirectory()) {
                    stack.push(child);
                } else if (child.isFile()) {
                    String mimeType = SandboxMediaContract.inferMimeType(child);
                    if (SandboxMediaContract.mediaTypeForMime(mimeType) == mediaType) {
                        files.add(child);
                    }
                }
            }
        }
        return files;
    }

    private static String queryDisplayName(Context context, Uri uri) {
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{MediaStore.MediaColumns.DISPLAY_NAME},
                null,
                null,
                null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        } catch (Exception e) {
            Slog.w(TAG, "Failed to query display name: " + e.getMessage());
        }
        String lastSegment = uri.getLastPathSegment();
        if (TextUtils.isEmpty(lastSegment)) {
            return null;
        }
        int slash = lastSegment.lastIndexOf('/');
        return slash >= 0 ? lastSegment.substring(slash + 1) : lastSegment;
    }

    private static String guessMimeFromName(String displayName) {
        if (TextUtils.isEmpty(displayName)) {
            return null;
        }
        String extension = MimeTypeMap.getFileExtensionFromUrl(displayName);
        if (TextUtils.isEmpty(extension)) {
            int dotIndex = displayName.lastIndexOf('.');
            if (dotIndex >= 0 && dotIndex < displayName.length() - 1) {
                extension = displayName.substring(dotIndex + 1);
            }
        }
        if (TextUtils.isEmpty(extension)) {
            return null;
        }
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.toLowerCase(Locale.ROOT));
    }

    private static String buildSafeDisplayName(String displayName, String mimeType, int mediaType) {
        String cleaned = TextUtils.isEmpty(displayName) ? "media_" + System.currentTimeMillis() : displayName.trim();
        cleaned = cleaned.replaceAll("[\\\\/:*?\"<>|]+", "_");
        if (TextUtils.isEmpty(cleaned)) {
            cleaned = mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                    ? "video_" + System.currentTimeMillis()
                    : "image_" + System.currentTimeMillis();
        }
        if (!cleaned.contains(".") && !TextUtils.isEmpty(mimeType)) {
            String extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType);
            if (!TextUtils.isEmpty(extension)) {
                cleaned = cleaned + "." + extension;
            }
        }
        return cleaned;
    }

    private static File uniqueFile(File directory, String displayName) {
        File candidate = new File(directory, displayName);
        if (!candidate.exists()) {
            return candidate;
        }
        String baseName = displayName;
        String extension = "";
        int dotIndex = displayName.lastIndexOf('.');
        if (dotIndex > 0) {
            baseName = displayName.substring(0, dotIndex);
            extension = displayName.substring(dotIndex);
        }
        int suffix = 1;
        while (candidate.exists()) {
            candidate = new File(directory, baseName + "_" + suffix + extension);
            suffix++;
        }
        return candidate;
    }

    private static String titleFromDisplayName(String displayName) {
        if (TextUtils.isEmpty(displayName)) {
            return "";
        }
        int dotIndex = displayName.lastIndexOf('.');
        return dotIndex > 0 ? displayName.substring(0, dotIndex) : displayName;
    }

    private static String normalizeRelativePath(String relativePath, int mediaType) {
        String fallback = SandboxMediaContract.defaultRelativePathForMediaType(mediaType);
        if (TextUtils.isEmpty(relativePath)) {
            return fallback;
        }
        String normalized = relativePath.replace('\\', '/');
        if (!normalized.endsWith("/")) {
            normalized = normalized + "/";
        }
        if (!normalized.startsWith(SandboxMediaContract.ROOT_IMAGES)
                && !normalized.startsWith(SandboxMediaContract.ROOT_VIDEOS)) {
            return fallback;
        }
        return normalized;
    }

    private static File resolveTargetDir(int userId, String relativePath, int mediaType) {
        String normalized = normalizeRelativePath(relativePath, mediaType);
        return new File(SandboxEnvironment.getExternalUserDir(userId), normalized);
    }

    private static String buildRelativePath(int userId, File file, int mediaType) {
        File root = mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO ? getVideosRoot(userId) : getImagesRoot(userId);
        String rootPath = root.getAbsolutePath();
        String filePath = file.getParentFile() != null ? file.getParentFile().getAbsolutePath() : rootPath;
        String suffix = filePath.startsWith(rootPath) ? filePath.substring(rootPath.length()) : "";
        if (suffix.startsWith(File.separator)) {
            suffix = suffix.substring(1);
        }
        String base = SandboxMediaContract.defaultRelativePathForMediaType(mediaType);
        if (TextUtils.isEmpty(suffix)) {
            return base;
        }
        return base + suffix.replace(File.separatorChar, '/') + "/";
    }

    private static String bucketDisplayName(String relativePath) {
        if (TextUtils.isEmpty(relativePath)) {
            return "SandboxGallery";
        }
        String normalized = relativePath;
        if (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        int slash = normalized.lastIndexOf('/');
        return slash >= 0 ? normalized.substring(slash + 1) : normalized;
    }

    private static int bucketId(String relativePath) {
        return bucketDisplayName(relativePath).toLowerCase(Locale.ROOT).hashCode();
    }

    private static MediaMetadata readMetadata(File file, int mediaType, String forcedMimeType) {
        MediaMetadata metadata = new MediaMetadata();
        metadata.mimeType = !TextUtils.isEmpty(forcedMimeType) ? forcedMimeType : SandboxMediaContract.inferMimeType(file);
        if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), options);
            metadata.width = Math.max(options.outWidth, 0);
            metadata.height = Math.max(options.outHeight, 0);
            return metadata;
        }

        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(file.getAbsolutePath());
            metadata.width = parseInt(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            metadata.height = parseInt(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            metadata.duration = parseLong(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
        } catch (Exception e) {
            Slog.w(TAG, "Failed to read video metadata for " + file.getName() + ": " + e.getMessage());
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
            }
        }
        return metadata;
    }

    private static int parseInt(String value) {
        if (TextUtils.isEmpty(value)) {
            return 0;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static long parseLong(String value) {
        if (TextUtils.isEmpty(value)) {
            return 0L;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private static final class MediaMetadata {
        private String mimeType;
        private int width;
        private int height;
        private long duration;
    }

    private static final class RootState {
        private static final RootState EMPTY = new RootState(0L, 0, 0L);

        private final long rootLastModified;
        private final int fileCount;
        private final long maxModified;

        private RootState(long rootLastModified, int fileCount, long maxModified) {
            this.rootLastModified = rootLastModified;
            this.fileCount = fileCount;
            this.maxModified = maxModified;
        }

        private boolean sameAs(RootState other) {
            return other != null
                    && rootLastModified == other.rootLastModified
                    && fileCount == other.fileCount
                    && maxModified == other.maxModified;
        }

        private static RootState compute(File root) {
            if (root == null || !root.exists()) {
                return EMPTY;
            }
            long maxModified = root.lastModified();
            int fileCount = 0;
            ArrayDeque<File> stack = new ArrayDeque<>();
            stack.push(root);
            while (!stack.isEmpty()) {
                File current = stack.pop();
                File[] children = current.listFiles();
                if (children == null) {
                    continue;
                }
                for (File child : children) {
                    if (child.isDirectory()) {
                        stack.push(child);
                    } else if (child.isFile()) {
                        String mimeType = SandboxMediaContract.inferMimeType(child);
                        if (SandboxMediaContract.isSupportedMime(mimeType)) {
                            fileCount++;
                            maxModified = Math.max(maxModified, child.lastModified());
                        }
                    }
                }
            }
            return new RootState(root.lastModified(), fileCount, maxModified);
        }
    }
}

package org.telegram.messenger.mod;

import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import java.io.File;

/** Deletes downloaded media cache (photos, videos, files kept only as cache). tgmod. */
public final class CacheWiper {

    private CacheWiper() {
    }

    /** Files touched this recently may still be in use (an upload, a recording): they are kept. */
    private static final long KEEP_RECENT_MS = 10 * 60 * 1000L;

    /** Media folders: cache plus every download folder (all app-private now). */
    private static File[] mediaDirs() {
        int[] types = {FileLoader.MEDIA_DIR_CACHE, FileLoader.MEDIA_DIR_IMAGE, FileLoader.MEDIA_DIR_VIDEO,
                FileLoader.MEDIA_DIR_AUDIO, FileLoader.MEDIA_DIR_DOCUMENT, FileLoader.MEDIA_DIR_FILES, FileLoader.MEDIA_DIR_STORIES};
        File[] dirs = new File[types.length + 1];
        for (int i = 0; i < types.length; i++) {
            dirs[i] = FileLoader.getDirectory(types[i]);
        }
        dirs[types.length] = FileLoader.getInternalCacheDir(); // keys of encrypted cached media
        return dirs;
    }

    /** Wipe on unlock: in the background, keeps files that may still be in use. */
    public static void wipe() {
        Utilities.globalQueue.postRunnable(() -> {
            long olderThan = System.currentTimeMillis() - KEEP_RECENT_MS;
            for (File dir : mediaDirs()) {
                try {
                    deleteChildren(dir, olderThan);
                } catch (Exception e) {
                    FileLog.e(e);
                }
            }
        });
    }

    /**
     * Panic: deletes every media file now, the most recent ones included, plus media left in shared storage
     * by older builds. Blocks until done: call it off the UI thread.
     */
    /** Panic: WebView's own folder (cookies, localStorage, IndexedDB, HTTP cache of sites and mini apps). */
    public static void wipeWebViewData() {
        android.content.Context ctx = org.telegram.messenger.ApplicationLoader.applicationContext;
        if (ctx == null) {
            return;
        }
        try {
            File dir = new File(ctx.getApplicationInfo().dataDir, "app_webview");
            if (dir.isDirectory()) {
                deleteChildren(dir, Long.MAX_VALUE);
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public static void wipeAllNow() {
        for (File dir : mediaDirs()) {
            try {
                deleteChildren(dir, Long.MAX_VALUE);
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        deleteOldExternalMedia();
    }

    /** Media folder older builds kept in shared storage (/sdcard/Android/data/<pkg>/files/Telegram). */
    private static void deleteOldExternalMedia() {
        try {
            File ext = org.telegram.messenger.ApplicationLoader.applicationContext.getExternalFilesDir(null);
            if (ext != null) {
                deleteRecursively(new File(ext, "Telegram"));
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static void deleteChildren(File dir, long olderThan) {
        File[] files = dir != null ? dir.listFiles() : null;
        if (files == null) {
            return;
        }
        for (File f : files) {
            if (f.isDirectory()) {
                deleteChildren(f, olderThan);
                //noinspection ResultOfMethodCallIgnored
                f.delete(); // only succeeds once it is empty
            } else if (f.lastModified() < olderThan) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    public static void deleteRecursively(File f) {
        deleteChildren(f, Long.MAX_VALUE);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    /** Removes logs written by earlier debug builds: they hold traffic dumps and keys. */
    public static void deleteOldLogs() {
        android.content.Context ctx = org.telegram.messenger.ApplicationLoader.applicationContext;
        if (ctx == null) {
            return;
        }
        // once is enough: logs are never written again, and the media cache no longer lives outside
        android.content.SharedPreferences prefs = ctx.getSharedPreferences("tgmod_config", android.content.Context.MODE_PRIVATE);
        if (prefs.getBoolean("old_logs_deleted", false)) {
            return;
        }
        new Thread(() -> {
            File ext = ctx.getExternalFilesDir(null);
            if (ext != null) {
                deleteRecursively(new File(ext, "logs"));
            }
            deleteRecursively(new File(ctx.getCacheDir(), "logs"));
            deleteRecursively(new File(ctx.getFilesDir(), "logs"));
            // media cache used to live in shared storage: remove what is left there
            File[] extCache = ctx.getExternalCacheDirs();
            if (extCache != null) {
                for (File dir : extCache) {
                    if (dir != null) {
                        deleteRecursively(dir);
                    }
                }
            }
            prefs.edit().putBoolean("old_logs_deleted", true).apply();
        }, "safegram-logs").start();
    }

    /** Once: removes keys of encrypted media that older builds kept in cache/ (they now live in tgkeys/). */
    public static void deleteOldCacheKeysOnce() {
        android.content.Context ctx = org.telegram.messenger.ApplicationLoader.applicationContext;
        if (ctx == null) {
            return;
        }
        android.content.SharedPreferences prefs = ctx.getSharedPreferences("tgmod_config", android.content.Context.MODE_PRIVATE);
        if (prefs.getBoolean("old_cache_keys_deleted", false)) {
            return;
        }
        new Thread(() -> {
            File[] files = ctx.getCacheDir().listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.isFile() && f.getName().endsWith(".key")) { // covers .enc.key too
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    }
                }
            }
            prefs.edit().putBoolean("old_cache_keys_deleted", true).apply();
        }, "safegram-keys").start();
    }

    /** Once: removes the media older builds downloaded into shared storage (media now lives in app-private storage). */
    public static void deleteOldExternalMediaOnce() {
        android.content.Context ctx = org.telegram.messenger.ApplicationLoader.applicationContext;
        if (ctx == null) {
            return;
        }
        android.content.SharedPreferences prefs = ctx.getSharedPreferences("tgmod_config", android.content.Context.MODE_PRIVATE);
        if (prefs.getBoolean("old_external_media_deleted", false)) {
            return;
        }
        new Thread(() -> {
            deleteOldExternalMedia();
            prefs.edit().putBoolean("old_external_media_deleted", true).apply();
        }, "safegram-media").start();
    }

}

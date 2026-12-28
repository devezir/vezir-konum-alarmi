package com.vezir.locationalarm.data.local;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.Arrays;
import java.util.Comparator;

/**
 * OpenStreetMap karo goruntuleri icin HTTP Cache-Control / ETag / Expires uyumlu LRU disk onbellegi.
 */
public final class TileDiskCache {

    public static final long DEFAULT_MAX_BYTES = 30L * 1024L * 1024L; // 30 MB
    public static final long MIN_FALLBACK_TTL_MS = 7L * 24L * 60L * 60L * 1000L; // 7 gun
    public static final long MAX_TTL_MS = 14L * 24L * 60L * 60L * 1000L; // 14 gun

    public static final class Entry {
        public final byte[] bytes;
        public final String etag;
        public final long expiresAtMs;

        public Entry(byte[] bytes, String etag, long expiresAtMs) {
            this.bytes = bytes;
            this.etag = etag != null ? etag : "";
            this.expiresAtMs = expiresAtMs;
        }

        public boolean isExpired(long nowMs) {
            return expiresAtMs <= 0L || nowMs >= expiresAtMs;
        }
    }

    private final File cacheDir;
    private final long maxBytes;

    public TileDiskCache(Context context) {
        this(context, DEFAULT_MAX_BYTES);
    }

    public TileDiskCache(Context context, long maxBytes) {
        this.cacheDir = new File(context.getApplicationContext().getCacheDir(), "map_tiles");
        this.maxBytes = Math.max(2L * 1024L * 1024L, maxBytes);
        if (!cacheDir.exists()) {
            cacheDir.mkdirs();
        }
    }

    public synchronized Entry getCached(String key) {
        File dataFile = dataFile(key);
        if (!dataFile.exists() || dataFile.length() <= 0) {
            return null;
        }
        try {
            byte[] bytes = readAll(dataFile);
            String etag = "";
            long expiresAtMs = 0L;
            File metaFile = metaFile(key);
            if (metaFile.exists()) {
                String meta = new String(readAll(metaFile), "UTF-8");
                String[] lines = meta.split("\n");
                if (lines.length >= 1) {
                    etag = lines[0].trim();
                }
                if (lines.length >= 2) {
                    try {
                        expiresAtMs = Long.parseLong(lines[1].trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            dataFile.setLastModified(System.currentTimeMillis());
            return new Entry(bytes, etag, expiresAtMs);
        } catch (Exception ignored) {
            safeDelete(dataFile);
            safeDelete(metaFile(key));
            return null;
        }
    }

    public synchronized void put(String key, byte[] bytes, String etag, long expiresAtMs) {
        if (bytes == null || bytes.length == 0) {
            return;
        }
        if (!cacheDir.exists()) {
            cacheDir.mkdirs();
        }
        File dataFile = dataFile(key);
        File metaFile = metaFile(key);
        try {
            writeAll(dataFile, bytes);
            writeMeta(metaFile, etag, expiresAtMs);
            trimIfNeeded();
        } catch (Exception ignored) {
            safeDelete(dataFile);
            safeDelete(metaFile);
        }
    }

    public synchronized void touchExpiry(String key, String etag, long expiresAtMs) {
        File dataFile = dataFile(key);
        if (!dataFile.exists()) {
            return;
        }
        try {
            dataFile.setLastModified(System.currentTimeMillis());
            writeMeta(metaFile(key), etag, expiresAtMs);
        } catch (Exception ignored) {
        }
    }

    public synchronized long getCacheSizeBytes() {
        File[] files = cacheDir.listFiles();
        if (files == null) {
            return 0L;
        }
        long total = 0L;
        for (int i = 0; i < files.length; i++) {
            if (files[i].isFile()) {
                total += files[i].length();
            }
        }
        return total;
    }

    public synchronized void clear() {
        File[] files = cacheDir.listFiles();
        if (files == null) {
            return;
        }
        for (int i = 0; i < files.length; i++) {
            safeDelete(files[i]);
        }
    }

    private void trimIfNeeded() {
        File[] files = cacheDir.listFiles();
        if (files == null) {
            return;
        }
        long total = 0L;
        for (int i = 0; i < files.length; i++) {
            if (files[i].isFile()) {
                total += files[i].length();
            }
        }
        if (total <= maxBytes) {
            return;
        }
        Arrays.sort(files, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                long la = a.lastModified();
                long lb = b.lastModified();
                return la < lb ? -1 : (la > lb ? 1 : 0);
            }
        });
        long target = (long) (maxBytes * 0.8);
        for (int i = 0; i < files.length && total > target; i++) {
            File f = files[i];
            if (f.isFile() && f.getName().endsWith(".png")) {
                long len = f.length();
                String base = f.getName().substring(0, f.getName().length() - 4);
                File meta = new File(cacheDir, base + ".meta");
                long metaLen = meta.exists() ? meta.length() : 0L;
                safeDelete(f);
                safeDelete(meta);
                total -= (len + metaLen);
            }
        }
    }

    private File dataFile(String key) {
        return new File(cacheDir, key + ".png");
    }

    private File metaFile(String key) {
        return new File(cacheDir, key + ".meta");
    }

    private static void writeMeta(File metaFile, String etag, long expiresAtMs) throws Exception {
        String safeEtag = etag != null ? etag.replace('\n', ' ').trim() : "";
        String content = safeEtag + "\n" + expiresAtMs + "\n" + System.currentTimeMillis();
        writeAll(metaFile, content.getBytes("UTF-8"));
    }

    private static byte[] readAll(File file) throws Exception {
        FileInputStream in = null;
        try {
            in = new FileInputStream(file);
            ByteArrayOutputStream baos = new ByteArrayOutputStream((int) Math.min(file.length(), 65536));
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                baos.write(buf, 0, n);
            }
            return baos.toByteArray();
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static void writeAll(File file, byte[] bytes) throws Exception {
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(file);
            out.write(bytes);
            out.flush();
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static void safeDelete(File f) {
        if (f != null && f.exists()) {
            try {
                f.delete();
            } catch (Exception ignored) {
            }
        }
    }
}

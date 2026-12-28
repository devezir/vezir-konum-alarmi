package com.vezir.locationalarm.data.map;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import com.vezir.locationalarm.BuildConfig;
import com.vezir.locationalarm.data.local.TileDiskCache;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

/**
 * OpenStreetMap Tile Usage Policy uyumlu karo istemcisi:
 * - Tanimlayici User-Agent (Referer gondermez)
 * - Maks 2 eszamanli istek
 * - Bellek LRU (~4 MB) + HTTP ETag / Cache-Control / Expires uyumlu disk onbellegi
 * - 429 / 503 yanitlarinda Retry-After ve exponential backoff
 */
public final class OsmTileClient {

    public interface Callback {
        void onTileReady(String key, Bitmap bitmap);
        void onTileFailed(String key);
    }

    private static final int MAX_MEMORY_BYTES = 20 * 1024 * 1024; // ~80 tiles, prevents LRU thrashing/flicker
    private static final int CONNECT_TIMEOUT_MS = 8_000;
    private static final int READ_TIMEOUT_MS = 10_000;
    private static final int MAX_TILE_BYTES = 512 * 1024;

    private final MapTileSource tileSource;
    private final TileDiskCache diskCache;
    private final String userAgent;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Set<String> inFlight = new HashSet<String>();
    private final LruCache<String, Bitmap> memCache;

    private volatile long backoffUntilMs;
    private volatile int consecutiveThrottle;
    private volatile boolean shutdown;

    public OsmTileClient(Context context) {
        Context app = context.getApplicationContext();
        this.tileSource = new MapTileSource(app);
        this.diskCache = new TileDiskCache(app);
        this.userAgent = "VezirLocationAlarm/" + BuildConfig.VERSION_NAME
                + " (+https://github.com/devezir/vezir-konum-alarmi; contact: devezir88@gmail.com)";
        this.memCache = new LruCache<String, Bitmap>(MAX_MEMORY_BYTES) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount();
            }
        };
    }

    public static String tileKey(int z, int x, int y) {
        return z + "_" + x + "_" + y;
    }

    public Bitmap getFromMemory(String key) {
        return memCache.get(key);
    }

    public MapTileSource getTileSource() {
        return tileSource;
    }

    public void requestTile(final int z, final int x, final int y, final Callback cb) {
        if (shutdown) {
            return;
        }
        final String key = tileKey(z, x, y);
        Bitmap cached = memCache.get(key);
        if (cached != null && !cached.isRecycled()) {
            if (cb != null) {
                cb.onTileReady(key, cached);
            }
            return;
        }
        synchronized (inFlight) {
            if (inFlight.contains(key)) {
                return;
            }
            inFlight.add(key);
        }
        executor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    fetchTile(key, z, x, y, cb);
                } finally {
                    synchronized (inFlight) {
                        inFlight.remove(key);
                    }
                }
            }
        });
    }

    private void fetchTile(final String key, int z, int x, int y, final Callback cb) {
        if (shutdown) {
            return;
        }
        long now = System.currentTimeMillis();
        TileDiskCache.Entry diskEntry = diskCache.getCached(key);
        if (diskEntry != null) {
            Bitmap bm = decodeSafe(diskEntry.bytes);
            if (bm != null) {
                memCache.put(key, bm);
                deliverReady(key, bm, cb);
                if (!diskEntry.isExpired(now)) {
                    return; // Taze onbellek -> ag istegi yok
                }
            }
        }

        if (now < backoffUntilMs) {
            if (diskEntry == null) {
                deliverFailed(key, cb);
            }
            return;
        }

        HttpsURLConnection conn = null;
        InputStream in = null;
        try {
            URL url = new URL(tileSource.getTileUrl(z, x, y));
            conn = (HttpsURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", userAgent);
            conn.setRequestProperty("Accept", "image/png,image/*");
            if (diskEntry != null && !diskEntry.etag.isEmpty()) {
                conn.setRequestProperty("If-None-Match", diskEntry.etag);
            }

            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED && diskEntry != null) {
                consecutiveThrottle = 0;
                long exp = parseExpiryMs(conn, now);
                String newEtag = headerOrFallback(conn, "ETag", diskEntry.etag);
                diskCache.touchExpiry(key, newEtag, exp);
                return;
            }
            if (code == 429 || code == 503) {
                applyBackoff(conn, now);
                if (diskEntry == null) {
                    deliverFailed(key, cb);
                }
                return;
            }
            if (code != HttpURLConnection.HTTP_OK) {
                if (diskEntry == null) {
                    deliverFailed(key, cb);
                }
                return;
            }

            consecutiveThrottle = 0;
            in = conn.getInputStream();
            ByteArrayOutputStream baos = new ByteArrayOutputStream(16384);
            byte[] buf = new byte[4096];
            int total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_TILE_BYTES) {
                    throw new IllegalStateException("Tile too large");
                }
                baos.write(buf, 0, n);
            }
            byte[] data = baos.toByteArray();
            Bitmap bm = decodeSafe(data);
            if (bm != null) {
                String etag = headerOrFallback(conn, "ETag", "");
                long exp = parseExpiryMs(conn, now);
                diskCache.put(key, data, etag, exp);
                memCache.put(key, bm);
                deliverReady(key, bm, cb);
            } else if (diskEntry == null) {
                deliverFailed(key, cb);
            }
        } catch (Exception ignored) {
            if (diskEntry == null) {
                deliverFailed(key, cb);
            }
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                }
            }
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private Bitmap decodeSafe(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        try {
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        } catch (OutOfMemoryError oom) {
            memCache.evictAll();
            return null;
        }
    }

    private void applyBackoff(HttpsURLConnection conn, long nowMs) {
        long delayMs = 0L;
        String retryAfter = conn.getHeaderField("Retry-After");
        if (retryAfter != null) {
            try {
                delayMs = Long.parseLong(retryAfter.trim()) * 1000L;
            } catch (NumberFormatException ignored) {
            }
        }
        if (delayMs <= 0L) {
            consecutiveThrottle = Math.min(6, consecutiveThrottle + 1);
            delayMs = Math.min(60_000L, 1000L * (1L << consecutiveThrottle));
        }
        backoffUntilMs = nowMs + delayMs;
    }

    private static long parseExpiryMs(HttpsURLConnection conn, long nowMs) {
        String cc = conn.getHeaderField("Cache-Control");
        if (cc != null) {
            String lower = cc.toLowerCase(Locale.US);
            int idx = lower.indexOf("max-age=");
            if (idx >= 0) {
                String rest = lower.substring(idx + 8);
                int end = rest.indexOf(',');
                String num = end >= 0 ? rest.substring(0, end) : rest;
                try {
                    long sec = Long.parseLong(num.trim());
                    long ttl = Math.min(TileDiskCache.MAX_TTL_MS, Math.max(60_000L, sec * 1000L));
                    return nowMs + ttl;
                } catch (NumberFormatException ignored) {
                }
            }
        }
        String expires = conn.getHeaderField("Expires");
        if (expires != null && !expires.trim().isEmpty()) {
            try {
                SimpleDateFormat df = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US);
                df.setTimeZone(TimeZone.getTimeZone("GMT"));
                Date d = df.parse(expires.trim());
                if (d != null && d.getTime() > nowMs) {
                    long ttl = Math.min(TileDiskCache.MAX_TTL_MS, d.getTime() - nowMs);
                    return nowMs + ttl;
                }
            } catch (ParseException ignored) {
            }
        }
        return nowMs + TileDiskCache.MIN_FALLBACK_TTL_MS;
    }

    private static String headerOrFallback(HttpsURLConnection conn, String name, String fallback) {
        String v = conn.getHeaderField(name);
        return v != null ? v.trim() : fallback;
    }

    private void deliverReady(final String key, final Bitmap bm, final Callback cb) {
        if (cb == null || shutdown) {
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!shutdown) {
                    cb.onTileReady(key, bm);
                }
            }
        });
    }

    private void deliverFailed(final String key, final Callback cb) {
        if (cb == null || shutdown) {
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!shutdown) {
                    cb.onTileFailed(key);
                }
            }
        });
    }

    public void shutdown() {
        shutdown = true;
        memCache.evictAll();
        executor.shutdownNow();
    }
}

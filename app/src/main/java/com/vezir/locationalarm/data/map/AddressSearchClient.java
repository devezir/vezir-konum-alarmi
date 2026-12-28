package com.vezir.locationalarm.data.map;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import com.vezir.locationalarm.BuildConfig;
import com.vezir.locationalarm.platform.compat.LocaleCompat;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Yalnizca kullanici "Ara" butonuna basinca calisan adres arama istemcisi (autocomplete YOK).
 * Oncelik: Android Geocoder (API 33+ asenkron, eski arka plan). Yedek: Nominatim HTTPS (1 req/sn).
 */
public final class AddressSearchClient {

    public static final class SearchResult {
        public final String displayName;
        public final double lat;
        public final double lon;

        public SearchResult(String displayName, double lat, double lon) {
            this.displayName = displayName != null ? displayName : "";
            this.lat = lat;
            this.lon = lon;
        }
    }

    public interface Callback {
        void onResults(List<SearchResult> results);
        void onError(String message);
    }

    private static final long MIN_NOMINATIM_INTERVAL_MS = 1100L;
    private static long lastNominatimMs;

    private final Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Map<String, List<SearchResult>> cache = new HashMap<String, List<SearchResult>>();

    public AddressSearchClient(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public void search(String rawQuery, final Callback callback) {
        if (callback == null) {
            return;
        }
        final String query = rawQuery != null ? rawQuery.trim() : "";
        if (query.length() < 2) {
            callback.onResults(new ArrayList<SearchResult>());
            return;
        }
        final String cacheKey = query.toLowerCase(Locale.US);
        List<SearchResult> cached = cache.get(cacheKey);
        if (cached != null) {
            callback.onResults(cached);
            return;
        }

        if (Build.VERSION.SDK_INT >= 33 && Geocoder.isPresent()) {
            Locale loc = LocaleCompat.getEffectiveLocale(appContext);
            Geocoder geocoder = new Geocoder(appContext, loc);
            Api33Impl.geocodeAsync(geocoder, query, new GeocoderResultListener() {
                @Override
                public void onAddresses(List<Address> addresses) {
                    List<SearchResult> converted = convertAddresses(addresses);
                    if (!converted.isEmpty()) {
                        cache.put(cacheKey, converted);
                        deliverResults(converted, callback);
                    } else {
                        searchNominatimAsync(query, cacheKey, callback);
                    }
                }

                @Override
                public void onError() {
                    searchNominatimAsync(query, cacheKey, callback);
                }
            });
            return;
        }

        executor.execute(new Runnable() {
            @Override
            public void run() {
                if (Geocoder.isPresent()) {
                    List<SearchResult> geo = queryGeocoderSync(query);
                    if (!geo.isEmpty()) {
                        cache.put(cacheKey, geo);
                        deliverResults(geo, callback);
                        return;
                    }
                }
                List<SearchResult> nom = queryNominatimSync(query);
                if (nom != null) {
                    cache.put(cacheKey, nom);
                    deliverResults(nom, callback);
                } else {
                    deliverError("search_failed", callback);
                }
            }
        });
    }

    private void searchNominatimAsync(final String query, final String cacheKey, final Callback callback) {
        executor.execute(new Runnable() {
            @Override
            public void run() {
                List<SearchResult> nom = queryNominatimSync(query);
                if (nom != null) {
                    cache.put(cacheKey, nom);
                    deliverResults(nom, callback);
                } else {
                    deliverError("search_failed", callback);
                }
            }
        });
    }

    @SuppressWarnings("deprecation")
    private List<SearchResult> queryGeocoderSync(String query) {
        try {
            Geocoder g = new Geocoder(appContext, LocaleCompat.getEffectiveLocale(appContext));
            List<Address> list = g.getFromLocationName(query, 5);
            return convertAddresses(list);
        } catch (Exception ignored) {
            return new ArrayList<SearchResult>();
        }
    }

    private List<SearchResult> queryNominatimSync(String query) {
        long now = System.currentTimeMillis();
        long waitMs = (lastNominatimMs + MIN_NOMINATIM_INTERVAL_MS) - now;
        if (waitMs > 0) {
            try {
                Thread.sleep(Math.min(waitMs, 1500L));
            } catch (InterruptedException ignored) {
            }
        }
        lastNominatimMs = System.currentTimeMillis();

        HttpsURLConnection conn = null;
        InputStream in = null;
        try {
            String encoded = URLEncoder.encode(query, "UTF-8");
            String urlStr = "https://nominatim.openstreetmap.org/search?format=json&limit=5&q=" + encoded;
            conn = (HttpsURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(8_000);
            conn.setReadTimeout(10_000);
            conn.setRequestProperty("User-Agent",
                    "VezirLocationAlarm/" + BuildConfig.VERSION_NAME
                            + " (+https://github.com/devezir/vezir-konum-alarmi; contact: devezir88@gmail.com)");
            conn.setRequestProperty("Accept-Language", LocaleCompat.getEffectiveLocale(appContext).getLanguage());

            if (conn.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return null;
            }
            in = conn.getInputStream();
            ByteArrayOutputStream baos = new ByteArrayOutputStream(8192);
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                baos.write(buf, 0, n);
            }
            JSONArray arr = new JSONArray(baos.toString("UTF-8"));
            List<SearchResult> results = new ArrayList<SearchResult>(arr.length());
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                String name = obj.optString("display_name", "");
                double lat = obj.getDouble("lat");
                double lon = obj.getDouble("lon");
                if (!name.isEmpty()) {
                    results.add(new SearchResult(name, lat, lon));
                }
            }
            return results;
        } catch (Exception ignored) {
            return null;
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

    private static List<SearchResult> convertAddresses(List<Address> addresses) {
        List<SearchResult> out = new ArrayList<SearchResult>();
        if (addresses == null) {
            return out;
        }
        for (int i = 0; i < addresses.size(); i++) {
            Address a = addresses.get(i);
            if (!a.hasLatitude() || !a.hasLongitude()) {
                continue;
            }
            StringBuilder sb = new StringBuilder();
            int maxLine = a.getMaxAddressLineIndex();
            for (int j = 0; j <= maxLine; j++) {
                String line = a.getAddressLine(j);
                if (line != null && !line.trim().isEmpty()) {
                    if (sb.length() > 0) {
                        sb.append(", ");
                    }
                    sb.append(line.trim());
                }
            }
            if (sb.length() == 0 && a.getFeatureName() != null) {
                sb.append(a.getFeatureName());
            }
            out.add(new SearchResult(sb.toString(), a.getLatitude(), a.getLongitude()));
        }
        return out;
    }

    private void deliverResults(final List<SearchResult> list, final Callback cb) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                cb.onResults(list);
            }
        });
    }

    private void deliverError(final String msg, final Callback cb) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                cb.onError(msg);
            }
        });
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    private interface GeocoderResultListener {
        void onAddresses(List<Address> addresses);
        void onError();
    }

    private static final class Api33Impl {
        static void geocodeAsync(Geocoder geocoder, String query, final GeocoderResultListener cb) {
            if (Build.VERSION.SDK_INT >= 33) {
                try {
                    geocoder.getFromLocationName(query, 5, new Geocoder.GeocodeListener() {
                        @Override
                        public void onGeocode(List<Address> addresses) {
                            cb.onAddresses(addresses);
                        }

                        @Override
                        public void onError(String errorMessage) {
                            cb.onError();
                        }
                    });
                } catch (Exception ignored) {
                    cb.onError();
                }
            }
        }
    }
}

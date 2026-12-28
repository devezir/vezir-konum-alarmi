package com.vezir.locationalarm.data.map;

import android.content.Context;
import com.vezir.locationalarm.data.local.AppPrefs;

/**
 * Degistirilebilir harita karo kaynagi soyutlamasi (varsayilan: OpenStreetMap).
 */
public final class MapTileSource {

    public static final String DEFAULT_URL_TEMPLATE = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
    public static final String DEFAULT_ATTRIBUTION = "© OpenStreetMap contributors";
    public static final String COPYRIGHT_URL = "https://www.openstreetmap.org/copyright";

    private final AppPrefs prefs;

    public MapTileSource(Context context) {
        this.prefs = new AppPrefs(context);
    }

    public String getTileUrl(int z, int x, int y) {
        String tpl = prefs.getTileUrlTemplate();
        if (tpl == null || tpl.isEmpty() || !tpl.startsWith("https://")) {
            tpl = DEFAULT_URL_TEMPLATE;
        }
        return tpl.replace("{z}", String.valueOf(z))
                .replace("{x}", String.valueOf(x))
                .replace("{y}", String.valueOf(y));
    }

    public String getAttribution() {
        return DEFAULT_ATTRIBUTION;
    }

    public String getCopyrightUrl() {
        return COPYRIGHT_URL;
    }
}

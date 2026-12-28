package com.vezir.locationalarm.domain.calc;

/**
 * Faz 4 Native OSM harita gorunumu icin saf Java Web Mercator projeksiyonu.
 */
public final class TileProjection {

    public static final int TILE_SIZE = 256;
    public static final double MIN_LAT = -85.05112878;
    public static final double MAX_LAT = 85.05112878;
    private static final double EQUATOR_CIRCUMFERENCE_M = 40075016.686;

    private TileProjection() {
    }

    public static double clampLat(double lat) {
        if (lat < MIN_LAT) {
            return MIN_LAT;
        }
        if (lat > MAX_LAT) {
            return MAX_LAT;
        }
        return lat;
    }

    public static double wrapLon(double lon) {
        double wrapped = (lon + 180.0) % 360.0;
        if (wrapped < 0) {
            wrapped += 360.0;
        }
        return wrapped - 180.0;
    }

    public static double worldSizePx(int zoom) {
        return TILE_SIZE * Math.pow(2.0, zoom);
    }

    public static double[] latLonToWorldPx(double lat, double lon, int zoom) {
        double cLat = clampLat(lat);
        double wLon = wrapLon(lon);
        double size = worldSizePx(zoom);
        double x = (wLon + 180.0) / 360.0 * size;
        double latRad = Math.toRadians(cLat);
        double y = (1.0 - Math.log(Math.tan(latRad) + 1.0 / Math.cos(latRad)) / Math.PI) / 2.0 * size;
        return new double[]{x, y};
    }

    public static double[] worldPxToLatLon(double worldX, double worldY, int zoom) {
        double size = worldSizePx(zoom);
        double lon = worldX / size * 360.0 - 180.0;
        double n = Math.PI - 2.0 * Math.PI * worldY / size;
        double lat = Math.toDegrees(Math.atan(Math.sinh(n)));
        return new double[]{clampLat(lat), wrapLon(lon)};
    }

    public static int[] latLonToTile(double lat, double lon, int zoom) {
        double[] px = latLonToWorldPx(lat, lon, zoom);
        int maxIdx = (1 << zoom) - 1;
        int tx = Math.max(0, Math.min(maxIdx, (int) Math.floor(px[0] / TILE_SIZE)));
        int ty = Math.max(0, Math.min(maxIdx, (int) Math.floor(px[1] / TILE_SIZE)));
        return new int[]{tx, ty};
    }

    public static double metersToPixels(double meters, double lat, int zoom) {
        double mPerPx = EQUATOR_CIRCUMFERENCE_M * Math.cos(Math.toRadians(clampLat(lat))) / worldSizePx(zoom);
        if (mPerPx <= 0.0) {
            return 0.0;
        }
        return meters / mPerPx;
    }
}

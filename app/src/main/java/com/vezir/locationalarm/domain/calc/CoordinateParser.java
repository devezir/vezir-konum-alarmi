package com.vezir.locationalarm.domain.calc;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * geo: URI, Google Maps / OSM linkleri, duz "lat, lon" ve DMS koordinat ayristirici.
 */
public final class CoordinateParser {

    public static final class ParsedCoord {
        public final double lat;
        public final double lon;
        public final String label;

        public ParsedCoord(double lat, double lon, String label) {
            this.lat = lat;
            this.lon = lon;
            this.label = label != null ? label : "";
        }
    }

    private static final Pattern GEO_URI = Pattern.compile(
            "geo:\\s*([-+]?\\d{1,2}(?:\\.\\d+)?)\\s*,\\s*([-+]?\\d{1,3}(?:\\.\\d+)?)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MAPS_AT = Pattern.compile(
            "@\\s*([-+]?\\d{1,2}(?:\\.\\d+)?)\\s*,\\s*([-+]?\\d{1,3}(?:\\.\\d+)?)");
    private static final Pattern QUERY_COORD = Pattern.compile(
            "(?:[?&](?:q|query|ll)=)([-+]?\\d{1,2}(?:\\.\\d+)?)(?:%2C|,)\\s*([-+]?\\d{1,3}(?:\\.\\d+)?)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern OSM_HASH = Pattern.compile(
            "#map=\\d{1,2}/([-+]?\\d{1,2}(?:\\.\\d+)?)/([-+]?\\d{1,3}(?:\\.\\d+)?)");
    private static final Pattern OSM_MLAT = Pattern.compile(
            "mlat=([-+]?\\d{1,2}(?:\\.\\d+)?).*?mlon=([-+]?\\d{1,3}(?:\\.\\d+)?)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PLAIN_PAIR = Pattern.compile(
            "^\\s*([-+]?\\d{1,2}(?:\\.\\d+)?)\\s*[,;\\s]\\s*([-+]?\\d{1,3}(?:\\.\\d+)?)\\s*$");
    private static final Pattern DMS_PATTERN = Pattern.compile(
            "(\\d{1,2})°\\s*(\\d{1,2})'\\s*(\\d{1,2}(?:\\.\\d+)?)\"\\s*([NS])\\s+"
                    + "(\\d{1,3})°\\s*(\\d{1,2})'\\s*(\\d{1,2}(?:\\.\\d+)?)\"\\s*([EW])",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern GEO_LABEL = Pattern.compile(
            "\\(([^()]{1,80})\\)\\s*$");

    private CoordinateParser() {
    }

    public static ParsedCoord parse(String raw) {
        if (raw == null) {
            return null;
        }
        String input = raw.trim();
        if (input.isEmpty() || input.length() > 1024) {
            return null;
        }

        // intent:// semasini guvenlik geregi reddet
        String lower = input.toLowerCase(Locale.US);
        if (lower.startsWith("intent://")) {
            return null;
        }

        ParsedCoord p;
        if ((p = matchPair(GEO_URI, input, extractLabel(input))) != null) {
            return p;
        }
        if ((p = matchPair(OSM_MLAT, input, "")) != null) {
            return p;
        }
        if ((p = matchPair(OSM_HASH, input, "")) != null) {
            return p;
        }
        if ((p = matchPair(QUERY_COORD, input, "")) != null) {
            return p;
        }
        if ((p = matchPair(MAPS_AT, input, "")) != null) {
            return p;
        }
        if ((p = matchPair(PLAIN_PAIR, input, "")) != null) {
            return p;
        }
        return parseDms(input);
    }

    public static boolean isAllowedMapUrl(String raw) {
        if (raw == null) {
            return false;
        }
        String lower = raw.trim().toLowerCase(Locale.US);
        return lower.startsWith("geo:")
                || lower.startsWith("https://maps.google.com")
                || lower.startsWith("https://www.google.com/maps")
                || lower.startsWith("https://www.openstreetmap.org")
                || lower.startsWith("https://openstreetmap.org");
    }

    private static ParsedCoord matchPair(Pattern pattern, String input, String label) {
        Matcher m = pattern.matcher(input);
        if (!m.find()) {
            return null;
        }
        try {
            double lat = Double.parseDouble(m.group(1));
            double lon = Double.parseDouble(m.group(2));
            if (isValid(lat, lon)) {
                return new ParsedCoord(lat, lon, label);
            }
        } catch (NumberFormatException ignored) {
        }
        return null;
    }

    private static ParsedCoord parseDms(String input) {
        Matcher m = DMS_PATTERN.matcher(input);
        if (!m.find()) {
            return null;
        }
        try {
            double lat = Double.parseDouble(m.group(1))
                    + Double.parseDouble(m.group(2)) / 60.0
                    + Double.parseDouble(m.group(3)) / 3600.0;
            if ("S".equalsIgnoreCase(m.group(4))) {
                lat = -lat;
            }
            double lon = Double.parseDouble(m.group(5))
                    + Double.parseDouble(m.group(6)) / 60.0
                    + Double.parseDouble(m.group(7)) / 3600.0;
            if ("W".equalsIgnoreCase(m.group(8))) {
                lon = -lon;
            }
            if (isValid(lat, lon)) {
                return new ParsedCoord(lat, lon, "");
            }
        } catch (NumberFormatException ignored) {
        }
        return null;
    }

    private static String extractLabel(String input) {
        Matcher m = GEO_LABEL.matcher(input);
        if (m.find()) {
            return m.group(1).trim();
        }
        return "";
    }

    public static boolean isValid(double lat, double lon) {
        return !Double.isNaN(lat) && !Double.isNaN(lon)
                && lat >= -90.0 && lat <= 90.0
                && lon >= -180.0 && lon <= 180.0;
    }
}

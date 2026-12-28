package com.vezir.locationalarm.ui.map;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import com.vezir.locationalarm.data.map.OsmTileClient;
import com.vezir.locationalarm.domain.calc.TileProjection;

/**
 * Sifir harici kutuphaneyle calisan saf native Canvas OpenStreetMap harita gorunumu.
 * Ozellikler: pan, pinch-zoom, cift dokunusla yakinlastirma, tek dokunusla pin birakma,
 * ana yaricap ve kesikli on uyari cemberi, cevrimdisi koordinat izgarasi, canli kullanici konumu.
 */
public final class NativeTileMapView extends View {

    public interface OnMapTapListener {
        void onMapTap(double lat, double lon);
    }

    public static final int MIN_ZOOM = 3;
    public static final int MAX_ZOOM = 18;

    private final OsmTileClient tileClient;
    private final GestureDetector gestureDetector;
    private final ScaleGestureDetector scaleDetector;

    private final Paint tilePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint gridPaint = new Paint();
    private final Paint radiusFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint radiusStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint preAlertStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint userDotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint userHaloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pinInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private double centerLat = 41.0082; // Varsayilan: Istanbul
    private double centerLon = 28.9784;
    private int zoom = 14;

    private boolean hasTarget;
    private double targetLat;
    private double targetLon;
    private int radiusM = 800;
    private boolean preAlertEnabled;
    /** On uyari ek mesafesi X (toplam esik = radiusM + preAlertDistM). */
    private int preAlertDistM = 500;

    private boolean hasUser;
    private double userLat;
    private double userLon;
    private float userAccM = 20f;

    private float density;
    private float tileScale;
    private OnMapTapListener tapListener;

    private final OsmTileClient.Callback tileCallback = new OsmTileClient.Callback() {
        @Override
        public void onTileReady(String key, Bitmap bitmap) {
            invalidate();
        }

        @Override
        public void onTileFailed(String key) {
            // Cevrimdisi / hata durumunda izgara gorunmeye devam eder
        }
    };

    public NativeTileMapView(Context context) {
        super(context);
        this.density = context.getResources().getDisplayMetrics().density;
        this.tileScale = Math.max(1.0f, Math.min(2.0f, this.density * 0.55f));
        this.tileClient = new OsmTileClient(context);

        gridPaint.setColor(Color.parseColor("#CBD5E1"));
        gridPaint.setStrokeWidth(Math.max(1f, density * 0.7f));
        gridPaint.setStyle(Paint.Style.STROKE);

        radiusFillPaint.setColor(Color.argb(46, 15, 76, 129));
        radiusFillPaint.setStyle(Paint.Style.FILL);

        radiusStrokePaint.setColor(Color.parseColor("#0F4C81"));
        radiusStrokePaint.setStrokeWidth(density * 2.2f);
        radiusStrokePaint.setStyle(Paint.Style.STROKE);

        preAlertStrokePaint.setColor(Color.parseColor("#D97706"));
        preAlertStrokePaint.setStrokeWidth(density * 1.8f);
        preAlertStrokePaint.setStyle(Paint.Style.STROKE);
        preAlertStrokePaint.setPathEffect(new DashPathEffect(new float[]{density * 6f, density * 5f}, 0f));

        userHaloPaint.setColor(Color.argb(48, 37, 99, 235));
        userHaloPaint.setStyle(Paint.Style.FILL);

        userDotPaint.setColor(Color.parseColor("#2563EB"));
        userDotPaint.setStyle(Paint.Style.FILL);

        pinPaint.setColor(Color.parseColor("#DC2626"));
        pinPaint.setStyle(Paint.Style.FILL);

        pinInnerPaint.setColor(Color.WHITE);
        pinInnerPaint.setStyle(Paint.Style.FILL);

        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
                panBy(distanceX, distanceY);
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                double[] ll = screenPxToLatLon(e.getX(), e.getY());
                if (tapListener != null) {
                    tapListener.onMapTap(ll[0], ll[1]);
                }
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                double[] ll = screenPxToLatLon(e.getX(), e.getY());
                centerLat = ll[0];
                centerLon = ll[1];
                zoomIn();
                return true;
            }
        });

        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            private float accum = 1f;

            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                accum *= detector.getScaleFactor();
                if (accum > 1.35f) {
                    accum = 1f;
                    zoomIn();
                } else if (accum < 0.72f) {
                    accum = 1f;
                    zoomOut();
                }
                return true;
            }
        });

        setFocusable(true);
        setClickable(true);
    }

    public void setOnMapTapListener(OnMapTapListener listener) {
        this.tapListener = listener;
    }

    public void setTarget(double lat, double lon, boolean recenter) {
        this.targetLat = lat;
        this.targetLon = lon;
        this.hasTarget = true;
        if (recenter) {
            this.centerLat = lat;
            this.centerLon = lon;
        }
        invalidate();
    }

    public void setRadiusMeters(int radiusM) {
        this.radiusM = Math.max(100, Math.min(2000, radiusM));
        invalidate();
    }

    public void setPreAlert(boolean enabled, int extraDistanceM) {
        this.preAlertEnabled = enabled;
        this.preAlertDistM = Math.max(100, Math.min(2000, extraDistanceM));
        invalidate();
    }

    public void setUserLocation(double lat, double lon, float accuracyM) {
        this.userLat = lat;
        this.userLon = lon;
        this.userAccM = Math.max(5f, accuracyM);
        this.hasUser = true;
        invalidate();
    }

    public void centerOn(double lat, double lon, int newZoom) {
        this.centerLat = TileProjection.clampLat(lat);
        this.centerLon = TileProjection.wrapLon(lon);
        this.zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, newZoom));
        invalidate();
    }

    public void zoomIn() {
        if (zoom < MAX_ZOOM) {
            zoom++;
            invalidate();
        }
    }

    public void zoomOut() {
        if (zoom > MIN_ZOOM) {
            zoom--;
            invalidate();
        }
    }

    public String getCopyrightUrl() {
        return tileClient.getTileSource().getCopyrightUrl();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (getParent() != null) {
            int act = event.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
                getParent().requestDisallowInterceptTouchEvent(true);
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
            }
        }
        boolean handledScale = scaleDetector.onTouchEvent(event);
        boolean handledGest = gestureDetector.onTouchEvent(event);
        return handledScale || handledGest || super.onTouchEvent(event);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        // Acik harita arka plani (cevrimdisi iken okunabilir)
        canvas.drawColor(Color.parseColor("#E2E8F0"));

        double[] centerWorld = TileProjection.latLonToWorldPx(centerLat, centerLon, zoom);
        double halfW = w / 2.0;
        double halfH = h / 2.0;
        double topLeftWorldX = centerWorld[0] - (halfW / tileScale);
        double topLeftWorldY = centerWorld[1] - (halfH / tileScale);
        double bottomRightWorldX = centerWorld[0] + (halfW / tileScale);
        double bottomRightWorldY = centerWorld[1] + (halfH / tileScale);
        int maxTileIdx = (1 << zoom) - 1;
        int tileSize = TileProjection.TILE_SIZE;
        double scaledTile = tileSize * (double) tileScale;

        int startTileX = (int) Math.floor(topLeftWorldX / tileSize);
        int endTileX = (int) Math.floor(bottomRightWorldX / tileSize);
        int startTileY = Math.max(0, (int) Math.floor(topLeftWorldY / tileSize));
        int endTileY = Math.min(maxTileIdx, (int) Math.floor(bottomRightWorldY / tileSize));

        RectF dst = new RectF();
        for (int tx = startTileX; tx <= endTileX; tx++) {
            int wrappedX = ((tx % (maxTileIdx + 1)) + (maxTileIdx + 1)) % (maxTileIdx + 1);
            float sx = (float) ((tx * tileSize - centerWorld[0]) * tileScale + halfW);
            for (int ty = startTileY; ty <= endTileY; ty++) {
                float sy = (float) ((ty * tileSize - centerWorld[1]) * tileScale + halfH);
                dst.set(sx, sy, (float) (sx + scaledTile), (float) (sy + scaledTile));

                String key = OsmTileClient.tileKey(zoom, wrappedX, ty);
                Bitmap bm = tileClient.getFromMemory(key);
                if (bm != null && !bm.isRecycled()) {
                    canvas.drawBitmap(bm, null, dst, tilePaint);
                } else {
                    canvas.drawRect(dst, gridPaint);
                    tileClient.requestTile(zoom, wrappedX, ty, tileCallback);
                }
            }
        }

        // Kullanici konumu
        if (hasUser) {
            double[] uw = TileProjection.latLonToWorldPx(userLat, userLon, zoom);
            float ux = (float) ((uw[0] - centerWorld[0]) * tileScale + halfW);
            float uy = (float) ((uw[1] - centerWorld[1]) * tileScale + halfH);
            float accPx = (float) (TileProjection.metersToPixels(userAccM, userLat, zoom) * tileScale);
            canvas.drawCircle(ux, uy, Math.max(density * 10f, Math.min(accPx, w * 0.6f)), userHaloPaint);
            canvas.drawCircle(ux, uy, density * 5.5f, pinInnerPaint);
            canvas.drawCircle(ux, uy, density * 4.2f, userDotPaint);
        }

        // Hedef pini ve cemberler
        if (hasTarget) {
            double[] tw = TileProjection.latLonToWorldPx(targetLat, targetLon, zoom);
            float tx = (float) ((tw[0] - centerWorld[0]) * tileScale + halfW);
            float ty = (float) ((tw[1] - centerWorld[1]) * tileScale + halfH);

            if (preAlertEnabled) {
                // On uyari esigi R + X oldugundan cember toplam mesafe uzerinden cizilir.
                float prePx = (float) (TileProjection.metersToPixels(radiusM + preAlertDistM, targetLat, zoom) * tileScale);
                canvas.drawCircle(tx, ty, prePx, preAlertStrokePaint);
            }

            float radPx = (float) (TileProjection.metersToPixels(radiusM, targetLat, zoom) * tileScale);
            canvas.drawCircle(tx, ty, radPx, radiusFillPaint);
            canvas.drawCircle(tx, ty, radPx, radiusStrokePaint);

            drawPin(canvas, tx, ty);
        }
    }

    private void drawPin(Canvas canvas, float cx, float cy) {
        float r = density * 10f;
        Path path = new Path();
        path.moveTo(cx, cy);
        path.lineTo(cx - r * 0.78f, cy - r * 1.45f);
        path.lineTo(cx + r * 0.78f, cy - r * 1.45f);
        path.close();
        canvas.drawPath(path, pinPaint);
        canvas.drawCircle(cx, cy - r * 1.8f, r, pinPaint);
        canvas.drawCircle(cx, cy - r * 1.8f, r * 0.42f, pinInnerPaint);
    }

    private void panBy(float dx, float dy) {
        double[] centerWorld = TileProjection.latLonToWorldPx(centerLat, centerLon, zoom);
        double[] next = TileProjection.worldPxToLatLon(
                centerWorld[0] + dx / tileScale,
                centerWorld[1] + dy / tileScale,
                zoom);
        centerLat = next[0];
        centerLon = next[1];
        invalidate();
    }

    private double[] screenPxToLatLon(float sx, float sy) {
        double[] centerWorld = TileProjection.latLonToWorldPx(centerLat, centerLon, zoom);
        double wx = centerWorld[0] + (sx - getWidth() / 2.0) / tileScale;
        double wy = centerWorld[1] + (sy - getHeight() / 2.0) / tileScale;
        return TileProjection.worldPxToLatLon(wx, wy, zoom);
    }

    @Override
    protected void onDetachedFromWindow() {
        tileClient.shutdown();
        super.onDetachedFromWindow();
    }
}

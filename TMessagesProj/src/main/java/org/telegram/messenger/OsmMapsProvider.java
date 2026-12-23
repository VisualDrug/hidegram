package org.telegram.messenger;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;

import androidx.core.content.ContextCompat;
import androidx.core.util.Consumer;

import org.osmdroid.api.IGeoPoint;
import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;
import org.osmdroid.events.MapListener;
import org.osmdroid.events.ScrollEvent;
import org.osmdroid.events.ZoomEvent;
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase;
import org.osmdroid.tileprovider.tilesource.TileSourcePolicy;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.util.TileSystem;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.CopyrightOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polygon;
import org.osmdroid.views.overlay.TilesOverlay;
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider;
import org.osmdroid.views.overlay.mylocation.IMyLocationProvider;
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * hidegram: maps on OpenStreetMap through osmdroid instead of Google Maps.
 * Tiles come from tile.openstreetmap.org over HTTPS, only while a map is on screen, with a User-Agent that names the app
 * and nothing else. The tile cache is app-private (cache/osmdroid) and is wiped by CacheWiper.
 * Satellite and hybrid map types do not exist here: they show the normal map.
 */
public class OsmMapsProvider implements IMapsProvider {

    private static final String USER_AGENT = "hidegram";
    /** Google's zoom range, which the screens are written for ("max - 4" etc.); OSM tiles stop at 19. */
    private static final float REPORTED_MAX_ZOOM = 21f;
    private static final double TILE_MAX_ZOOM = 19;
    private static final double MIN_ZOOM = 2;

    static final OnlineTileSourceBase TILES = new XYTileSource("OpenStreetMap", 0, 19, 256, ".png",
            new String[]{"https://tile.openstreetmap.org/"}, "© OpenStreetMap contributors",
            new TileSourcePolicy(2, TileSourcePolicy.FLAG_NO_BULK | TileSourcePolicy.FLAG_NO_PREVENTIVE
                    | TileSourcePolicy.FLAG_USER_AGENT_MEANINGFUL | TileSourcePolicy.FLAG_USER_AGENT_NORMALIZED));

    private static boolean configured;

    /** Where osmdroid keeps its tile cache: app-private, outside the media folders isInternalUri allows. */
    public static File tileCacheDir(Context context) {
        return new File(context.getCacheDir(), "osmdroid");
    }

    private static void configure(Context context) {
        if (configured) {
            return;
        }
        configured = true;
        IConfigurationProvider config = Configuration.getInstance();
        File base = tileCacheDir(context);
        config.setOsmdroidBasePath(base);
        config.setOsmdroidTileCache(new File(base, "tiles"));
        config.setUserAgentValue(USER_AGENT);
        config.setTileFileSystemCacheMaxBytes(64L * 1024 * 1024);
        config.setTileFileSystemCacheTrimBytes(48L * 1024 * 1024);
        config.setDebugMode(false);
        config.setDebugTileProviders(false);
    }

    @Override
    public void initializeMaps(Context context) {
        configure(context.getApplicationContext());
    }

    @Override
    public IMapView onCreateMapView(Context context) {
        configure(context.getApplicationContext());
        return new OsmMapView(context);
    }

    @Override
    public IMarkerOptions onCreateMarkerOptions() {
        return new OsmMarkerOptions();
    }

    @Override
    public ICircleOptions onCreateCircleOptions() {
        return new OsmCircleOptions();
    }

    @Override
    public ILatLngBoundsBuilder onCreateLatLngBoundsBuilder() {
        return new OsmLatLngBoundsBuilder();
    }

    @Override
    public ICameraUpdate newCameraUpdateLatLng(LatLng latLng) {
        return new OsmCameraUpdate(latLng, null, null, 0);
    }

    @Override
    public ICameraUpdate newCameraUpdateLatLngZoom(LatLng latLng, float zoom) {
        return new OsmCameraUpdate(latLng, zoom, null, 0);
    }

    @Override
    public ICameraUpdate newCameraUpdateLatLngBounds(ILatLngBounds bounds, int padding) {
        return new OsmCameraUpdate(null, null, (OsmLatLngBounds) bounds, padding);
    }

    /** Google style JSON cannot be applied to raster tiles: any style means "dark", drawn by inverting the tiles. */
    @Override
    public IMapStyleOptions loadRawResourceStyle(Context context, int resId) {
        return new OsmMapStyleOptions();
    }

    @Override
    public String getMapsAppPackageName() {
        return "com.google.android.apps.maps";
    }

    @Override
    public int getInstallMapsString() {
        return R.string.InstallGoogleMaps;
    }

    // ---- mercator helpers (screen pixels at a zoom, same tile size as the map view) ----

    private static double worldSize(double zoom) {
        return TileSystem.getTileSize() * Math.pow(2, zoom);
    }

    private static double[] toPixels(double lat, double lon, double zoom) {
        double size = worldSize(zoom);
        lat = Math.max(-85.05112878, Math.min(85.05112878, lat));
        double sin = Math.sin(Math.toRadians(lat));
        double x = (lon + 180) / 360 * size;
        double y = (0.5 - Math.log((1 + sin) / (1 - sin)) / (4 * Math.PI)) * size;
        return new double[]{x, y};
    }

    private static LatLng fromPixels(double x, double y, double zoom) {
        double size = worldSize(zoom);
        double lon = x / size * 360 - 180;
        double n = Math.PI - 2 * Math.PI * y / size;
        double lat = Math.toDegrees(Math.atan(Math.sinh(n)));
        return new LatLng(lat, lon);
    }

    private static GeoPoint geo(LatLng latLng) {
        return new GeoPoint(latLng.latitude, latLng.longitude);
    }

    private static LatLng latLng(IGeoPoint p) {
        return new LatLng(p.getLatitude(), p.getLongitude());
    }

    public final static class OsmMapImpl implements IMap {
        private final OsmMapView view;
        private final MapView map;
        private int padLeft, padTop, padRight, padBottom;
        private Runnable onCameraIdle, onCameraMove;
        private OnCameraMoveStartedListener onMoveStarted;
        private OnMarkerClickListener markerClickListener;
        private Consumer<Location> myLocationListener;
        private MyLocationNewOverlay myLocationOverlay;
        private final CopyrightOverlay copyright;
        /** The camera animation that runs now; null when none, or when a gesture stopped it. */
        private Object animation;
        private int paddingVersion;
        private boolean recentering;
        private Runnable beforeLayout;
        private final Runnable idleRunnable = () -> {
            if (onCameraIdle != null) {
                onCameraIdle.run();
            }
        };

        private OsmMapImpl(OsmMapView view) {
            this.view = view;
            this.map = view.mapView;
            copyright = new CopyrightOverlay(map.getContext());
            copyright.setTextSize(10);
            copyright.setAlignBottom(true);
            copyright.setAlignRight(true);
            map.getOverlays().add(copyright);
            map.addMapListener(new MapListener() {
                @Override
                public boolean onScroll(ScrollEvent event) {
                    onCameraChanged();
                    return false;
                }

                @Override
                public boolean onZoom(ZoomEvent event) {
                    onCameraChanged();
                    return false;
                }
            });
            view.gestureStarted = () -> {
                // osmdroid keeps animating under the finger: the map would go back to the animation's target
                stopCamera();
                if (onMoveStarted != null) {
                    onMoveStarted.onCameraMoveStarted(OnCameraMoveStartedListener.REASON_GESTURE);
                }
            };
        }

        private void onCameraChanged() {
            if (onCameraMove != null) {
                onCameraMove.run();
            }
            if (recentering) {
                return; // the target is the same
            }
            map.removeCallbacks(idleRunnable);
            map.postDelayed(idleRunnable, 250);
        }

        private void stopCamera() {
            animation = null;
            map.getController().stopAnimation(false);
        }

        @Override
        public void setMapType(int mapType) {
            // OSM has only the normal map
        }

        /** Map center that puts the target in the middle of the padded area, at the given zoom. */
        private GeoPoint centerFor(LatLng target, double zoom) {
            double[] p = toPixels(target.latitude, target.longitude, zoom);
            double dx = (padRight - padLeft) / 2.0;
            double dy = (padBottom - padTop) / 2.0;
            return geo(fromPixels(p[0] + dx, p[1] + dy, zoom));
        }

        private double clampZoom(double zoom) {
            return Math.max(MIN_ZOOM, Math.min(TILE_MAX_ZOOM, zoom));
        }

        /** Resolves an update to {center, zoom} for this view; null when the view has no size yet. */
        private Object[] resolve(OsmCameraUpdate u) {
            if (u.bounds != null) {
                int w = map.getWidth() - padLeft - padRight - 2 * u.padding;
                int h = map.getHeight() - padTop - padBottom - 2 * u.padding;
                if (w <= 0 || h <= 0) {
                    return null;
                }
                OsmLatLngBounds b = u.bounds;
                double zoom = TILE_MAX_ZOOM - 2;
                if (b.north - b.south > 1e-7 || b.east - b.west > 1e-7) {
                    double[] ne = toPixels(b.north, b.east, 0);
                    double[] sw = toPixels(b.south, b.west, 0);
                    double spanX = Math.abs(ne[0] - sw[0]);
                    double spanY = Math.abs(sw[1] - ne[1]);
                    double zx = spanX > 0 ? Math.log(w / spanX) / Math.log(2) : TILE_MAX_ZOOM;
                    double zy = spanY > 0 ? Math.log(h / spanY) / Math.log(2) : TILE_MAX_ZOOM;
                    zoom = Math.min(zx, zy);
                }
                zoom = clampZoom(zoom);
                return new Object[]{centerFor(b.getCenter(), zoom), zoom};
            }
            double zoom = clampZoom(u.zoom != null ? u.zoom : map.getZoomLevelDouble());
            return new Object[]{centerFor(u.target, zoom), zoom};
        }

        private void apply(ICameraUpdate update, boolean animated, long duration, ICancelableCallback callback) {
            OsmCameraUpdate u = (OsmCameraUpdate) update;
            if (!map.isLayoutOccurred()) {
                // the center depends on the padding and the size, both are known after the layout; the last update wins
                if (u.zoom != null) {
                    map.getController().setZoom(clampZoom(u.zoom));
                }
                if (beforeLayout == null) {
                    map.addOnFirstLayoutListener((v, left, top, right, bottom) -> map.post(() -> {
                        Runnable pending = beforeLayout;
                        beforeLayout = null;
                        pending.run();
                    }));
                }
                beforeLayout = () -> apply(update, animated, duration, callback);
                return;
            }
            Object[] r = resolve(u);
            if (r == null) {
                map.post(() -> apply(update, animated, duration, callback));
                return;
            }
            GeoPoint center = (GeoPoint) r[0];
            double zoom = (Double) r[1];
            stopCamera();
            if (onMoveStarted != null) {
                onMoveStarted.onCameraMoveStarted(OnCameraMoveStartedListener.REASON_DEVELOPER_ANIMATION);
            }
            if (animated) {
                final Object current = animation = new Object();
                final int startPadding = paddingVersion;
                map.getController().animateTo(center, zoom, duration);
                map.postDelayed(() -> {
                    if (animation == current) {
                        animation = null;
                        Object[] end = startPadding != paddingVersion ? resolve(u) : null;
                        if (end != null) {
                            map.getController().setCenter((GeoPoint) end[0]);
                        }
                    }
                    if (callback != null) {
                        callback.onFinish();
                    }
                }, duration + 50); // after the animator's last frame
            } else {
                map.getController().setZoom(zoom);
                map.getController().setCenter(center);
                if (callback != null) {
                    callback.onFinish();
                }
            }
        }

        @Override
        public void animateCamera(ICameraUpdate update) {
            apply(update, true, 400, null);
        }

        @Override
        public void animateCamera(ICameraUpdate update, ICancelableCallback callback) {
            apply(update, true, 400, callback);
        }

        @Override
        public void animateCamera(ICameraUpdate update, int duration, ICancelableCallback callback) {
            apply(update, true, Math.max(1, duration), callback);
        }

        @Override
        public void moveCamera(ICameraUpdate update) {
            apply(update, false, 0, null);
        }

        @Override
        public float getMaxZoomLevel() {
            return REPORTED_MAX_ZOOM;
        }

        @Override
        public float getMinZoomLevel() {
            return (float) MIN_ZOOM;
        }

        @SuppressLint("MissingPermission")
        @Override
        public void setMyLocationEnabled(boolean enabled) {
            if (enabled) {
                if (myLocationOverlay == null) {
                    GpsMyLocationProvider provider = new GpsMyLocationProvider(map.getContext());
                    myLocationOverlay = new MyLocationNewOverlay(provider, map) {
                        @Override
                        public void onLocationChanged(Location location, IMyLocationProvider source) {
                            super.onLocationChanged(location, source);
                            if (location != null && myLocationListener != null) {
                                final Location copy = new Location(location);
                                AndroidUtilities.runOnUIThread(() -> {
                                    if (myLocationListener != null) {
                                        myLocationListener.accept(copy);
                                    }
                                });
                            }
                        }
                    };
                    myLocationOverlay.setDrawAccuracyEnabled(true);
                    map.getOverlays().add(myLocationOverlay);
                }
                myLocationOverlay.enableMyLocation();
            } else if (myLocationOverlay != null) {
                myLocationOverlay.disableMyLocation();
                map.getOverlays().remove(myLocationOverlay);
                myLocationOverlay = null;
            }
            map.invalidate();
        }

        @Override
        public IUISettings getUiSettings() {
            return new IUISettings() {
                @Override
                public void setZoomControlsEnabled(boolean enabled) {
                    map.getZoomController().setVisibility(enabled
                            ? CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT
                            : CustomZoomButtonsController.Visibility.NEVER);
                }

                @Override
                public void setMyLocationButtonEnabled(boolean enabled) {
                    // the screens draw their own button
                }

                @Override
                public void setCompassEnabled(boolean enabled) {
                    // no rotation gestures, so no compass
                }
            };
        }

        @Override
        public void setOnCameraIdleListener(Runnable callback) {
            onCameraIdle = callback;
        }

        @Override
        public void setOnCameraMoveStartedListener(OnCameraMoveStartedListener listener) {
            onMoveStarted = listener;
        }

        @Override
        public CameraPosition getCameraPosition() {
            double zoom = map.getZoomLevelDouble();
            IGeoPoint c = map.getMapCenter();
            double[] p = toPixels(c.getLatitude(), c.getLongitude(), zoom);
            double dx = (padRight - padLeft) / 2.0;
            double dy = (padBottom - padTop) / 2.0;
            return new CameraPosition(fromPixels(p[0] - dx, p[1] - dy, zoom), (float) zoom);
        }

        @Override
        public void setOnMapLoadedCallback(Runnable callback) {
            map.post(callback);
        }

        @Override
        public IProjection getProjection() {
            final org.osmdroid.views.Projection projection = map.getProjection();
            return latLng -> projection.toPixels(geo(latLng), new Point());
        }

        /** Like Google's: the camera target stays the same and moves to the middle of the new padded area. */
        @Override
        public void setPadding(int left, int top, int right, int bottom) {
            boolean moved = right - left != padRight - padLeft || bottom - top != padBottom - padTop;
            LatLng target = moved && animation == null && map.isLayoutOccurred() ? getCameraPosition().target : null;
            if (moved) {
                paddingVersion++;
            }
            padLeft = left;
            padTop = top;
            padRight = right;
            padBottom = bottom;
            copyright.setOffset(right + AndroidUtilities.dp(4), bottom + AndroidUtilities.dp(2));
            if (target != null) {
                map.getController().stopPanning(); // a fling counts from the old center
                recentering = true;
                map.getController().setCenter(centerFor(target, map.getZoomLevelDouble()));
                recentering = false;
            }
            map.invalidate();
        }

        @Override
        public void setMapStyle(IMapStyleOptions style) {
            map.getOverlayManager().getTilesOverlay().setColorFilter(style == null ? null : TilesOverlay.INVERT_COLORS);
            map.invalidate();
        }

        @Override
        public IMarker addMarker(IMarkerOptions markerOptions) {
            OsmMarkerOptions o = (OsmMarkerOptions) markerOptions;
            Marker marker = new Marker(map);
            marker.setInfoWindow((org.osmdroid.views.overlay.infowindow.MarkerInfoWindow) null);
            if (o.position != null) {
                marker.setPosition(geo(o.position));
            }
            marker.setAnchor(o.anchorU, o.anchorV);
            marker.setFlat(o.flat);
            if (o.title != null) {
                marker.setTitle(o.title);
            }
            if (o.snippet != null) {
                marker.setSnippet(o.snippet);
            }
            OsmMarker abs = new OsmMarker(marker);
            if (o.bitmap != null) {
                abs.setIcon(o.bitmap);
            } else if (o.resId != 0) {
                abs.setIcon(o.resId);
            }
            marker.setOnMarkerClickListener((m, mapView) -> markerClickListener != null && markerClickListener.onClick(abs));
            map.getOverlays().add(marker);
            map.invalidate();
            return abs;
        }

        @Override
        public void setOnMyLocationChangeListener(Consumer<Location> callback) {
            myLocationListener = callback;
        }

        @Override
        public void setOnMarkerClickListener(OnMarkerClickListener listener) {
            markerClickListener = listener;
        }

        @Override
        public void setOnCameraMoveListener(Runnable callback) {
            onCameraMove = callback;
        }

        @Override
        public ICircle addCircle(ICircleOptions circleOptions) {
            OsmCircleOptions o = (OsmCircleOptions) circleOptions;
            Polygon polygon = new Polygon(map);
            polygon.setInfoWindow((org.osmdroid.views.overlay.infowindow.InfoWindow) null);
            OsmCircle abs = new OsmCircle(polygon, o.center, o.radius);
            polygon.getFillPaint().setColor(o.fillColor);
            Paint outline = polygon.getOutlinePaint();
            outline.setColor(o.strokeColor);
            outline.setStrokeWidth(o.strokeWidth);
            if (o.dashes != null) {
                outline.setPathEffect(new DashPathEffect(o.dashes, 0));
            }
            map.getOverlays().add(0, polygon); // under the markers
            map.invalidate();
            return abs;
        }

        public final class OsmMarker implements IMarker {
            private final Marker marker;
            private Object tag;

            private OsmMarker(Marker marker) {
                this.marker = marker;
            }

            @Override
            public Object getTag() {
                return tag;
            }

            @Override
            public void setTag(Object tag) {
                this.tag = tag;
            }

            @Override
            public LatLng getPosition() {
                return latLng(marker.getPosition());
            }

            @Override
            public void setPosition(LatLng latLng) {
                marker.setPosition(geo(latLng));
                map.invalidate();
            }

            @Override
            public void setRotation(float rotation) {
                marker.setRotation(-rotation); // Google: clockwise, osmdroid: counter-clockwise
                map.invalidate();
            }

            @Override
            public void setIcon(Bitmap bitmap) {
                marker.setIcon(new BitmapDrawable(map.getResources(), bitmap));
                map.invalidate();
            }

            @Override
            public void setIcon(int resId) {
                Drawable d = ContextCompat.getDrawable(map.getContext(), resId);
                if (d != null) {
                    marker.setIcon(d);
                    map.invalidate();
                }
            }

            @Override
            public void remove() {
                map.getOverlays().remove(marker);
                map.invalidate();
            }
        }

        public final class OsmCircle implements ICircle {
            private final Polygon polygon;
            private LatLng center;
            private double radius;

            private OsmCircle(Polygon polygon, LatLng center, double radius) {
                this.polygon = polygon;
                this.center = center;
                this.radius = radius;
                update();
            }

            private void update() {
                if (center != null) {
                    polygon.setPoints(Polygon.pointsAsCircle(geo(center), Math.max(1, radius)));
                    map.invalidate();
                }
            }

            @Override
            public void setStrokeColor(int color) {
                polygon.getOutlinePaint().setColor(color);
                map.invalidate();
            }

            @Override
            public void setFillColor(int color) {
                polygon.getFillPaint().setColor(color);
                map.invalidate();
            }

            @Override
            public void setRadius(double radius) {
                this.radius = radius;
                update();
            }

            @Override
            public double getRadius() {
                return radius;
            }

            @Override
            public void setCenter(LatLng latLng) {
                center = latLng;
                update();
            }

            @Override
            public void remove() {
                map.getOverlays().remove(polygon);
                map.invalidate();
            }
        }
    }

    public final static class OsmMarkerOptions implements IMarkerOptions {
        private LatLng position;
        private Bitmap bitmap;
        private int resId;
        private float anchorU = 0.5f, anchorV = 1f;
        private String title, snippet;
        private boolean flat;

        @Override
        public IMarkerOptions position(LatLng latLng) {
            position = latLng;
            return this;
        }

        @Override
        public IMarkerOptions icon(Bitmap bitmap) {
            this.bitmap = bitmap;
            return this;
        }

        @Override
        public IMarkerOptions icon(int resId) {
            this.resId = resId;
            return this;
        }

        @Override
        public IMarkerOptions anchor(float u, float v) {
            anchorU = u;
            anchorV = v;
            return this;
        }

        @Override
        public IMarkerOptions title(String title) {
            this.title = title;
            return this;
        }

        @Override
        public IMarkerOptions snippet(String snippet) {
            this.snippet = snippet;
            return this;
        }

        @Override
        public IMarkerOptions flat(boolean flat) {
            this.flat = flat;
            return this;
        }
    }

    public final static class OsmCircleOptions implements ICircleOptions {
        private LatLng center;
        private double radius;
        private int strokeColor = 0xff000000, fillColor;
        private int strokeWidth = 2;
        private float[] dashes;

        @Override
        public ICircleOptions center(LatLng latLng) {
            center = latLng;
            return this;
        }

        @Override
        public ICircleOptions radius(double radius) {
            this.radius = radius;
            return this;
        }

        @Override
        public ICircleOptions strokeColor(int color) {
            strokeColor = color;
            return this;
        }

        @Override
        public ICircleOptions fillColor(int color) {
            fillColor = color;
            return this;
        }

        @Override
        public ICircleOptions strokePattern(List<PatternItem> patternItems) {
            List<Float> parts = new ArrayList<>();
            for (PatternItem item : patternItems) {
                if (item instanceof PatternItem.Dash) {
                    parts.add((float) ((PatternItem.Dash) item).length);
                } else if (item instanceof PatternItem.Gap) {
                    parts.add((float) ((PatternItem.Gap) item).length);
                }
            }
            if (parts.size() >= 2 && parts.size() % 2 == 0) {
                dashes = new float[parts.size()];
                for (int i = 0; i < dashes.length; i++) {
                    dashes[i] = parts.get(i);
                }
            }
            return this;
        }

        @Override
        public ICircleOptions strokeWidth(int width) {
            strokeWidth = width;
            return this;
        }
    }

    public final static class OsmLatLngBoundsBuilder implements ILatLngBoundsBuilder {
        private double north = -90, south = 90, east = -180, west = 180;
        private boolean any;

        @Override
        public ILatLngBoundsBuilder include(LatLng latLng) {
            any = true;
            north = Math.max(north, latLng.latitude);
            south = Math.min(south, latLng.latitude);
            east = Math.max(east, latLng.longitude);
            west = Math.min(west, latLng.longitude);
            return this;
        }

        @Override
        public ILatLngBounds build() {
            if (!any) {
                return new OsmLatLngBounds(0, 0, 0, 0);
            }
            return new OsmLatLngBounds(north, south, east, west);
        }
    }

    public final static class OsmLatLngBounds implements ILatLngBounds {
        final double north, south, east, west;

        private OsmLatLngBounds(double north, double south, double east, double west) {
            this.north = north;
            this.south = south;
            this.east = east;
            this.west = west;
        }

        @Override
        public LatLng getCenter() {
            return new LatLng((north + south) / 2, (east + west) / 2);
        }
    }

    public final static class OsmCameraUpdate implements ICameraUpdate {
        final LatLng target;
        final Double zoom;
        final OsmLatLngBounds bounds;
        final int padding;

        private OsmCameraUpdate(LatLng target, Float zoom, OsmLatLngBounds bounds, int padding) {
            this.target = target;
            this.zoom = zoom == null ? null : (double) zoom;
            this.bounds = bounds;
            this.padding = padding;
        }
    }

    public final static class OsmMapStyleOptions implements IMapStyleOptions {
    }

    public final static class OsmMapView implements IMapView {
        private final MapView mapView;
        private ITouchInterceptor dispatchInterceptor;
        private ITouchInterceptor interceptInterceptor;
        private Runnable onLayoutListener;
        private Runnable gestureStarted;
        private OsmMapImpl impl;

        private OsmMapView(Context context) {
            mapView = new MapView(context) {
                @Override
                public boolean dispatchTouchEvent(MotionEvent ev) {
                    if (ev.getActionMasked() == MotionEvent.ACTION_DOWN && gestureStarted != null) {
                        gestureStarted.run();
                    }
                    if (dispatchInterceptor != null) {
                        return dispatchInterceptor.onInterceptTouchEvent(ev, this::dispatchToMap);
                    }
                    return dispatchToMap(ev);
                }

                /**
                 * osmdroid has no child view that takes the touches, so Android calls onInterceptTouchEvent for
                 * ACTION_DOWN only. The screens need every event there: on ACTION_MOVE they learn that the user picks
                 * a point. They get it after the map has moved, so they read the camera the user sees.
                 */
                private boolean dispatchToMap(MotionEvent ev) {
                    boolean result = super.dispatchTouchEvent(ev);
                    if (interceptInterceptor != null) {
                        interceptInterceptor.onInterceptTouchEvent(ev, e -> false);
                    }
                    return result;
                }

                @Override
                protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
                    super.onLayout(changed, left, top, right, bottom);
                    if (onLayoutListener != null) {
                        onLayoutListener.run();
                    }
                }
            };
            mapView.setTileSource(TILES);
            mapView.setTilesScaledToDpi(true);
            mapView.setMultiTouchControls(true);
            mapView.setMinZoomLevel(MIN_ZOOM);
            mapView.setMaxZoomLevel(TILE_MAX_ZOOM);
            mapView.setVerticalMapRepetitionEnabled(false);
            mapView.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        }

        @Override
        public View getView() {
            return mapView;
        }

        @Override
        public void getMapAsync(Consumer<IMap> callback) {
            if (impl == null) {
                impl = new OsmMapImpl(this);
            }
            mapView.post(() -> callback.accept(impl));
        }

        @Override
        public void onResume() {
            mapView.onResume();
        }

        @Override
        public void onPause() {
            mapView.onPause();
        }

        @Override
        public void onCreate(Bundle savedInstance) {
        }

        @Override
        public void onDestroy() {
            mapView.onDetach();
        }

        @Override
        public void onLowMemory() {
        }

        @Override
        public void setOnDispatchTouchEventInterceptor(ITouchInterceptor touchInterceptor) {
            dispatchInterceptor = touchInterceptor;
        }

        @Override
        public void setOnInterceptTouchEventInterceptor(ITouchInterceptor touchInterceptor) {
            interceptInterceptor = touchInterceptor;
        }

        @Override
        public void setOnLayoutListener(Runnable callback) {
            onLayoutListener = callback;
        }
    }
}

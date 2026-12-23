package org.telegram.messenger.mod;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import androidx.core.graphics.PathParser;

import org.telegram.messenger.AndroidUtilities;

/**
 * hidegram: pictures of the pages shown before login. One tonal Material 3 shape changes its outline from
 * page to page, the picture on it cross-fades. Drawn in dp around the center of the view.
 */
public class IntroArt extends View {

    public static final int PAGES = 5;
    public static final int WIDTH = 200, HEIGHT = 150;

    private static final float RADIUS = 68;
    /** Outline of the shape on each page: number of waves and their depth. */
    private static final int[] WAVES = {12, 4, 8, 6, 10};
    private static final float[] DEPTH = {.035f, .07f, .045f, .06f, .04f};

    // 108 x 108, the launcher icon
    private static final Path CHAT = path("M38,50 H50 A11,11 0,0 1,61 61 V63 A11,11 0,0 1,50 74 H42 L35,79.5 Q32.5,81 32.5,78 V72.4 A11,11 0,0 1,27 63 V61 A11,11 0,0 1,38 50 Z");
    private static final Path HIDDEN_CHAT = path("M46,43 A12,12 0,0 1,47.33 37.5 M54.9,31.41 A12,12 0,0 1,58 31 L60.57,31 M70.55,31.27 A12,12 0,0 1,75.64 33.74 M79.99,42.43 A12,12 0,0 1,80 43 L80,45 A12,12 0,0 1,79.59 48.1 M73.5,55.67 A12,12 0,0 1,68 57"); // stroked
    // 24 x 24
    private static final Path PERSON = path("M12,12c2.21,0 4,-1.79 4,-4s-1.79,-4 -4,-4 -4,1.79 -4,4 1.79,4 4,4z M12,14c-2.67,0 -8,1.34 -8,4v1c0,0.55 0.45,1 1,1h14c0.55,0 1,-0.45 1,-1v-1c0,-2.66 -5.33,-4 -8,-4z");
    private static final Path LOCK = path("M18,8h-1V6c0,-2.76 -2.24,-5 -5,-5S7,3.24 7,6v2H6c-1.1,0 -2,0.9 -2,2v10c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2V10c0,-1.1 -0.9,-2 -2,-2z M8.9,8V6c0,-1.71 1.39,-3.1 3.1,-3.1s3.1,1.39 3.1,3.1v2z");
    private static final Path GHOST = path("M12,2C7.58,2 4,5.58 4,10v10.2c0,0.8 0.9,1.2 1.5,0.7L7.2,19.5l1.8,1.7c0.4,0.4 1,0.4 1.4,0L12,19.6l1.6,1.6c0.4,0.4 1,0.4 1.4,0l1.8,-1.7 1.7,1.4c0.6,0.5 1.5,0.1 1.5,-0.7V10C20,5.58 16.42,2 12,2z");
    private static final Path MEGAPHONE = path("M4,9c-1.1,0 -2,0.9 -2,2v2c0,1.1 0.9,2 2,2h1v3c0,0.55 0.45,1 1,1s1,-0.45 1,-1v-3h1l5,3V6L8,9H4z M15.5,12c0,-1.33 -0.58,-2.53 -1.5,-3.35v6.69c0.92,-0.81 1.5,-2.01 1.5,-3.34z M18,11v2h4v-2h-4z M16,17.61c0.96,0.71 2.21,1.65 3.2,2.39 0.4,-0.53 0.8,-1.07 1.2,-1.6 -0.99,-0.74 -2.24,-1.68 -3.2,-2.4 -0.4,0.54 -0.8,1.08 -1.2,1.61z M20.4,5.6c-0.4,-0.53 -0.8,-1.07 -1.2,-1.6 -0.99,0.74 -2.24,1.68 -3.2,2.4 0.4,0.53 0.8,1.07 1.2,1.6 0.96,-0.72 2.21,-1.65 3.2,-2.4z");

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape = new Path();
    private float page;
    private int direction = 1;

    public IntroArt(Context context) {
        super(context);
        LOCK.setFillType(Path.FillType.EVEN_ODD);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private static Path path(String data) {
        return PathParser.createPathFromPathData(data);
    }

    /** @param page 0..PAGES-1, fractional while swiping; rtl: the next page comes from the left. */
    public void setPage(float page, boolean rtl) {
        this.page = Math.max(0, Math.min(PAGES - 1, page));
        direction = rtl ? -1 : 1;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int from = (int) page, to = Math.min(from + 1, PAGES - 1);
        final float progress = page - from;
        canvas.save();
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        canvas.scale(AndroidUtilities.density, AndroidUtilities.density);

        shape.rewind();
        for (int i = 0; i < 360; i++) {
            final double angle = Math.toRadians(i);
            final float r = RADIUS * AndroidUtilities.lerp(outline(from, angle), outline(to, angle), progress);
            final float x = (float) (r * Math.cos(angle)), y = (float) (r * Math.sin(angle));
            if (i == 0) {
                shape.moveTo(x, y);
            } else {
                shape.lineTo(x, y);
            }
        }
        shape.close();
        paint.setColor(Md3Palette.primaryContainer());
        canvas.drawPath(shape, paint);

        drawPage(canvas, from, 1f - progress, -progress);
        if (progress > 0) {
            drawPage(canvas, to, progress, 1f - progress);
        }
        canvas.restore();
    }

    private static float outline(int page, double angle) {
        return 1f + DEPTH[page] * (float) Math.cos(WAVES[page] * angle + (page == 1 ? Math.PI : 0));
    }

    private void drawPage(Canvas canvas, int page, float visibility, float shift) {
        final float alpha = Math.max(0, visibility * 2f - 1f); // one picture leaves before the other comes
        if (alpha <= 0) {
            return;
        }
        if (alpha < 1) {
            canvas.saveLayerAlpha(-WIDTH / 2f, -HEIGHT / 2f, WIDTH / 2f, HEIGHT / 2f, (int) (255 * alpha));
        } else {
            canvas.save();
        }
        canvas.translate(shift * 48 * direction, 0);
        final float scale = .8f + .2f * alpha;
        canvas.scale(scale, scale);

        final int back = Md3Palette.primaryContainer(), main = Md3Palette.onPrimaryContainer();
        final int accent = Md3Palette.primary(), onAccent = Md3Palette.onPrimary();
        switch (page) {
            case 0: // the app: its icon
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(5.5f);
                icon(canvas, HIDDEN_CHAT, 54.9f, 54.2f, 1.45f, 0, 0, main);
                paint.setStyle(Paint.Style.FILL);
                icon(canvas, CHAT, 54.9f, 54.2f, 1.45f, 0, 0, accent);
                break;
            case 1: // an account with its own lock
                icon(canvas, PERSON, 12, 12, 3.6f, -4, -4, main);
                circle(canvas, 27, 24, 23, back);
                circle(canvas, 27, 24, 19, accent);
                icon(canvas, LOCK, 12, 11.5f, .95f, 27, 24, onAccent);
                break;
            case 2: // a password field and an alarm mark
                paint.setColor(accent);
                canvas.drawRoundRect(-46, -19, 46, 19, 19, 19, paint);
                for (int i = 0; i < 4; i++) {
                    circle(canvas, -31 + i * 17, 0, 5, onAccent);
                }
                circle(canvas, 40, -20, 18, back);
                circle(canvas, 40, -20, 14, main);
                paint.setColor(back);
                canvas.drawRoundRect(38.25f, -28, 41.75f, -18.5f, 1.75f, 1.75f, paint);
                circle(canvas, 40, -14, 2, back);
                break;
            case 3: // ghost
                icon(canvas, GHOST, 12, 12, 3.7f, 0, 0, accent);
                circle(canvas, -10, -9, 5, onAccent);
                circle(canvas, 10, -9, 5, onAccent);
                break;
            case 4: // crossed out megaphone
                icon(canvas, MEGAPHONE, 12, 12, 3.5f, 0, 0, main);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(back);
                paint.setStrokeWidth(12);
                canvas.drawLine(-31, -31, 31, 31, paint);
                paint.setColor(accent);
                paint.setStrokeWidth(5);
                canvas.drawLine(-31, -31, 31, 31, paint);
                paint.setStyle(Paint.Style.FILL);
                break;
        }
        canvas.restore();
    }

    private void circle(Canvas canvas, float x, float y, float radius, int color) {
        paint.setColor(color);
        canvas.drawCircle(x, y, radius, paint);
    }

    /** Draws the path so that its point (px, py) lands on (x, y). */
    private void icon(Canvas canvas, Path path, float px, float py, float scale, float x, float y, int color) {
        paint.setColor(color);
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(scale, scale);
        canvas.translate(-px, -py);
        canvas.drawPath(path, paint);
        canvas.restore();
    }
}

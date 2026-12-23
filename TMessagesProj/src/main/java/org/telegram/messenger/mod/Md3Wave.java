package org.telegram.messenger.mod;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import android.os.SystemClock;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LiteMode;

/**
 * hidegram: the wavy part of a playback bar. The wave runs while something plays and settles into a straight line on
 * pause and while the user drags. Sizes follow the Material 3 wavy progress indicator.
 */
public final class Md3Wave {

    public static final int TRACK = 4, GAP = 6, HANDLE_WIDTH = 4, HANDLE_HEIGHT = 24, HANDLE_HEIGHT_PRESSED = 32;
    private static final int WAVELENGTH = 40, AMPLITUDE = 3;
    private static final float SETTLE_MS = 300f, PERIOD_MS = 1400f;

    private final Path path = new Path();
    private boolean playing;
    private float amount, phase;
    private long lastFrame;

    public void setPlaying(boolean playing) {
        this.playing = playing;
    }

    /** Moves the wave to the current time. Returns true while another frame is needed. */
    public boolean step(boolean dragging) {
        final long now = SystemClock.elapsedRealtime();
        final long dt = Math.min(32, now - lastFrame);
        lastFrame = now;
        final boolean wavy = playing && !dragging && motionAllowed();
        amount = Math.max(0f, Math.min(1f, amount + (wavy ? dt : -dt) / SETTLE_MS));
        phase = (phase + dt / PERIOD_MS) % 1f;
        return wavy || amount > 0f;
    }

    /** Draws the played part between two x positions, round ends included. scale flattens the wave further. */
    public void draw(Canvas canvas, float from, float to, float cy, float stroke, float scale, Paint paint) {
        if (to - from < stroke) {
            return;
        }
        final Paint.Style style = paint.getStyle();
        final Paint.Cap cap = paint.getStrokeCap();
        final float width = paint.getStrokeWidth();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(stroke);
        final float start = from + stroke / 2f, end = to - stroke / 2f;
        final float amplitude = AndroidUtilities.dpf2(AMPLITUDE) * amount * scale;
        if (amplitude < 0.1f) {
            canvas.drawLine(start, cy, end, cy, paint);
        } else {
            final float step = AndroidUtilities.dpf2(2);
            path.rewind();
            path.moveTo(start, y(0, cy, amplitude));
            for (float x = start + step; x < end; x += step) {
                path.lineTo(x, y(x - start, cy, amplitude));
            }
            path.lineTo(end, y(end - start, cy, amplitude));
            canvas.drawPath(path, paint);
        }
        paint.setStyle(style);
        paint.setStrokeCap(cap);
        paint.setStrokeWidth(width);
    }

    /** The upright handle; size 0..1 lets it shrink away. */
    public static void drawHandle(Canvas canvas, float x, float cy, boolean pressed, float size, Paint paint) {
        if (size <= 0f) {
            return;
        }
        final float w = AndroidUtilities.dpf2(HANDLE_WIDTH) / 2f * size;
        final float h = AndroidUtilities.dpf2(pressed ? HANDLE_HEIGHT_PRESSED : HANDLE_HEIGHT) / 2f * size;
        canvas.drawRoundRect(x - w, cy - h, x + w, cy + h, w, w, paint);
    }

    private float y(float distance, float cy, float amplitude) {
        final double turns = distance / AndroidUtilities.dpf2(WAVELENGTH) - phase;
        return cy + amplitude * (float) Math.sin(turns * 2 * Math.PI);
    }

    private static boolean motionAllowed() {
        return !LiteMode.isPowerSaverApplied() && (Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled());
    }
}

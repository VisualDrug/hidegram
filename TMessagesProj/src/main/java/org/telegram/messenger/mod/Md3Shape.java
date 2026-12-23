package org.telegram.messenger.mod;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.SharedConfig;

/**
 * safegram: Material 3 container shape that replaces Telegram's nine-patch backgrounds (menus, sheets).
 * It keeps the nine-patch's padding, so layouts do not move, and draws a plain rounded surface
 * inside it. Color comes from the color filter the callers already set (MULTIPLY over white).
 * Also the one place for the Material 3 Expressive shapes, spacing and type, in dp: tune the look here.
 */
public class Md3Shape extends Drawable {

    // grouped settings cards
    public static final int GROUP_OUTER = 20, SCREEN_MARGIN = 16;
    /** Between two cards, and the header line that sits above a card. */
    public static final int CARD_SPACING = 16, HEADER_ROW = 32;
    public static final int SETTING_ICON = 40, SETTING_ROW = 54, SETTING_ROW_TWO_LINES = 64;
    // controls
    public static final int FAB = 20, FIELD = 12, TOP_PANEL = 20;
    // type
    public static final int CHAT_NAME = 16, CHAT_PREVIEW = 14, SETTING_TITLE = 16, SETTING_SUBTITLE = 13, SETTING_VALUE = 14;

    private static final int BUBBLE = 22, STOCK_BUBBLE = 17;

    /** Bubble corner: the expressive radius while the user keeps the stock setting, else what the user chose. */
    public static int bubbleRadius() {
        return SharedConfig.bubbleRadius == STOCK_BUBBLE && ModTheme.isMd3() ? BUBBLE : SharedConfig.bubbleRadius;
    }

    private final Drawable base;
    private final float topRadius, bottomRadius;
    private final boolean dragHandle;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect padding = new Rect();
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private final float[] radii = new float[8];
    private int alpha = 255;

    public Md3Shape(Drawable base, float topRadiusDp, float bottomRadiusDp, boolean dragHandle) {
        this.base = base;
        this.topRadius = AndroidUtilities.dp(topRadiusDp);
        this.bottomRadius = AndroidUtilities.dp(bottomRadiusDp);
        this.dragHandle = dragHandle;
        paint.setColor(0xFFFFFFFF);
        if (base != null) {
            base.getPadding(padding);
        }
    }

    @Override
    public boolean getPadding(@NonNull Rect out) {
        out.set(padding);
        return padding.left != 0 || padding.top != 0 || padding.right != 0 || padding.bottom != 0;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect b = getBounds();
        rect.set(b.left + padding.left, b.top + padding.top, b.right - padding.right, b.bottom - padding.bottom);
        radii[0] = radii[1] = radii[2] = radii[3] = topRadius;
        radii[4] = radii[5] = radii[6] = radii[7] = bottomRadius;
        path.rewind();
        path.addRoundRect(rect, radii, Path.Direction.CW);
        paint.setAlpha(alpha);
        canvas.drawPath(path, paint);
        if (dragHandle) {
            // MD3 drag handle: 32x4dp, onSurfaceVariant at 40%
            handlePaint.setColor(Md3Palette.onSurfaceVariant());
            handlePaint.setAlpha((int) (alpha * 0.4f));
            float cx = rect.centerX(), top = rect.top + AndroidUtilities.dp(8);
            float hw = AndroidUtilities.dp(16), h = AndroidUtilities.dp(4);
            canvas.drawRoundRect(cx - hw, top, cx + hw, top + h, h / 2f, h / 2f, handlePaint);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = alpha;
        invalidateSelf();
    }

    @Override
    public int getAlpha() {
        return alpha;
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
        invalidateSelf();
    }

    @Nullable
    @Override
    public ColorFilter getColorFilter() {
        return paint.getColorFilter();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    /** Wraps base when the MD3 look is on, otherwise returns base unchanged. */
    public static Drawable wrap(Drawable base, float topRadiusDp, float bottomRadiusDp, boolean dragHandle) {
        if (!ModTheme.isMd3()) {
            return base;
        }
        return new Md3Shape(base, topRadiusDp, bottomRadiusDp, dragHandle);
    }
}

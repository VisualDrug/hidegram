package org.telegram.messenger.mod;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalRecyclerView;

/**
 * MD3 Expressive "segmented" settings list: every row is its own tile, 2dp apart, and a group of rows
 * has large outer corners and small inner ones. Headers and info texts sit outside the tiles.
 */
public final class Md3SegmentedList extends RecyclerView.ItemDecoration {

    private static final int SIDE = 16, GAP = 2, OUTER = 24, INNER = 4;

    private final UniversalAdapter adapter;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final float[] radii = new float[8];

    private Md3SegmentedList(UniversalAdapter adapter) {
        this.adapter = adapter;
    }

    /** Replaces the list's section cards with segmented tiles. Call after the fragment's list is created. */
    public static void apply(UniversalRecyclerView list) {
        if (ModTheme.isMd3()) { // the same cards, headers and footers as on the other settings screens
            list.setSections();
            list.setSectionsDrawBackground(true);
            return;
        }
        list.adapter.setApplyBackground(false); // the tiles are the background; cells stay transparent
        list.adapter.flatShadows = true;
        list.setSelectorRadius(dp(INNER));
        list.addItemDecoration(new Md3SegmentedList(list.adapter));
    }

    private boolean isTile(int position) {
        if (position < 0 || position >= adapter.getItemCount()) {
            return false;
        }
        UItem item = adapter.getItem(position);
        if (item == null) {
            return false;
        }
        switch (item.viewType) {
            case UniversalAdapter.VIEW_TYPE_HEADER:
            case UniversalAdapter.VIEW_TYPE_BLACK_HEADER:
            case UniversalAdapter.VIEW_TYPE_SHADOW:
            case UniversalAdapter.VIEW_TYPE_LARGE_SHADOW:
            case UniversalAdapter.VIEW_TYPE_CUSTOM_SHADOW:
                return false;
            default:
                return true;
        }
    }

    @Override
    public void getItemOffsets(@NonNull Rect out, @NonNull View view, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        final int position = parent.getChildAdapterPosition(view);
        // headers and info texts get the same inset, so their text lines up with the text inside the tiles
        out.left = out.right = dp(SIDE);
        if (isTile(position) && isTile(position + 1)) {
            out.bottom = dp(GAP);
        }
    }

    @Override
    public void onDraw(@NonNull Canvas canvas, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        // the screen background: the section cards this replaces used to draw it
        canvas.drawColor(ModTheme.isMd3() ? Md3Palette.surface() : Theme.getColor(Theme.key_windowBackgroundGray));
        final int color = ModTheme.isMd3() ? Md3Palette.surfaceContainer() : Theme.getColor(Theme.key_windowBackgroundWhite);
        for (int i = 0; i < parent.getChildCount(); i++) {
            final View child = parent.getChildAt(i);
            final int position = parent.getChildAdapterPosition(child);
            if (position == RecyclerView.NO_POSITION || !isTile(position)) {
                continue;
            }
            final float top = isTile(position - 1) ? dp(INNER) : dp(OUTER);
            final float bottom = isTile(position + 1) ? dp(INNER) : dp(OUTER);
            radii[0] = radii[1] = radii[2] = radii[3] = top;
            radii[4] = radii[5] = radii[6] = radii[7] = bottom;
            rect.set(child.getLeft(), child.getTop() + child.getTranslationY(), child.getRight(), child.getBottom() + child.getTranslationY());
            path.rewind();
            path.addRoundRect(rect, radii, Path.Direction.CW);
            paint.setColor(color);
            paint.setAlpha((int) (Color.alpha(color) * child.getAlpha()));
            canvas.drawPath(path, paint);
        }
    }
}

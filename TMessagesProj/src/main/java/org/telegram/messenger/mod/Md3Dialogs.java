package org.telegram.messenger.mod;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CheckBoxSquare;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.NumberPicker;

/** safegram: MD3 dialog content on the dialog grid (24dp side margins, 56dp list rows). */
public final class Md3Dialogs {

    private Md3Dialogs() {
    }

    /** A 24h time picker (hour and minute wheels) in an MD3 dialog. minutes is counted from midnight. */
    public static void showTimePicker(Context context, String title, int minutes, org.telegram.messenger.Utilities.Callback<Integer> onSave) {
        if (context == null) {
            return;
        }
        final NumberPicker hour = wheel(context, 23, minutes / 60);
        final NumberPicker minute = wheel(context, 59, minutes % 60);
        final TextView colon = new TextView(context);
        colon.setText(":");
        colon.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 24);
        colon.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        final LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER);
        row.setLayoutDirection(android.view.View.LAYOUT_DIRECTION_LTR);
        row.addView(hour, LayoutHelper.createLinear(96, LayoutHelper.WRAP_CONTENT));
        row.addView(colon, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        row.addView(minute, LayoutHelper.createLinear(96, LayoutHelper.WRAP_CONTENT));
        new AlertDialog.Builder(context)
                .setTitle(title)
                .setView(row)
                .setNegativeButton(LocaleController.getString(org.telegram.messenger.R.string.Cancel), null)
                .setPositiveButton(LocaleController.getString(org.telegram.messenger.R.string.Save), (d, w) -> onSave.run(hour.getValue() * 60 + minute.getValue()))
                .show();
    }

    private static NumberPicker wheel(Context context, int max, int value) {
        final NumberPicker picker = new NumberPicker(context);
        picker.setMinValue(0);
        picker.setMaxValue(max);
        picker.setValue(value);
        picker.setFormatter(v -> String.format(java.util.Locale.US, "%02d", v));
        return picker;
    }

    /**
     * A dialog with a checkbox list: 56dp rows, the 18dp checkbox 24dp from the start, the label 16dp after it,
     * both centered on the row. onSave gets the new states; Cancel changes nothing.
     */
    public static void showCheckList(Context context, String title, String[] labels, boolean[] checked, org.telegram.messenger.Utilities.Callback<boolean[]> onSave) {
        if (context == null) {
            return;
        }
        final boolean[] state = checked.clone();
        final LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            final FrameLayout row = new FrameLayout(context);
            row.setBackground(Theme.getSelectorDrawable(false));
            final CheckBoxSquare box = new CheckBoxSquare(context, true);
            box.setChecked(state[i], false);
            final int start = LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT;
            row.addView(box, LayoutHelper.createFrame(18, 18, start | Gravity.CENTER_VERTICAL,
                    LocaleController.isRTL ? 0 : 25, 0, LocaleController.isRTL ? 25 : 0, 0));
            final TextView label = new TextView(context);
            label.setText(labels[i]);
            label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16); // MD3 Body Large
            label.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            label.setSingleLine(true);
            label.setGravity(start | Gravity.CENTER_VERTICAL);
            row.addView(label, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, start | Gravity.CENTER_VERTICAL,
                    LocaleController.isRTL ? 24 : 60, 0, LocaleController.isRTL ? 60 : 24, 0));
            row.setOnClickListener(v -> {
                state[index] = !state[index];
                box.setChecked(state[index], true);
            });
            list.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 56));
        }
        new AlertDialog.Builder(context)
                .setTitle(title)
                .setView(list)
                .setNegativeButton(LocaleController.getString(org.telegram.messenger.R.string.Cancel), null)
                .setPositiveButton(LocaleController.getString(org.telegram.messenger.R.string.Save), (d, w) -> onSave.run(state))
                .show();
    }
}

package org.telegram.messenger.mod;

import android.app.Activity;
import android.os.Build;
import android.view.WindowManager;

import org.telegram.messenger.FileLog;

/** Hides app content in the recent apps screen (tgmod). */
public final class RecentsGuard {

    private RecentsGuard() {
    }

    public static void apply(Activity activity) {
        if (activity == null) {
            return;
        }
        boolean hide = ModConfig.get(ModConfig.HIDE_RECENTS);
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                // blank preview in recents, screenshots still allowed
                activity.setRecentsScreenshotEnabled(!hide);
            } else if (hide) {
                // older Android has no separate switch: block window capture entirely
                activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }
}

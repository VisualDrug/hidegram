package org.telegram.messenger.mod;

import android.content.Context;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.os.Build;

import androidx.core.content.pm.ShortcutManagerCompat;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.SharedConfig;

import java.util.ArrayList;
import java.util.List;

/**
 * safegram: Android keeps conversation shortcuts (chat name and photo) cached after the app drops them;
 * they show in Settings → Conversations and in the share sheet. With a passcode none are kept.
 */
public final class ModShortcuts {

    private ModShortcuts() {
    }

    /** No conversation shortcuts while a passcode is set. */
    public static boolean blocked() {
        return AccountLock.anyLocked();
    }

    /** Removes dynamic and cached (long-lived) shortcuts. */
    public static void removeAll() {
        Context ctx = ApplicationLoader.applicationContext;
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                ShortcutManager sm = ctx.getSystemService(ShortcutManager.class);
                if (sm != null) {
                    List<ShortcutInfo> list = sm.getShortcuts(ShortcutManager.FLAG_MATCH_CACHED | ShortcutManager.FLAG_MATCH_DYNAMIC);
                    ArrayList<String> ids = new ArrayList<>();
                    for (ShortcutInfo info : list) {
                        ids.add(info.getId());
                    }
                    if (!ids.isEmpty()) {
                        sm.removeLongLivedShortcuts(ids);
                    }
                }
            }
            ShortcutManagerCompat.removeAllDynamicShortcuts(ctx);
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /** At start and after each unlock: clean up what an earlier build or the time before the passcode left. */
    public static void removeIfBlocked() {
        if (blocked()) {
            removeAll();
        }
    }
}

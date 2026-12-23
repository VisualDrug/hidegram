package org.telegram.messenger.mod;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.ui.LauncherIconController;

/** Swaps the launcher entry for a neutral "Calculator" one (tgmod). */
public final class Disguise {

    private static final String ALIAS = "org.telegram.messenger.DisguiseIcon";

    private Disguise() {
    }

    public static boolean isEnabled() {
        return ModConfig.get(ModConfig.DISGUISE_ICON);
    }

    public static void setEnabled(boolean enabled) {
        ModConfig.set(ModConfig.DISGUISE_ICON, enabled);
        Context ctx = ApplicationLoader.applicationContext;
        PackageManager pm = ctx.getPackageManager();
        try {
            if (enabled) {
                pm.setComponentEnabledSetting(new ComponentName(ctx.getPackageName(), ALIAS),
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
                for (LauncherIconController.LauncherIcon icon : LauncherIconController.LauncherIcon.values()) {
                    pm.setComponentEnabledSetting(icon.getComponentName(ctx),
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
                }
            } else {
                LauncherIconController.setIcon(LauncherIconController.LauncherIcon.DEFAULT);
                pm.setComponentEnabledSetting(new ComponentName(ctx.getPackageName(), ALIAS),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }
}

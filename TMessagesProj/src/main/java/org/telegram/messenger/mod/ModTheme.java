package org.telegram.messenger.mod;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.Theme;

/**
 * safegram look: the built-in "Night" and "Day" themes are turned into Material Design 3 dark and
 * light themes whose colors come from the wallpaper (Md3Palette). They are the only night and day
 * themes, and are re-applied when the system palette changes.
 */
public final class ModTheme {

    /** Bump to select the theme again after changing it. */
    private static final int THEME_VERSION = 6;

    private ModTheme() {
    }

    /** True while one of the MD3 themes (Night = dark, Day = light) is the active one. */
    public static boolean isMd3() {
        Theme.ThemeInfo t = Theme.getActiveTheme();
        return t != null && ("Night".equals(t.name) || "Day".equals(t.name));
    }

    /**
     * MD3 for a view with its own resources provider: true unless the provider forces different colors (per-chat theme,
     * stories and other always-dark surfaces).
     */
    public static boolean isMd3(Theme.ResourcesProvider resourcesProvider) {
        if (!isMd3()) {
            return false;
        }
        if (resourcesProvider == null) {
            return true;
        }
        for (int key : PROVIDER_KEYS) {
            if (resourcesProvider.getColor(key) != Theme.getColor(key)) {
                return false;
            }
        }
        return true;
    }

    // screen background and text, plus the app bar: a profile with a peer color overrides the latter
    private static final int[] PROVIDER_KEYS = {
            Theme.key_windowBackgroundWhite, Theme.key_windowBackgroundWhiteBlackText,
            Theme.key_actionBarDefault, Theme.key_actionBarDefaultIcon, Theme.key_actionBarDefaultTitle
    };

    /** One-line list rows are 54dp high, as in the system settings; other heights are kept. */
    public static int rowDp(int stockDp) {
        return stockDp >= 48 && stockDp < 56 && isMd3() ? Md3Shape.SETTING_ROW : stockDp;
    }

    /** List side padding: Telegram's 20..23dp all become 16dp, so both edges line up in every row. */
    public static int side(int stockDp) {
        return stockDp >= 20 && stockDp <= 23 && isMd3() ? 16 : stockDp;
    }

    /** Height of a row with a title and one line under it. */
    public static int twoLineRowDp(int stockDp) {
        return (stockDp == 60 || stockDp == 70) && isMd3() ? Md3Shape.SETTING_ROW_TWO_LINES : stockDp;
    }

    /** Top of the 13sp line under a row title: closer to the title than Telegram's 35dp. */
    public static int subtitleTop() {
        return isMd3() ? 33 : 35;
    }

    /** 13sp row descriptions of several lines get an 18dp line step. */
    public static void descriptionSpacing(android.widget.TextView view) {
        if (isMd3()) {
            view.setLineSpacing(org.telegram.messenger.AndroidUtilities.dpf2(2.7f), 1f);
        }
    }

    /** Size of the value at the end of a row. */
    public static int valueSize() {
        return isMd3() ? Md3Shape.SETTING_VALUE : 16;
    }

    /** Card color of grouped settings sections: a clearly raised tone on the safegram theme. */
    public static int sectionColor(Theme.ResourcesProvider resourcesProvider) {
        if (isMd3(resourcesProvider)) {
            return Md3Palette.surfaceContainerHigh();
        }
        return Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
    }

    public static void applyOnce() {
        SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences("tgmod_config", Context.MODE_PRIVATE);
        Md3Palette.reset(); // the activity is recreated when the wallpaper colors change: read them again
        int signature = Md3Palette.signature();
        boolean newVersion = prefs.getInt("theme_version", 0) < THEME_VERSION;
        boolean paletteChanged = prefs.getInt("md3_signature", 0) != signature;
        try {
            Theme.ThemeInfo night = Theme.getTheme("Night");
            Theme.ThemeInfo day = Theme.getTheme("Day");
            if (night == null || day == null) {
                return;
            }
            setAccent(night, true);
            setAccent(day, false);
            // safegram: night mode means the MD3 dark theme, day mode the MD3 light one
            Theme.setCurrentNightTheme(night);
            Theme.setCurrentDayTheme(day);
            Theme.ThemeInfo active = Theme.getActiveTheme();
            // auto night mode (system by default, see Theme) decides when it is on; otherwise keep the active darkness
            Theme.ThemeInfo want = Theme.selectedAutoNightType != Theme.AUTO_NIGHT_TYPE_NONE && Theme.autoNightWantsDark() != null
                    ? (Theme.autoNightWantsDark() ? night : day)
                    : active != null && active.isDark() ? night : day;
            if (active != want || newVersion || paletteChanged) {
                Theme.applyTheme(want);
            }
            prefs.edit().putInt("theme_version", THEME_VERSION).putInt("md3_signature", signature).apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static void setAccent(Theme.ThemeInfo theme, boolean dark) {
        Theme.ThemeAccent accent = theme.themeAccentsMap.get(0);
        if (accent != null) {
            accent.accentColor = Md3Palette.role(dark, Md3Palette.ROLE_PRIMARY);
            accent.backgroundOverrideColor = Md3Palette.role(dark, Md3Palette.ROLE_SURFACE);
            theme.accentBaseColor = accent.accentColor;
        }
        theme.setCurrentAccentId(0);
    }
}

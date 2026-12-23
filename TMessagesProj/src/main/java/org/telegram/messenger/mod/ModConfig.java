package org.telegram.messenger.mod;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.ApplicationLoader;

/**
 * tgmod settings. Values are cached in memory because some of them are read
 * for every network request.
 */
public final class ModConfig {

    private static final String PREFS = "tgmod_config";

    // ads
    public static final String AD_BLOCK = "ad_block";
    // ghost mode
    public static final String GHOST_READ = "ghost_read";
    public static final String GHOST_ONLINE = "ghost_online";
    public static final String GHOST_TYPING = "ghost_typing";
    public static final String GHOST_STORIES = "ghost_stories";
    public static final String GHOST_VOICE = "ghost_voice";
    // leaks
    public static final String NO_TELEMETRY = "no_telemetry";
    public static final String NO_LINK_PREVIEW = "no_link_preview";
    public static final String STRIP_EXIF = "strip_exif";
    // protection
    public static final String NEUTRAL_NOTIFICATIONS = "neutral_notifications";
    public static final String HIDDEN_ACCOUNT_NOTIFICATIONS = "hidden_account_notifications";
    public static final String GOOGLE_PUSH = "google_push";
    public static final String HIDE_RECENTS = "hide_recents";
    public static final String LOCK_INSTANTLY = "lock_instantly";
    public static final String LOCK_ON_SCREEN_OFF = "lock_on_screen_off";
    public static final String WIPE_CACHE_ON_LOCK = "wipe_cache_on_lock";
    public static final String CONFIRM_CALLS = "confirm_calls";
    public static final String DISGUISE_ICON = "disguise_icon";
    // features
    public static final String HIDE_STORIES = "hide_stories";
    public static final String HIDE_NEWS = "hide_news";
    public static final String NO_AI = "no_ai";
    public static final String HIDE_PROMOS = "hide_promos";
    public static final String HIDE_CALLS_TAB = "hide_calls_tab";
    public static final String HIDE_CONTACTS_TAB = "hide_contacts_tab";
    public static final String HIDE_PROFILE_TAB = "hide_profile_tab";
    public static final String MESSENGER_MODE = "messenger_mode";
    public static final String PRIVATE_MODE = "private_mode";

    private static SharedPreferences prefs;
    private static final java.util.HashMap<String, Boolean> cache = new java.util.HashMap<>();

    private ModConfig() {
    }

    private static synchronized SharedPreferences prefs() {
        if (prefs == null) {
            prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        }
        return prefs;
    }

    private static boolean defaultValue(String key) {
        switch (key) {
            case AD_BLOCK:
            case NO_TELEMETRY:
            case STRIP_EXIF:
            case HIDDEN_ACCOUNT_NOTIFICATIONS:
            case LOCK_ON_SCREEN_OFF:
                return true;
            default:
                return false;
        }
    }

    public static synchronized boolean get(String key) {
        Boolean value = cache.get(key);
        if (value == null) {
            value = prefs().getBoolean(key, defaultValue(key));
            cache.put(key, value);
        }
        return value;
    }

    public static synchronized void set(String key, boolean value) {
        cache.put(key, value);
        prefs().edit().putBoolean(key, value).apply();
    }

    public static boolean isAdBlockEnabled() {
        return get(AD_BLOCK);
    }

    public static void setAdBlockEnabled(boolean enabled) {
        set(AD_BLOCK, enabled);
    }
}

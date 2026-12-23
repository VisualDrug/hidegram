package org.telegram.messenger.mod;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.lang.reflect.Method;

/**
 * Privacy-relevant defaults of a fresh install. defaultValue is private and has no Android
 * dependency, so it is read by reflection (get() needs SharedPreferences).
 */
public class ModConfigDefaultsTest {

    private static boolean def(String key) throws Exception {
        Method m = ModConfig.class.getDeclaredMethod("defaultValue", String.class);
        m.setAccessible(true);
        return (Boolean) m.invoke(null, key);
    }

    @Test
    public void protectionsOnByDefault() throws Exception {
        assertEquals(true, def(ModConfig.AD_BLOCK));
        assertEquals(true, def(ModConfig.NO_TELEMETRY));
        assertEquals(true, def(ModConfig.STRIP_EXIF));
        assertEquals(true, def(ModConfig.HIDDEN_ACCOUNT_NOTIFICATIONS));
    }

    @Test
    public void behaviourChangingOptionsOffByDefault() throws Exception {
        String[] off = {
                ModConfig.GHOST_READ, ModConfig.GHOST_ONLINE, ModConfig.GHOST_TYPING, ModConfig.GHOST_STORIES,
                ModConfig.GHOST_VOICE, ModConfig.NO_LINK_PREVIEW, ModConfig.NEUTRAL_NOTIFICATIONS,
                ModConfig.HIDE_RECENTS, ModConfig.LOCK_INSTANTLY, ModConfig.WIPE_CACHE_ON_LOCK,
                ModConfig.CONFIRM_CALLS, ModConfig.DISGUISE_ICON, "unknown_key",
        };
        for (String key : off) {
            assertEquals(key, false, def(key));
        }
    }
}

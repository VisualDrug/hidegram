package org.telegram.messenger.mod;

import android.content.Context;
import android.graphics.Color;
import android.os.Build;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.ApplicationLoader;

import java.util.HashMap;

/**
 * Material Design 3 color schemes (dark and light) for safegram.
 * On Android 12+ it is built from the system dynamic palette (Material You, from the wallpaper),
 * otherwise from the MD3 baseline scheme. Used to turn the built-in "Night" and "Day" themes into MD3 ones.
 */
public final class Md3Palette {

    // tonal palettes: tone -> color, filled lazily
    private static int[] primaryTones;   // accent1
    private static int[] secondaryTones; // accent2
    private static int[] neutralTones;   // neutral1
    private static int[] neutralVariantTones; // neutral2
    private static HashMap<String, Integer> rolesDark, rolesLight;
    private static volatile boolean early;
    /** Scheme roles in RoleIndex order, ready for onDraw: computed once per palette. */
    private static volatile int[] scheme, schemeLight;

    private static final int PRIMARY = 0, ON_PRIMARY = 1, PRIMARY_CONTAINER = 2, ON_PRIMARY_CONTAINER = 3,
            SECONDARY_CONTAINER = 4, ON_SECONDARY_CONTAINER = 5, SURFACE = 6, SURFACE_CONTAINER = 7,
            SURFACE_CONTAINER_HIGH = 8, SURFACE_CONTAINER_HIGHEST = 9, ON_SURFACE = 10, ON_SURFACE_VARIANT = 11,
            OUTLINE = 12, OUTLINE_VARIANT = 13, TERTIARY_CONTAINER = 14, ON_TERTIARY_CONTAINER = 15;

    /** Tones Android exposes for each palette, in the order of system_*_0 … system_*_1000. */
    private static final int[] SYSTEM_TONES = {100, 99, 95, 90, 80, 70, 60, 50, 40, 30, 20, 10, 0};
    private static final String[] SYSTEM_SUFFIX = {"0", "10", "50", "100", "200", "300", "400", "500", "600", "700", "800", "900", "1000"};

    // MD3 baseline (purple) palettes for Android < 12, same tone order
    private static final int[] BASE_PRIMARY = {0xFFFFFFFF, 0xFFFFFBFE, 0xFFF6EDFF, 0xFFEADDFF, 0xFFD0BCFF, 0xFFB69DF8, 0xFF9A82DB, 0xFF7F67BE, 0xFF6750A4, 0xFF4F378B, 0xFF381E72, 0xFF21005D, 0xFF000000};
    private static final int[] BASE_SECONDARY = {0xFFFFFFFF, 0xFFFFFBFE, 0xFFF6EDFF, 0xFFE8DEF8, 0xFFCCC2DC, 0xFFB0A7C0, 0xFF958DA5, 0xFF7A7289, 0xFF625B71, 0xFF4A4458, 0xFF332D41, 0xFF1D192B, 0xFF000000};
    private static final int[] BASE_NEUTRAL = {0xFFFFFFFF, 0xFFFFFBFF, 0xFFF5EFF7, 0xFFE6E0E9, 0xFFCAC5CD, 0xFFAEA9B1, 0xFF938F96, 0xFF79767D, 0xFF605D64, 0xFF48464C, 0xFF322F35, 0xFF1D1B20, 0xFF000000};
    private static final int[] BASE_NEUTRAL_VARIANT = {0xFFFFFFFF, 0xFFFFFBFE, 0xFFF5EEFA, 0xFFE7E0EC, 0xFFCAC4D0, 0xFFAEA9B4, 0xFF938F99, 0xFF79747E, 0xFF605D66, 0xFF49454F, 0xFF322F37, 0xFF1D1A22, 0xFF000000};

    private static final int[] BASE_TERTIARY = {0xFFFFFFFF, 0xFFFFFBFA, 0xFFFFECF1, 0xFFFFD8E4, 0xFFEFB8C8, 0xFFD29DAC, 0xFFB58392, 0xFF986977, 0xFF7D5260, 0xFF633B48, 0xFF492532, 0xFF31111D, 0xFF000000};

    private Md3Palette() {
    }

    private static synchronized void ensure() {
        Context ctx = ApplicationLoader.applicationContext;
        if (neutralTones != null && (!early || ctx == null)) {
            return;
        }
        int[] p = null, s = null, t = null, n = null, nv = null;
        if (Build.VERSION.SDK_INT >= 31 && ctx != null) {
            try {
                p = system(ctx, "accent1");
                s = system(ctx, "accent2");
                t = system(ctx, "accent3");
                n = system(ctx, "neutral1");
                nv = system(ctx, "neutral2");
            } catch (Exception e) {
                p = null;
            }
        }
        if (p == null) {
            p = BASE_PRIMARY;
            s = BASE_SECONDARY;
            t = BASE_TERTIARY;
            n = BASE_NEUTRAL;
            nv = BASE_NEUTRAL_VARIANT;
        }
        // everything is built in locals and published with neutralTones last: building may load Theme,
        // whose static init calls back into this class on the same thread and must not see half a palette
        int[] light = {
                tone(p, 40), tone(p, 100), vivid(tone(p, 90)), tone(p, 10),
                vivid(tone(s, 90)), tone(s, 10),
                tone(n, 98), tone(n, 94), tone(n, 92), tone(n, 90), tone(n, 10),
                tone(nv, 30), tone(nv, 50), tone(nv, 80),
                vivid(tone(t, 90)), tone(t, 10)};
        int[] dark = {
                tone(p, 80), tone(p, 20), vivid(tone(p, 30)), tone(p, 90),
                vivid(tone(s, 30)), tone(s, 90),
                tone(n, 6), tone(n, 12), tone(n, 17), tone(n, 22), tone(n, 90),
                tone(nv, 80), tone(nv, 60), tone(nv, 30),
                vivid(tone(t, 30)), tone(t, 90)};
        // inverse roles (snackbars): inverseSurface, inverseOnSurface, inversePrimary; then the muted badge fill
        HashMap<String, Integer> rd = buildRoles(dark, tone(n, 10), new int[]{tone(n, 90), tone(n, 20), tone(p, 40), tone(nv, 70)});
        HashMap<String, Integer> rl = buildRoles(light, tone(n, 96), new int[]{tone(n, 20), tone(n, 95), tone(p, 80), tone(nv, 50)});
        // Premium gradients: shades of the accent, dark enough for the white labels on them in both schemes
        final int[] premium = {tone(p, 40), tone(p, 45), tone(p, 50), tone(s, 40)};
        for (int i = 0; i < premium.length; i++) {
            for (HashMap<String, Integer> roles : java.util.Arrays.asList(rd, rl)) {
                roles.put("premiumGradient" + (i + 1), premium[i]);
                roles.put("premiumGradientBackground" + (i + 1), premium[i]);
            }
        }
        // group calls are dark in both themes; the speaking/muted colors carry state and stay
        String[] call = {"voipgroup_actionBar", "voipgroup_actionBarUnscrolled", "voipgroup_dialogBackground", "voipgroup_inviteMembersBackground",
                "voipgroup_listViewBackground", "voipgroup_leaveCallMenu", "voipgroup_searchBackground", "voipgroup_actionBarItems",
                "voipgroup_nameText", "voipgroup_lastSeenText", "voipgroup_lastSeenTextUnscrolled", "voipgroup_listeningText"};
        int[] callRole = {SURFACE, SURFACE, SURFACE_CONTAINER, SURFACE_CONTAINER,
                SURFACE_CONTAINER, SURFACE_CONTAINER_HIGH, SURFACE_CONTAINER_HIGHEST, ON_SURFACE,
                ON_SURFACE, ON_SURFACE_VARIANT, ON_SURFACE_VARIANT, PRIMARY};
        for (int i = 0; i < call.length; i++) {
            rd.put(call[i], dark[callRole[i]]);
            rl.put(call[i], dark[callRole[i]]);
        }
        primaryTones = p;
        secondaryTones = s;
        neutralVariantTones = nv;
        scheme = dark;
        schemeLight = light;
        rolesDark = rd;
        rolesLight = rl;
        early = ctx == null; // too early: baseline for now, dynamic palette on the next call
        neutralTones = n;
    }

    /** Role getters follow the light scheme while the MD3 light ("Day") theme is active. */
    public static boolean isLight() {
        org.telegram.ui.ActionBar.Theme.ThemeInfo t = org.telegram.ui.ActionBar.Theme.getActiveTheme();
        return t != null && "Day".equals(t.name);
    }

    /** A role of the given scheme, regardless of the active one (for building theme files). */
    public static int role(boolean dark, int index) {
        ensure();
        return (dark ? scheme : schemeLight)[index];
    }

    public static final int ROLE_PRIMARY = 0, ROLE_SURFACE = 6, ROLE_SURFACE_CONTAINER_HIGH = 8,
            ROLE_PRIMARY_CONTAINER = 2, ROLE_SECONDARY_CONTAINER = 4, ROLE_TERTIARY_CONTAINER = 14;

    /** Forgets the palette, so the next call reads the (possibly new) wallpaper colors. */
    public static synchronized void reset() {
        neutralTones = null;
        scheme = null;
        schemeLight = null;
    }

    private static int role(int index) {
        final boolean light = isLight();
        int[] c = light ? schemeLight : scheme;
        if (c == null || early) {
            ensure();
            c = light ? schemeLight : scheme;
        }
        return c[index];
    }

    private static int[] system(Context ctx, String palette) throws Exception {
        int[] result = new int[SYSTEM_SUFFIX.length];
        for (int i = 0; i < SYSTEM_SUFFIX.length; i++) {
            int id = ctx.getResources().getIdentifier("system_" + palette + "_" + SYSTEM_SUFFIX[i], "color", "android");
            if (id == 0) {
                throw new Exception("no " + palette);
            }
            result[i] = ctx.getColor(id);
        }
        return result;
    }

    /** Expressive containers: the system tone with more chroma. */
    private static int vivid(int color) {
        final float[] hsl = new float[3];
        ColorUtils.colorToHSL(color, hsl);
        hsl[1] = Math.min(1f, hsl[1] * 1.3f);
        return ColorUtils.HSLToColor(hsl);
    }

    /** Color of the given tone (0..100), interpolating between the tones Android provides. */
    private static int tone(int[] palette, float tone) {
        for (int i = 0; i < SYSTEM_TONES.length - 1; i++) {
            int hi = SYSTEM_TONES[i], lo = SYSTEM_TONES[i + 1];
            if (tone <= hi && tone >= lo) {
                float f = hi == lo ? 0 : (hi - tone) / (float) (hi - lo);
                return ColorUtils.blendARGB(palette[i], palette[i + 1], f);
            }
        }
        return tone > 50 ? palette[0] : palette[palette.length - 1];
    }

    // ---- MD3 scheme roles (dark or light, see setLight) ----
    public static int primary() { return role(PRIMARY); }
    public static int onPrimary() { return role(ON_PRIMARY); }
    public static int primaryContainer() { return role(PRIMARY_CONTAINER); }
    public static int onPrimaryContainer() { return role(ON_PRIMARY_CONTAINER); }
    public static int secondaryContainer() { return role(SECONDARY_CONTAINER); }
    public static int onSecondaryContainer() { return role(ON_SECONDARY_CONTAINER); }
    public static int surface() { return role(SURFACE); }
    public static int surfaceContainer() { return role(SURFACE_CONTAINER); }
    public static int surfaceContainerHigh() { return role(SURFACE_CONTAINER_HIGH); }
    public static int surfaceContainerHighest() { return role(SURFACE_CONTAINER_HIGHEST); }
    public static int onSurface() { return role(ON_SURFACE); }
    public static int onSurfaceVariant() { return role(ON_SURFACE_VARIANT); }
    public static int outline() { return role(OUTLINE); }
    public static int outlineVariant() { return role(OUTLINE_VARIANT); }

    private static HashMap<String, Integer> buildRoles(int[] c, int low, int[] inverse) {
        HashMap<String, Integer> r = new HashMap<>();
        int surface = c[SURFACE], container = c[SURFACE_CONTAINER], high = c[SURFACE_CONTAINER_HIGH], highest = c[SURFACE_CONTAINER_HIGHEST];
        int primary = c[PRIMARY], onPrimary = c[ON_PRIMARY];
        int primaryContainer = c[PRIMARY_CONTAINER], onPrimaryContainer = c[ON_PRIMARY_CONTAINER];
        int onSurface = c[ON_SURFACE], onSurfaceVariant = c[ON_SURFACE_VARIANT];
        int outlineVariant = c[OUTLINE_VARIANT];

        // surfaces
        for (String k : new String[]{"profile_status", "avatar_subtitleInProfileBlue", "profile_tabSelectedText", "profile_tabSelectedLine"}) {
            r.put(k, primary);
        }
        r.put("profile_tabText", onSurfaceVariant);
        r.put("windowBackgroundWhite", surface);
        r.put("windowBackgroundGray", surface);
        r.put("actionBarDefault", surface);
        r.put("actionBarDefaultSubmenuBackground", high);
        r.put("actionBarDefaultSubmenuSeparator", surface);
        r.put("chats_menuBackground", low);
        r.put("dialogBackground", high);
        r.put("dialogBackgroundGray", surface);
        r.put("chat_wallpaper", surface);
        r.put("chat_messagePanelBackground", high);
        r.put("chat_messagePanelSend", primary);
        r.put("chat_messagePanelIcons", onSurfaceVariant);
        r.put("chat_messagePanelText", onSurface);
        r.put("chat_messagePanelHint", onSurfaceVariant);
        r.put("chat_messagePanelCursor", primary);
        r.put("glass_defaultIcon", onSurfaceVariant);
        r.put("chat_inBubble", high);
        r.put("chat_inBubbleSelected", highest);
        r.put("chat_outBubble", primaryContainer);
        r.put("chat_outBubbleGradient", primaryContainer);
        r.put("chat_outBubbleSelected", ColorUtils.blendARGB(primaryContainer, onPrimaryContainer, 0.12f));
        // text
        r.put("chat_messageTextIn", onSurface);
        r.put("chat_messageTextOut", onPrimaryContainer);
        r.put("chat_messageLinkOut", primary); // links on the out bubble: primary on primaryContainer
        r.put("chat_messageLinkIn", primary);
        // message meta (time, checks, views) and accents inside bubbles: readable on the bubble in both schemes
        int outMeta = ColorUtils.blendARGB(primaryContainer, onPrimaryContainer, 0.7f);
        int inMeta = ColorUtils.blendARGB(high, onSurfaceVariant, 0.85f);
        for (String k : new String[]{"chat_outTimeText", "chat_outTimeSelectedText", "chat_outSentClock", "chat_outSentClockSelected",
                "chat_outViews", "chat_outViewsSelected", "chat_outMenu", "chat_outMenuSelected", "chat_outFileInfoText",
                "chat_outAudioDurationText", "chat_outReplyMessageText"}) {
            r.put(k, outMeta);
        }
        for (String k : new String[]{"chat_outSentCheck", "chat_outSentCheckSelected", "chat_outSentCheckRead", "chat_outSentCheckReadSelected",
                "chat_outReplyLine", "chat_outReplyNameText", "chat_outPreviewLine", "chat_outSiteNameText", "chat_outContactNameText", "chat_outFileNameText"}) {
            r.put(k, primary);
        }
        // the rest of the outgoing bubble content: text-like keys on the bubble, the file/media circle in primary
        for (String k : new String[]{"chat_outAudioTitleText", "chat_outAudioPerformerText", "chat_outAudioPerformerSelectedText",
                "chat_outForwardedNameText", "chat_outViaBotNameText", "chat_outAdminText", "chat_outAdminSelectedText",
                "chat_outContactPhoneText", "chat_outContactPhoneSelectedText", "chat_outVenueInfoText", "chat_outVenueInfoSelectedText",
                "chat_outReplyMediaMessageText", "chat_outReplyMediaMessageSelectedText", "chat_outPreviewInstantText",
                "chat_outInstant", "chat_outInstantSelected", "chat_outPsaNameText"}) {
            r.put(k, onPrimaryContainer);
        }
        for (String k : new String[]{"chat_outFileInfoSelectedText", "chat_outAudioDurationSelectedText"}) {
            r.put(k, outMeta);
        }
        for (String k : new String[]{"chat_outLoader", "chat_outLoaderSelected", "chat_outContactBackground", "chat_outAudioSeekbarFill",
                "chat_outVoiceSeekbarFill", "chat_outAudioProgress", "chat_outAudioSelectedProgress", "chat_outFileProgress",
                "chat_outFileProgressSelected", "chat_outQuote", "chat_outTextSelectionCursor", "chat_outLocationIcon"}) {
            r.put(k, primary);
        }
        for (String k : new String[]{"chat_outMediaIcon", "chat_outMediaIconSelected", "chat_outContactIcon"}) {
            r.put(k, onPrimary);
        }
        int outTrack = ColorUtils.blendARGB(primaryContainer, onPrimaryContainer, 0.25f);
        for (String k : new String[]{"chat_outFileBackground", "chat_outFileBackgroundSelected", "chat_outAudioSeekbar",
                "chat_outAudioCacheSeekbar", "chat_outAudioSeekbarSelected", "chat_outVoiceSeekbar", "chat_outVoiceSeekbarSelected",
                "chat_outDivider", "chat_outCodeBackground", "chat_outLinkSelectBackground",
                "chat_outTextSelectionHighlight"}) {
            r.put(k, ColorUtils.setAlphaComponent(outTrack, k.endsWith("Background") || k.endsWith("Highlight") ? 0x40 : 0xFF));
        }
        // reaction chips and the voice transcribe button (which takes its color from the reaction background key)
        for (String k : new String[]{"chat_outReactionButtonBackground", "chat_inReactionButtonBackground",
                "chat_outReactionButtonText", "chat_inReactionButtonText"}) {
            r.put(k, primary);
        }
        // incoming file / voice circle: solid primary like the outgoing one
        r.put("chat_inLoader", primaryContainer);
        r.put("chat_inLoaderSelected", primaryContainer);
        r.put("chat_inMediaIcon", onPrimaryContainer);
        r.put("chat_inMediaIconSelected", onPrimaryContainer);
        r.put("chat_outReactionButtonTextSelected", onPrimary);
        r.put("chat_inReactionButtonTextSelected", onPrimary);
        for (String k : new String[]{"chat_inTimeText", "chat_inTimeSelectedText", "chat_inSentClock", "chat_inSentClockSelected",
                "chat_inViews", "chat_inViewsSelected", "chat_inMenu", "chat_inMenuSelected", "chat_inFileInfoText", "chat_inAudioDurationText"}) {
            r.put(k, inMeta);
        }
        r.put("windowBackgroundWhiteBlackText", onSurface);
        r.put("windowBackgroundWhiteGrayText", onSurfaceVariant);
        for (int i = 2; i <= 8; i++) {
            r.put("windowBackgroundWhiteGrayText" + i, onSurfaceVariant);
        }
        r.put("windowBackgroundWhiteBlueText", primary);
        r.put("windowBackgroundWhiteBlueHeader", primary);
        r.put("actionBarDefaultTitle", onSurface);
        r.put("actionBarDefaultIcon", onSurface);
        r.put("windowBackgroundWhiteValueText", onSurfaceVariant);
        r.put("chats_name", onSurface);
        r.put("chats_message", onSurfaceVariant);
        r.put("chats_date", onSurfaceVariant);
        r.put("divider", outlineVariant);
        // controls
        r.put("chats_actionBackground", primaryContainer);
        r.put("chats_actionIcon", onPrimaryContainer);
        r.put("chats_actionPressedBackground", ColorUtils.blendARGB(primaryContainer, onPrimaryContainer, 0.12f));
        r.put("chats_unreadCounter", primaryContainer);
        r.put("chats_unreadCounterText", onPrimaryContainer);
        // muted badge: a neutral tonal fill under the same counter text
        r.put("chats_unreadCounterMuted", highest);
        r.put("topics_unreadCounterMuted", highest);
        r.put("switchTrack", highest);
        r.put("switchTrackChecked", primary);
        // the main toggle row of a screen: a card like the others when off, tonal when on
        r.put("windowBackgroundUnchecked", high);
        r.put("windowBackgroundChecked", primaryContainer);
        r.put("windowBackgroundCheckText", onSurface);
        r.put("stickers_menu", onSurfaceVariant);
        r.put("switchTrackBlue", highest);
        r.put("switchTrackBlueChecked", primary);
        r.put("checkboxSquareBackground", primary);
        r.put("checkboxSquareCheck", onPrimary);
        r.put("actionBarTabLine", primary);
        r.put("actionBarTabActiveText", primary);
        r.put("actionBarTabUnactiveText", onSurfaceVariant);
        r.put("glass_tabSelected", c[ON_SECONDARY_CONTAINER]); // active nav icon, drawn on the secondaryContainer pill
        r.put("glass_tabSelectedText", onSurface);
        r.put("glass_tabUnselected", onSurfaceVariant);
        r.put("featuredStickers_addButton", primary);
        r.put("featuredStickers_buttonText", onPrimary);
        r.put("featuredStickers_addButtonPressed", ColorUtils.blendARGB(primary, onPrimary, 0.12f));
        r.put("buttonNeutral", c[SECONDARY_CONTAINER]); // MD3 tonal button
        r.put("buttonNeutralText", c[ON_SECONDARY_CONTAINER]);
        // shared widgets: radios, checkboxes, text fields, links, menus, dialogs, snackbars, drawer, chat panels
        final int outline = c[OUTLINE];
        for (String k : new String[]{"radioBackgroundChecked", "checkbox", "dialogRadioBackgroundChecked", "dialogCheckboxSquareBackground",
                "dialogRoundCheckBox", "windowBackgroundWhiteInputFieldActivated", "dialogInputFieldActivated",                 "windowBackgroundWhiteLinkText", "windowBackgroundWhiteBlueText4", "windowBackgroundWhiteBlueButton", "windowBackgroundWhiteBlueIcon",
                "dialogButton", "dialogTextBlue", "dialogTextLink", "dialogLineProgress", "fastScrollActive", "progressCircle",
                "chat_emojiPanelIconSelected", "profile_tabSelectedLine", "profile_tabSelectedText"}) {
            r.put(k, primary);
        }
        for (String k : new String[]{"checkboxCheck", "dialogCheckboxSquareCheck", "dialogRoundCheckBoxCheck"}) {
            r.put(k, onPrimary);
        }
        for (String k : new String[]{"radioBackground", "dialogRadioBackground", "windowBackgroundWhiteGrayIcon", "actionBarDefaultSubmenuItemIcon",
                "dialogIcon", "dialogTextGray", "dialogTextGray2", "dialogTextGray3", "chats_menuItemIcon", "chats_menuPhone",
                "chat_emojiPanelIcon", "profile_tabText", "chat_attachIcon", "chat_topPanelMessage"}) {
            r.put(k, onSurfaceVariant);
        }
        for (String k : new String[]{"actionBarDefaultSubmenuItem", "dialogTextBlack", "chats_menuItemText", "chats_menuName", "chat_topPanelTitle"}) {
            r.put(k, onSurface);
        }
        r.put("windowBackgroundWhiteInputField", outline);
        r.put("dialogInputField", outline);
        r.put("checkboxDisabled", ColorUtils.setAlphaComponent(onSurface, 0x61));
        r.put("dialogFloatingButton", primaryContainer);
        r.put("dialogFloatingIcon", onPrimaryContainer);
        // charts: chrome only, the series colors carry data and stay
        for (String k : new String[]{"statisticChartSignature", "statisticChartChevronColor"}) {
            r.put(k, onSurfaceVariant);
        }
        r.put("statisticChartSignatureAlpha", ColorUtils.setAlphaComponent(onSurfaceVariant, 0x99));
        r.put("statisticChartHintLine", ColorUtils.setAlphaComponent(onSurface, 0x1F));
        r.put("statisticChartActiveLine", ColorUtils.setAlphaComponent(onSurface, 0x52));
        r.put("statisticChartInactivePickerChart", ColorUtils.setAlphaComponent(highest, 0x99));
        r.put("statisticChartActivePickerChart", ColorUtils.setAlphaComponent(outline, 0x99));
        r.put("statisticChartRipple", ColorUtils.setAlphaComponent(primary, 0x1F));
        r.put("statisticChartBackZoomColor", primary);
        r.put("statisticChartLineEmpty", highest);
        r.put("chat_goDownButton", high);
        r.put("chat_topPanelBackground", container);
        r.put("chat_emojiPanelBackground", container);
        r.put("chat_emojiSearchBackground", highest);
        r.put("undo_background", inverse[0]);
        r.put("undo_infoColor", inverse[1]);
        r.put("undo_cancelColor", inverse[2]);
        return r;
    }

    /** Rewrites the stock Night theme values in place into the MD3 dark scheme. */
    public static void applyToNight(android.util.SparseIntArray map) {
        apply(map, true);
    }

    /** Rewrites the stock Day theme values in place into the MD3 light scheme. */
    public static void applyToDay(android.util.SparseIntArray map) {
        apply(map, false);
    }

    /** Puts only the MD3 role colors into the map (over colors computed later, such as accent recalculation). */
    public static void applyRoles(android.util.SparseIntArray map, boolean dark) {
        ensure();
        for (java.util.Map.Entry<String, Integer> e : (dark ? rolesDark : rolesLight).entrySet()) {
            int key = org.telegram.ui.ActionBar.ThemeColors.stringKeyToInt(e.getKey());
            if (key >= 0) {
                map.put(key, e.getValue());
            }
        }
    }

    private static void apply(android.util.SparseIntArray map, boolean dark) {
        ensure();
        HashMap<String, Integer> roles = dark ? rolesDark : rolesLight;
        for (int i = 0; i < map.size(); i++) {
            int key = map.keyAt(i);
            if (key == org.telegram.ui.ActionBar.Theme.key_wallpaperFileOffset) {
                continue;
            }
            String name = org.telegram.ui.ActionBar.ThemeColors.getStringName(key);
            if (name != null) {
                map.setValueAt(i, transform(roles, name, map.valueAt(i)));
            }
        }
        for (java.util.Map.Entry<String, Integer> e : roles.entrySet()) {
            int key = org.telegram.ui.ActionBar.ThemeColors.stringKeyToInt(e.getKey());
            if (key >= 0) {
                map.put(key, e.getValue());
            }
        }
    }


    /**
     * Maps a color of the stock Night theme to the MD3 scheme: known keys get their role,
     * other blue accents become primary tones, neutral greys become neutral tones.
     */
    private static int transform(HashMap<String, Integer> roles, String key, int color) {
        Integer role = roles.get(key);
        if (role != null) {
            return role;
        }
        if (key.startsWith("statisticChartLine_")) {
            return color; // chart series must stay distinct: blue, lightblue and cyan would all become primary
        }
        int alpha = Color.alpha(color);
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(color, hsl);
        float hue = hsl[0], sat = hsl[1], light = hsl[2];
        int mapped;
        if (sat > 0.2f && hue >= 180 && hue <= 260) {
            // stock blue accents -> primary palette, same lightness
            mapped = tone(primaryTones, Math.max(10, Math.min(95, light * 100)));
        } else if (sat < 0.15f) {
            // greys -> neutral palette (slightly tinted by the wallpaper on Android 12+)
            mapped = tone(neutralTones, light * 100);
        } else {
            return color; // red, green, orange etc. keep their meaning
        }
        return ColorUtils.setAlphaComponent(mapped, alpha);
    }

    /** Fingerprint of the current palette, to re-apply the theme when the wallpaper colors change. */
    public static int signature() {
        ensure();
        return scheme[PRIMARY] * 31 + scheme[SURFACE];
    }
}

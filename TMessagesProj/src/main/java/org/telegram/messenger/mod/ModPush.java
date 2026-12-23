package org.telegram.messenger.mod;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.tl.TL_account;

/**
 * safegram: Google push (FCM) is optional and off by default. When on, an account with its own password
 * is never registered for push, and no registration lists the other accounts on the phone.
 */
public final class ModPush {

    private ModPush() {
    }

    /**
     * shortcut: Google push is switched off for now (the user's decision): Google gives push tokens only to the
     * officially signed Telegram app, so it cannot work here. Set to true to bring the option back.
     */
    public static final boolean AVAILABLE = false;

    public static boolean enabled() {
        return AVAILABLE && ModConfig.get(ModConfig.GOOGLE_PUSH);
    }

    /** At start: a token left by the option or by an older build is withdrawn, and the setting cleared. */
    public static void turnOffIfUnavailable() {
        if (!AVAILABLE && (ModConfig.get(ModConfig.GOOGLE_PUSH) || !android.text.TextUtils.isEmpty(SharedConfig.pushString))) {
            ModConfig.set(ModConfig.GOOGLE_PUSH, false);
            apply();
        }
    }

    /** May this account register the push token? Password-protected accounts never do. */
    public static boolean mayRegister(int account) {
        return enabled() && !AccountLock.isMarkedHidden(account);
    }

    /** Starts Firebase by hand (its init provider is removed from the manifest). Safe to call more than once. */
    public static void initFirebase() {
        try {
            com.google.firebase.FirebaseApp.initializeApp(ApplicationLoader.applicationContext);
        } catch (Throwable e) {
            org.telegram.messenger.FileLog.e(e);
        }
    }

    /** Applies the switch at once: requests a token, or withdraws the token from every account. */
    public static void apply() {
        if (enabled()) {
            ApplicationLoader.getPushProvider().onRequestPushToken();
        } else {
            try {
                if (!com.google.firebase.FirebaseApp.getApps(ApplicationLoader.applicationContext).isEmpty()) {
                    com.google.firebase.messaging.FirebaseMessaging.getInstance().setAutoInitEnabled(false);
                }
            } catch (Throwable e) {
                org.telegram.messenger.FileLog.e(e);
            }
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                unregister(a);
            }
            SharedConfig.pushString = "";
            SharedConfig.saveConfig();
        }
    }

    /** Withdraws the push token from one account (when it gets its own password, or push is turned off). */
    public static void unregister(int account) {
        UserConfig config = UserConfig.getInstance(account);
        if (!config.isClientActivated() || android.text.TextUtils.isEmpty(SharedConfig.pushString)) {
            return;
        }
        TL_account.unregisterDevice req = new TL_account.unregisterDevice();
        req.token = SharedConfig.pushString;
        req.token_type = SharedConfig.pushType;
        ConnectionsManager.getInstance(account).sendRequest(req, (response, error) -> {
        });
        config.registeredForPush = false;
        config.saveConfig(false);
    }
}

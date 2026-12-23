package org.telegram.messenger.mod;

import android.content.Context;
import android.content.SharedPreferences;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.LaunchActivity;


/**
 * Per-account passwords (hidegram). There is no app-wide passcode.
 *
 * Locked: the account has its own password. It stays in the account list; opening it (at start, after
 * auto-lock or by switching to it) asks for that password, and until then its content is shown nowhere
 * (notifications, widgets, popups).
 * Hidden: a locked account that is also marked hidden is mentioned nowhere, unless it is the opened account
 * and the app is in the foreground. It is opened by its password on any lock screen or in
 * hidegram settings → Hidden accounts. All accounts may be hidden: the app then opens on a lock screen
 * without a name, and each account's password opens it.
 */
public final class AccountLock {

    private static final String PREFS = "tgmod_account_lock";

    /** onAppUnlocked() value for the panic password. */
    public static final int PANIC = -2;

    private AccountLock() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean hasLock(int account) {
        return prefs().contains("hash_" + account);
    }

    /** True when at least one account has its own password. */
    public static boolean anyLocked() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (hasLock(a)) {
                return true;
            }
        }
        return false;
    }

    /** The account is marked as hidden (whether or not it is the opened one right now). */
    public static boolean isMarkedHidden(int account) {
        return hasLock(account) && prefs().getBoolean("hidden_" + account, false);
    }

    /**
     * True when the account must not appear anywhere in the UI right now: it is marked hidden and is not
     * the account opened in the foreground. Once the app is left, an opened hidden account goes quiet too.
     */
    public static boolean isHidden(int account) {
        return isMarkedHidden(account) && (account != UserConfig.selectedAccount || ApplicationLoader.mainInterfacePaused);
    }

    /** True when using this account needs its password first, or it must not be mentioned at all. */
    public static boolean isClosed(int account) {
        return isHidden(account) || hasLock(account) && account != UserConfig.selectedAccount;
    }

    /** True when names and texts of this account must not be shown (notifications, popups). */
    public static boolean hidesContent(int account) {
        return hasLock(account) && (account != UserConfig.selectedAccount
                || AndroidUtilities.needShowPasscode() || SharedConfig.isWaitingForPasscodeEnter);
    }

    /** Activated accounts that can be used right now without entering a password. */
    public static int openAccountCount() {
        int count = 0;
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated() && !isClosed(a)) {
                count++;
            }
        }
        return count;
    }

    /** SharedConfig.PASSCODE_TYPE_*: which keypad the lock screen of this account starts with. */
    public static int passwordType(int account) {
        return prefs().getInt("type_" + account, SharedConfig.PASSCODE_TYPE_PASSWORD);
    }

    /**
     * Builds before per-account locks had one app passcode, and only accounts with an own password were hidden.
     * Every account that relied on the passcode gets it as its own password, the others stay hidden, so
     * nothing becomes unprotected and every known password keeps working. Runs once.
     */
    public static void migrateAppPasscode() {
        if (SharedConfig.passcodeHash.isEmpty()) {
            return;
        }
        if (!prefs().getBoolean("passcode_migrated", false)) {
            SharedPreferences.Editor editor = prefs().edit();
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                if (hasLock(a)) {
                    editor.putBoolean("hidden_" + a, true);
                } else if (UserConfig.getInstance(a).isClientActivated()) {
                    editor.putString("salt_" + a, Utilities.bytesToHex(SharedConfig.passcodeSalt));
                    editor.putString("hash_" + a, SharedConfig.passcodeHash);
                } else {
                    continue;
                }
                editor.putInt("type_" + a, SharedConfig.passcodeType);
            }
            if (!editor.putBoolean("passcode_migrated", true).commit()) {
                return; // not on disk: keep the passcode and try again at the next start
            }
        }
        SharedConfig.passcodeHash = "";
        SharedConfig.passcodeSalt = new byte[0];
        SharedConfig.saveConfig();
    }

    /** Like UserConfig.hasPremiumOnAccounts(), but only over accounts that may be shown: a hidden account's Premium must not change the visible limits. */
    public static boolean hasPremiumOnVisibleAccounts() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            UserConfig config = UserConfig.getInstance(a);
            if (config.isClientActivated() && !isHidden(a) && config.isPremium()) {
                return true;
            }
        }
        return false;
    }

    /** Like UserConfig.getMaxAccountCount(), computed from the visible accounts only. */
    public static int visibleMaxAccountCount() {
        return hasPremiumOnVisibleAccounts() ? 5 : 3;
    }

    /** The account an outside request (intent, link, passport) may use: the requested one, or the first visible one if it is hidden. */
    public static int shownAccount(int requested) {
        if (!isHidden(requested)) {
            return requested;
        }
        int visible = firstVisibleAccount();
        return visible >= 0 ? visible : requested;
    }

    /** Activated accounts that may be shown right now (account lists, switcher, "add account" limits). */
    public static int visibleAccountCount() {
        int count = 0;
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated() && !isHidden(a)) {
                count++;
            }
        }
        return count;
    }

    public static void setPassword(int account, String password) {
        byte[] salt = new byte[16];
        Utilities.random.nextBytes(salt);
        prefs().edit()
                .putString("salt_" + account, Utilities.bytesToHex(salt))
                .putString("hash_" + account, hash(password, salt))
                .putInt("type_" + account, password.matches("\\d{4}") ? SharedConfig.PASSCODE_TYPE_PIN : SharedConfig.PASSCODE_TYPE_PASSWORD)
                .apply();
        if (account == UserConfig.selectedAccount && !SharedConfig.isWaitingForPasscodeEnter) {
            SharedConfig.appLocked = false; // the owner is inside: the lock starts from the next exit
            SharedConfig.saveConfig();
        }
        onLocksChanged(account);
    }

    /** Hides a locked account or shows it again. */
    public static void setHidden(int account, boolean hidden) {
        prefs().edit().putBoolean("hidden_" + account, hidden).apply();
        if (hidden) {
            ModPush.unregister(account); // a hidden account must not stay registered for push on this phone
        }
        onLocksChanged(account);
    }

    /** Everything outside the lock screen that depends on the locks. */
    private static void onLocksChanged(int account) {
        refreshSystemAccounts();
        org.telegram.messenger.NotificationsController.neutralizeSystemNames();
        if (UserConfig.getInstance(account).isClientActivated()) {
            org.telegram.messenger.NotificationsController.getInstance(account).refreshHiddenState();
        }
        ModShortcuts.removeIfBlocked();
        refreshWidgets();
        AndroidUtilities.runOnUIThread(() -> org.telegram.messenger.NotificationCenter.getGlobalInstance()
                .postNotificationName(org.telegram.messenger.NotificationCenter.didSetPasscode));
    }

    private static void refreshWidgets() {
        try {
            Context context = ApplicationLoader.applicationContext;
            android.appwidget.AppWidgetManager manager = android.appwidget.AppWidgetManager.getInstance(context);
            Class<?>[] providers = {
                    org.telegram.messenger.ChatsWidgetProvider.class,
                    org.telegram.messenger.ContactsWidgetProvider.class,
                    org.telegram.messenger.FeedWidgetProvider.class
            };
            for (Class<?> provider : providers) {
                int[] ids = manager.getAppWidgetIds(new android.content.ComponentName(context, provider));
                manager.notifyAppWidgetViewDataChanged(ids, org.telegram.messenger.R.id.list_view);
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public static void removePassword(int account) {
        prefs().edit().remove("salt_" + account).remove("hash_" + account)
                .remove("type_" + account).remove("hidden_" + account).apply();
        onLocksChanged(account);
    }

    /** Adds or removes the Android system account (and synced contacts) to match the locks. */
    private static void refreshSystemAccounts() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated()) {
                org.telegram.messenger.ContactsController.getInstance(a).checkAppAccount();
            }
        }
    }

    /** Call when an account is logged out, so a freed slot does not inherit a lock. */
    public static void onLogout(int account) {
        removePassword(account);
        clearPasswordOffer(account);
    }

    // ---- "set a password for this account?" offer after adding an account ----

    /** After logging in to an account: offer it its own password once (see AccountPasswordOffer). */
    public static void markPasswordOfferPending(int account) {
        prefs().edit().putBoolean("offer_" + account, true).apply();
    }

    public static boolean isPasswordOfferPending(int account) {
        return prefs().getBoolean("offer_" + account, false);
    }

    /** The offer was answered (password set, "Not now", or cancelled): never shown again for this login. */
    public static void clearPasswordOffer(int account) {
        prefs().edit().remove("offer_" + account).apply();
    }

    /** Is this the account's own password? An account without one accepts anything. */
    public static boolean checkCurrent(int account, String password) {
        return !hasLock(account) || verify(String.valueOf(account), password);
    }

    // ---- panic password ----

    public static boolean hasPanicPassword() {
        return prefs().contains("hash_panic");
    }

    public static void setPanicPassword(String password) {
        byte[] salt = new byte[16];
        Utilities.random.nextBytes(salt);
        prefs().edit()
                .putString("salt_panic", Utilities.bytesToHex(salt))
                .putString("hash_panic", hash(password, salt))
                .apply();
    }

    public static void removePanicPassword() {
        prefs().edit().remove("salt_panic").remove("hash_panic").apply();
    }

    public static boolean isPanicPassword(String password) {
        return verify("panic", password);
    }

    /** Is this password already taken by another account or the panic password? */
    public static boolean isPasswordTaken(String password, int exceptAccount) {
        if (isPanicPassword(password)) {
            return true;
        }
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (a != exceptAccount && isPasswordOf(a, password)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Panic: logs out of every account that has its own password, hidden or not, wipes the media cache and
     * opens an account without a password. Looks like a normal unlock; when every account has a password,
     * none is left and the app shows the login screen.
     */
    public static void runPanic() {
        if (hasLock(UserConfig.selectedAccount)) {
            openAccountNow(firstUnlockedAccount()); // does nothing when every account has a password
        }
        // The opened account goes last: its logout switches to any account still logged in, and that one
        // would put its own lock screen up while it is being logged out.
        final int selected = UserConfig.selectedAccount;
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (a != selected) {
                logoutIfLocked(a);
            }
        }
        logoutIfLocked(selected);
        // site and mini app data (cookies, localStorage, IndexedDB) of every account
        try {
            android.webkit.WebStorage.getInstance().deleteAllData();
            android.webkit.CookieManager.getInstance().removeAllCookies(null);
            android.webkit.CookieManager.getInstance().flush();
        } catch (Throwable e) {
            FileLog.e(e);
        }
        // every file, the ones just viewed included; the visible account rebuilds its own cache
        new Thread(() -> {
            CacheWiper.wipeAllNow();
            CacheWiper.wipeWebViewData();
        }, "safegram-panic").start();
        ModShortcuts.removeAll();
    }

    /** First activated account without a password, or -1. */
    private static int firstUnlockedAccount() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated() && !hasLock(a)) {
                return a;
            }
        }
        return -1;
    }

    private static void logoutIfLocked(int account) {
        if (!UserConfig.getInstance(account).isClientActivated() || !hasLock(account)) {
            return;
        }
        // offline (panic in airplane mode) the server logout cannot be sent: drop the session keys right away
        final boolean online = org.telegram.messenger.ApplicationLoader.isNetworkOnline();
        try {
            if (!online) {
                org.telegram.ui.Wallet.GramWalletStorage.wipeForUser(org.telegram.messenger.ApplicationLoader.applicationContext,
                        account, UserConfig.getInstance(account).getClientUserId());
                // type 0: local logout, cleanup(false) drops the keys at once
                org.telegram.messenger.MessagesController.getInstance(account).performLogout(0);
                return;
            }
            org.telegram.messenger.MessagesController.getInstance(account).performLogout(1);
            // performLogout drops the session keys only when the server answers; offline (panic in
            // airplane mode) they would stay on disk, so drop them locally anyway
            AndroidUtilities.runOnUIThread(() -> {
                if (!UserConfig.getInstance(account).isClientActivated()) {
                    org.telegram.tgnet.ConnectionsManager.getInstance(account).cleanup(false);
                }
            }, 5000);
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /** Returns the activated account this password is bound to, or -1. */
    public static int findAccount(String password) {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (isPasswordOf(a, password)) {
                return a;
            }
        }
        return -1;
    }

    private static boolean isPasswordOf(int account, String password) {
        return hasLock(account) && UserConfig.getInstance(account).isClientActivated() && verify(String.valueOf(account), password);
    }

    /** The hidden account this password opens, or -1 (hidegram settings → Hidden accounts → Open). */
    public static int findHiddenAccount(String password) {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (isMarkedHidden(a) && isPasswordOf(a, password)) {
                return a;
            }
        }
        return -1;
    }

    /**
     * What a password entered on the lock screen opens: an account, {@link #PANIC} or -1.
     *
     * @param canSwitch false on screens that cannot change the account: only the selected account's password fits.
     */
    public static int matchLockScreen(String password, boolean canSwitch) {
        int selected = UserConfig.selectedAccount;
        // the selected account first: after the migration several accounts may share one password
        if (isPasswordOf(selected, password)) {
            return selected;
        }
        if (!canSwitch) {
            return -1;
        }
        return isPanicPassword(password) ? PANIC : findAccount(password);
    }

    /** First activated account that is not marked hidden, or -1. */
    public static int firstVisibleAccount() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated() && !isMarkedHidden(a)) {
                return a;
            }
        }
        return -1;
    }

    /** Screen turned off: with the option on, the opened account asks for its password right away, as after auto-lock. */
    public static void onScreenOff() {
        if (!hasLock(UserConfig.selectedAccount) || !ModConfig.get(ModConfig.LOCK_ON_SCREEN_OFF)) {
            return;
        }
        SharedConfig.appLocked = true;
        SharedConfig.saveConfig();
        AndroidUtilities.runOnUIThread(() -> {
            LaunchActivity activity = LaunchActivity.instance;
            if (activity != null && !activity.isFinishing() && hasLock(UserConfig.selectedAccount)) {
                activity.showPasscodeActivity(false, false, -1, -1, null, null); // leaves a hidden account by itself
            }
        });
    }

    /**
     * App process start: a hidden account is never left open from the last run, whatever the auto-lock time is.
     * The app starts in a visible account or, when every account is hidden, on a lock screen without a name.
     */
    public static void lockHiddenOnStart() {
        if (isMarkedHidden(UserConfig.selectedAccount) && !SharedConfig.appLocked) {
            SharedConfig.appLocked = true;
            SharedConfig.saveConfig();
        }
    }

    /**
     * Called after the app lock screen was passed.
     *
     * @param account account whose password was entered, or {@link #PANIC}.
     */
    public static void onAppUnlocked(int account) {
        ChatPrivacy.relockAll();
        closeLockedChats();
        ModShortcuts.removeIfBlocked();
        if (ModConfig.get(ModConfig.WIPE_CACHE_ON_LOCK)) {
            CacheWiper.wipe();
        }
        if (account == PANIC) {
            runPanic();
            return;
        }
        if (account != UserConfig.selectedAccount) {
            openAccount(account);
        }
    }

    /** Removes locked chats that were left open under the lock screen: they ask for the password again. */
    private static void closeLockedChats() {
        LaunchActivity activity = LaunchActivity.instance;
        if (activity == null) {
            return;
        }
        org.telegram.ui.ActionBar.INavigationLayout[] layouts = {
                activity.getActionBarLayout(), activity.getRightActionBarLayout(), activity.getLayersActionBarLayout()
        };
        for (org.telegram.ui.ActionBar.INavigationLayout layout : layouts) {
            if (layout == null || layout.getFragmentStack() == null) {
                continue;
            }
            for (org.telegram.ui.ActionBar.BaseFragment f : new java.util.ArrayList<>(layout.getFragmentStack())) {
                if (ChatPrivacy.needsUnlock(f)) {
                    f.removeSelfFromStack(true);
                }
            }
        }
    }

    /** The account being opened with its password already entered: LaunchActivity.switchToAccount does not ask again. */
    private static int verifiedAccount = -1;

    /** LaunchActivity.switchToAccount: must the lock screen cover the account that was just opened? */
    public static boolean asksOnSwitch(int account) {
        return hasLock(account) && account != verifiedAccount;
    }

    /** Switches the app to the given account without asking: the caller has checked its password. */
    public static void openAccount(int account) {
        AndroidUtilities.runOnUIThread(() -> openAccountNow(account));
    }

    private static void openAccountNow(int account) {
        LaunchActivity activity = LaunchActivity.instance;
        if (activity == null || !UserConfig.isValidAccount(account)) {
            return;
        }
        verifiedAccount = account;
        try {
            activity.switchToAccount(account, true);
        } catch (Exception e) {
            FileLog.e(e);
        } finally {
            verifiedAccount = -1;
        }
    }

    private static String hash(String password, byte[] salt) {
        return PasswordHash.hash(password, salt);
    }

    /**
     * Checks a password against slot "panic" or an account number; a hash in the old
     * format is upgraded to PBKDF2 on the first right answer.
     */
    private static boolean verify(String slot, String password) {
        String salt = prefs().getString("salt_" + slot, null);
        String stored = prefs().getString("hash_" + slot, null);
        if (salt == null || !PasswordHash.matches(stored, password, PasswordHash.unhex(salt))) {
            return false;
        }
        if (!PasswordHash.isCurrent(stored)) {
            prefs().edit().putString("hash_" + slot, hash(password, PasswordHash.unhex(salt))).apply();
        }
        return true;
    }
}

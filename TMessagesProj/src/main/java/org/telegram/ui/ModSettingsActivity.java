package org.telegram.ui;

import android.content.Context;
import android.view.View;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.mod.AccountLock;
import org.telegram.messenger.mod.ChatPrivacy;
import org.telegram.messenger.mod.Disguise;
import org.telegram.messenger.mod.ModConfig;
import org.telegram.messenger.mod.ModUi;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/** tgmod settings screen (Settings → tgmod). */
public class ModSettingsActivity extends UniversalFragment {

    private static final int ID_GHOST_READ = 1;
    private static final int ID_GHOST_ONLINE = 2;
    private static final int ID_GHOST_TYPING = 3;
    private static final int ID_GHOST_STORIES = 4;
    private static final int ID_GHOST_VOICE = 5;

    private static final int ID_HIDDEN_CHATS = 10;
    private static final int ID_LOCKED_CHATS = 11;

    private static final int ID_PANIC = 20;
    private static final int ID_LOCK_INSTANTLY = 21;
    private static final int ID_LOCK_ON_SCREEN_OFF = 26;
    private static final int ID_WIPE_CACHE = 22;
    private static final int ID_HIDE_RECENTS = 23;
    private static final int ID_DISGUISE = 24;
    private static final int ID_ACCOUNT_PASSWORDS = 25;
    private static final int ID_HIDDEN_ACCOUNTS = 27;

    private static final int ID_NO_TELEMETRY = 30;
    private static final int ID_NO_LINK_PREVIEW = 31;
    private static final int ID_STRIP_EXIF = 32;
    private static final int ID_NEUTRAL_NOTIFICATIONS = 33;
    private static final int ID_CONFIRM_CALLS = 34;

    private static final int ID_AD_BLOCK = 40;

    private static final int ID_HIDDEN_ACCOUNT_NOTIFICATIONS = 50;
    private static final int ID_BACKGROUND_CONNECTION = 51;
    private static final int ID_GOOGLE_PUSH = 52;

    private static final int ID_HIDE_STORIES = 60;
    private static final int ID_HIDE_NEWS = 61;
    private static final int ID_NO_AI = 62;
    private static final int ID_HIDE_PROMOS = 63;
    private static final int ID_HIDE_CALLS_TAB = 64;
    private static final int ID_MESSENGER_MODE = 65;
    private static final int ID_PRIVATE_MODE = 66;
    private static final int ID_BOTTOM_TABS = 67;
    private static final int ID_PROFILE_BUTTON = 68;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        fragmentView = super.createView(context);
        // safegram: MD3 Expressive segmented list, in every theme
        org.telegram.messenger.mod.Md3SegmentedList.apply(listView);
        return fragmentView;
    }

    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (listView != null) {
            listView.adapter.update(false);
        }
    }

    @Override
    protected CharSequence getTitle() {
        return "hidegram";
    }

    private UItem check(int id, String text, String key) {
        return UItem.asCheck(id, text).setChecked(ModConfig.get(key));
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader("Ghost mode"));
        items.add(check(ID_GHOST_READ, "Don't send read receipts", ModConfig.GHOST_READ));
        items.add(check(ID_GHOST_ONLINE, "Always appear offline", ModConfig.GHOST_ONLINE));
        items.add(check(ID_GHOST_TYPING, "Don't send \"typing…\"", ModConfig.GHOST_TYPING));
        items.add(check(ID_GHOST_STORIES, "View stories anonymously", ModConfig.GHOST_STORIES));
        items.add(check(ID_GHOST_VOICE, "Keep voice and video unplayed", ModConfig.GHOST_VOICE));
        items.add(UItem.asShadow("Works only for this app: other devices with the same account still report everything. Sending a message marks the chat as read. To send a read receipt on purpose, use \"Mark as read\" in the chat list."));

        items.add(UItem.asHeader("Chats"));
        // tgmod: no counts and no panic state before the password: the page itself is open to anyone
        items.add(UItem.asButton(ID_HIDDEN_CHATS, "Hidden chats"));
        items.add(UItem.asButton(ID_LOCKED_CHATS, "Locked chats"));
        items.add(UItem.asShadow("Hidden chats are not shown in the chat list and never notify; open them from this screen. Locked chats ask for this account's password. Both are per account."));

        items.add(UItem.asHeader("Lock screen"));
        items.add(UItem.asButton(ID_ACCOUNT_PASSWORDS, "Account passwords", AccountLock.hasLock(currentAccount) ? "On" : "Off"));
        items.add(UItem.asButton(ID_HIDDEN_ACCOUNTS, "Hidden accounts"));
        items.add(UItem.asButton(ID_PANIC, "Panic password"));
        items.add(check(ID_LOCK_INSTANTLY, "Lock when the app is closed", ModConfig.LOCK_INSTANTLY));
        items.add(check(ID_LOCK_ON_SCREEN_OFF, "Lock when the screen turns off", ModConfig.LOCK_ON_SCREEN_OFF));
        items.add(check(ID_WIPE_CACHE, "Wipe media cache on unlock", ModConfig.WIPE_CACHE_ON_LOCK));
        items.add(check(ID_HIDE_RECENTS, "Hide content in recent apps", ModConfig.HIDE_RECENTS));
        items.add(check(ID_DISGUISE, "Disguise app as \"Calculator\"", ModConfig.DISGUISE_ICON));
        items.add(UItem.asShadow("Each account can have its own password; there is no password for the whole app. The panic password looks like a normal unlock, but logs out of every account that has its own password, hidden or not, and wipes the media cache. Only accounts without a password stay: if all of them have one, you are logged out of all. The disguise may take a moment to appear in the launcher."));

        items.add(UItem.asHeader("Data leaks"));
        items.add(check(ID_NO_TELEMETRY, "Don't send logs and stats", ModConfig.NO_TELEMETRY));
        items.add(check(ID_NO_LINK_PREVIEW, "Don't load link previews", ModConfig.NO_LINK_PREVIEW));
        items.add(check(ID_STRIP_EXIF, "Strip location from photos", ModConfig.STRIP_EXIF));
        items.add(check(ID_NEUTRAL_NOTIFICATIONS, "Neutral notifications", ModConfig.NEUTRAL_NOTIFICATIONS));
        items.add(check(ID_CONFIRM_CALLS, "Confirm before calling", ModConfig.CONFIRM_CALLS));
        items.add(UItem.asShadow("Link previews are requested from the server while you type a link. Neutral notifications show \"New message\" without a name or text. Location and device data are removed from images sent as files and from videos sent without compression or as files."));

        items.add(UItem.asHeader("Notifications"));
        items.add(check(ID_HIDDEN_ACCOUNT_NOTIFICATIONS, "Hidden account notifications", ModConfig.HIDDEN_ACCOUNT_NOTIFICATIONS));
        items.add(UItem.asButton(ID_BACKGROUND_CONNECTION, "Run in background",
                org.telegram.messenger.mod.ModNotifications.isIgnoringBatteryOptimizations() ? "On" : "Off"));
        if (org.telegram.messenger.mod.ModPush.AVAILABLE) {
            items.add(check(ID_GOOGLE_PUSH, "Google push (FCM)", ModConfig.GOOGLE_PUSH));
        }
        items.add(UItem.asShadow("A hidden account shows only \"hidegram: New message\", without the account, chat or text; tapping it opens the lock screen as usual. Messages come through the app's own connection: allow it to run in the background, or they arrive late."));

        items.add(UItem.asHeader("Features"));
        items.add(check(ID_MESSENGER_MODE, "Messenger mode", ModConfig.MESSENGER_MODE));
        items.add(check(ID_PRIVATE_MODE, "Private mode", ModConfig.PRIVATE_MODE));
        items.add(check(ID_HIDE_STORIES, "Hide stories", ModConfig.HIDE_STORIES));
        items.add(UItem.asButton(ID_BOTTOM_TABS, "Extra bottom tabs", bottomTabsSummary()));
        items.add(UItem.asCheck(ID_PROFILE_BUTTON, "Profile button").setChecked(org.telegram.messenger.mod.ModFeatures.profileButtonShown()));
        items.add(check(ID_NO_AI, "Disable AI features", ModConfig.NO_AI));
        items.add(check(ID_HIDE_PROMOS, "Hide Premium, Stars and gifts", ModConfig.HIDE_PROMOS));
        items.add(UItem.asShadow("Messenger mode keeps only chats and groups: channels, bots, stories, News, AI and paid features are hidden. Private mode lists and finds only secret chats, mutes the others, and \"New message\" starts a secret chat. Stories and AI requests are not sent while hidden. Chats and Settings tabs always stay; without the News tab the News feed is off too. Both modes also remove the Calls and News tabs."));

        items.add(UItem.asHeader("Ads"));
        items.add(check(ID_AD_BLOCK, "Block ads", ModConfig.AD_BLOCK));
        items.add(UItem.asShadow(null));
    }

    private void toggle(UItem item, String key) {
        boolean value = !ModConfig.get(key);
        ModConfig.set(key, value);
        listView.adapter.update(true);
    }

    /** Config keys (stored as "hide") of the optional bottom tabs that can be shown right now, in the order of the bar. */
    private ArrayList<String> optionalTabs() {
        final ArrayList<String> keys = new ArrayList<>();
        final boolean allowed = org.telegram.messenger.mod.ModFeatures.callsTabAllowed();
        if (allowed && getMessagesController().newsFeedOffered()) keys.add(ModConfig.HIDE_NEWS);
        keys.add(ModConfig.HIDE_CONTACTS_TAB);
        if (allowed) keys.add(ModConfig.HIDE_CALLS_TAB);
        return keys;
    }

    private static String tabName(String key) {
        return ModConfig.HIDE_NEWS.equals(key) ? "News" : ModConfig.HIDE_CALLS_TAB.equals(key) ? "Calls" : "Contacts";
    }

    private String bottomTabsSummary() {
        final StringBuilder sb = new StringBuilder();
        for (String key : optionalTabs()) {
            if (!ModConfig.get(key)) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(tabName(key));
            }
        }
        return sb.length() == 0 ? "None" : sb.toString();
    }

    /** A ticked tab is shown. */
    private void showBottomTabsDialog() {
        final Context context = getParentActivity();
        if (context == null) {
            return;
        }
        final ArrayList<String> keys = optionalTabs();
        final String[] names = new String[keys.size()];
        final boolean[] shown = new boolean[keys.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = tabName(keys.get(i));
            shown[i] = !ModConfig.get(keys.get(i));
        }
        org.telegram.messenger.mod.Md3Dialogs.showCheckList(context, "Show in the bottom bar", names, shown, state -> {
            for (int i = 0; i < state.length; i++) ModConfig.set(keys.get(i), !state[i]);
            listView.adapter.update(true);
            org.telegram.messenger.mod.ModFeatures.notifyChanged();
        });
    }

    private void toggleFeature(UItem item, String key) {
        toggle(item, key);
        org.telegram.messenger.mod.ModFeatures.notifyChanged();
    }

    /**
     * The config key of a protective option, or null. Turning such an option off asks for the password,
     * turning it on does not (Google push is the other way round: turning it on weakens privacy).
     */
    private static String protectiveKey(int id) {
        switch (id) {
            case ID_GHOST_READ: return ModConfig.GHOST_READ;
            case ID_GHOST_ONLINE: return ModConfig.GHOST_ONLINE;
            case ID_GHOST_TYPING: return ModConfig.GHOST_TYPING;
            case ID_GHOST_STORIES: return ModConfig.GHOST_STORIES;
            case ID_GHOST_VOICE: return ModConfig.GHOST_VOICE;
            case ID_NO_TELEMETRY: return ModConfig.NO_TELEMETRY;
            case ID_NO_LINK_PREVIEW: return ModConfig.NO_LINK_PREVIEW;
            case ID_STRIP_EXIF: return ModConfig.STRIP_EXIF;
            case ID_NEUTRAL_NOTIFICATIONS: return ModConfig.NEUTRAL_NOTIFICATIONS;
            case ID_CONFIRM_CALLS: return ModConfig.CONFIRM_CALLS;
            case ID_AD_BLOCK: return ModConfig.AD_BLOCK;
            case ID_WIPE_CACHE: return ModConfig.WIPE_CACHE_ON_LOCK;
            case ID_LOCK_INSTANTLY: return ModConfig.LOCK_INSTANTLY;
            case ID_LOCK_ON_SCREEN_OFF: return ModConfig.LOCK_ON_SCREEN_OFF;
            case ID_HIDE_RECENTS: return ModConfig.HIDE_RECENTS;
            case ID_DISGUISE: return ModConfig.DISGUISE_ICON;
            case ID_HIDDEN_ACCOUNT_NOTIFICATIONS: return ModConfig.HIDDEN_ACCOUNT_NOTIFICATIONS;
            case ID_NO_AI: return ModConfig.NO_AI;
            case ID_PRIVATE_MODE: return ModConfig.PRIVATE_MODE;
        }
        return null;
    }

    private boolean needsPassword(int id) {
        switch (id) {
            case ID_HIDDEN_CHATS:
            case ID_LOCKED_CHATS:
            case ID_PANIC:
                return true;
            case ID_GOOGLE_PUSH:
                return !ModConfig.get(ModConfig.GOOGLE_PUSH);
        }
        final String key = protectiveKey(id);
        return key != null && ModConfig.get(key);
    }

    /** hidegram: the page stays open, but the lists of hidden and locked chats, the panic password and turning protection off ask for the password. The account pages ask by themselves. */
    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (needsPassword(item.id)) {
            final Runnable open = () -> handleClick(item);
            if (item.id == ID_HIDDEN_CHATS || item.id == ID_LOCKED_CHATS) {
                ModUi.askCurrentPassword(getParentActivity(), currentAccount, "Enter this account's password", open);
            } else {
                ModUi.askSettingsPassword(getParentActivity(), currentAccount, open);
            }
            return;
        }
        handleClick(item);
    }

    private void handleClick(UItem item) {
        switch (item.id) {
            case ID_GHOST_READ: toggle(item, ModConfig.GHOST_READ); break;
            case ID_GHOST_ONLINE: toggle(item, ModConfig.GHOST_ONLINE); break;
            case ID_GHOST_TYPING: toggle(item, ModConfig.GHOST_TYPING); break;
            case ID_GHOST_STORIES: toggle(item, ModConfig.GHOST_STORIES); break;
            case ID_GHOST_VOICE: toggle(item, ModConfig.GHOST_VOICE); break;
            case ID_NO_TELEMETRY: toggle(item, ModConfig.NO_TELEMETRY); break;
            case ID_NO_LINK_PREVIEW: toggle(item, ModConfig.NO_LINK_PREVIEW); break;
            case ID_STRIP_EXIF: toggle(item, ModConfig.STRIP_EXIF); break;
            case ID_NEUTRAL_NOTIFICATIONS: toggle(item, ModConfig.NEUTRAL_NOTIFICATIONS); break;
            case ID_CONFIRM_CALLS: toggle(item, ModConfig.CONFIRM_CALLS); break;
            case ID_AD_BLOCK: toggle(item, ModConfig.AD_BLOCK); break;
            case ID_WIPE_CACHE: toggle(item, ModConfig.WIPE_CACHE_ON_LOCK); break;
            case ID_LOCK_INSTANTLY: toggle(item, ModConfig.LOCK_INSTANTLY); break;
            case ID_LOCK_ON_SCREEN_OFF: toggle(item, ModConfig.LOCK_ON_SCREEN_OFF); break;
            case ID_HIDDEN_ACCOUNT_NOTIFICATIONS: toggle(item, ModConfig.HIDDEN_ACCOUNT_NOTIFICATIONS); break;
            case ID_GOOGLE_PUSH:
                toggle(item, ModConfig.GOOGLE_PUSH);
                org.telegram.messenger.mod.ModPush.apply();
                break;
            case ID_BACKGROUND_CONNECTION:
                if (!org.telegram.messenger.mod.ModNotifications.isIgnoringBatteryOptimizations()) {
                    try {
                        getParentActivity().startActivity(org.telegram.messenger.mod.ModNotifications.batteryOptimizationIntent());
                    } catch (Exception e) {
                        org.telegram.messenger.FileLog.e(e);
                    }
                }
                ApplicationLoader.startPushService();
                break;
            case ID_HIDE_STORIES: toggleFeature(item, ModConfig.HIDE_STORIES); break;
            case ID_BOTTOM_TABS: showBottomTabsDialog(); break;
            case ID_PROFILE_BUTTON:
                ModConfig.set(ModConfig.HIDE_PROFILE_TAB, org.telegram.messenger.mod.ModFeatures.profileButtonShown()); // stored inverted
                listView.adapter.update(true);
                org.telegram.messenger.mod.ModFeatures.notifyChanged();
                break;
            case ID_NO_AI: toggleFeature(item, ModConfig.NO_AI); break;
            case ID_HIDE_PROMOS: toggleFeature(item, ModConfig.HIDE_PROMOS); break;
            case ID_MESSENGER_MODE: toggleFeature(item, ModConfig.MESSENGER_MODE); break;
            case ID_PRIVATE_MODE: toggleFeature(item, ModConfig.PRIVATE_MODE); break;
            case ID_HIDE_RECENTS:
                toggle(item, ModConfig.HIDE_RECENTS);
                if (LaunchActivity.instance != null) {
                    org.telegram.messenger.mod.RecentsGuard.apply(LaunchActivity.instance);
                }
                break;
            case ID_DISGUISE:
                Disguise.setEnabled(!Disguise.isEnabled());
                listView.adapter.update(true);
                break;
            case ID_HIDDEN_CHATS:
                presentFragment(new ModChatsActivity(ModChatsActivity.KIND_HIDDEN));
                break;
            case ID_LOCKED_CHATS:
                presentFragment(new ModChatsActivity(ModChatsActivity.KIND_LOCKED));
                break;
            case ID_ACCOUNT_PASSWORDS:
                presentFragment(new ModAccountsActivity(ModAccountsActivity.KIND_PASSWORDS));
                break;
            case ID_HIDDEN_ACCOUNTS:
                presentFragment(new ModAccountsActivity(ModAccountsActivity.KIND_HIDDEN));
                break;
            case ID_PANIC:
                onPanicClick();
                break;
        }
    }

    private void onPanicClick() {
        if (AccountLock.hasPanicPassword()) {
            new AlertDialog.Builder(getParentActivity())
                    .setTitle("Panic password")
                    .setMessage("Remove the panic password?")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Remove", (d, w) -> {
                        AccountLock.removePanicPassword();
                        listView.adapter.update(true);
                    })
                    .show();
            return;
        }
        ModUi.askNewPassword(getParentActivity(), "Panic password",
                "Entering it on the lock screen logs out of every account that has its own password, hidden or not, and wipes the media cache. Accounts without a password stay. If every account has a password, you will be logged out of all of them.",
                -1, password -> {
                    AccountLock.setPanicPassword(password);
                    listView.adapter.update(true);
                });
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}

package org.telegram.messenger.mod;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.ChatObject;
import org.telegram.tgnet.TLRPC;

/**
 * safegram feature switches: which Telegram features are removed from the UI (and, where possible,
 * no longer requested from the server). Messenger mode and private mode imply several of them.
 */
public final class ModFeatures {

    private ModFeatures() {
    }

    /** Only chats and groups: channels, bots, stories, news, AI and paid features are gone. */
    public static boolean messengerMode() {
        return ModConfig.get(ModConfig.MESSENGER_MODE);
    }

    /** Only secret chats are listed and found; "New message" starts a secret chat. */
    public static boolean privateMode() {
        return ModConfig.get(ModConfig.PRIVATE_MODE);
    }

    public static boolean storiesHidden() {
        return ModConfig.get(ModConfig.HIDE_STORIES) || messengerMode() || privateMode();
    }

    public static boolean newsHidden() {
        return ModConfig.get(ModConfig.HIDE_NEWS) || messengerMode() || privateMode();
    }

    public static boolean aiDisabled() {
        return ModConfig.get(ModConfig.NO_AI) || messengerMode();
    }

    public static boolean promosHidden() {
        return ModConfig.get(ModConfig.HIDE_PROMOS) || messengerMode();
    }

    public static boolean contactsTabHidden() {
        return ModConfig.get(ModConfig.HIDE_CONTACTS_TAB);
    }

    /** The round avatar button in the chat list header (stored inverted: hide_profile_tab, so an old hidden Profile stays off). */
    public static boolean profileButtonShown() {
        return !ModConfig.get(ModConfig.HIDE_PROFILE_TAB);
    }

    public static boolean profileTabHidden() {
        return true; // safegram: the profile opens from the chat list header, there is no Profile tab
    }

    /** Messenger and private mode never have the Calls and News tabs. */
    public static boolean callsTabAllowed() {
        return !messengerMode() && !privateMode();
    }

    public static boolean callsTabHidden() {
        return ModConfig.get(ModConfig.HIDE_CALLS_TAB) || !callsTabAllowed();
    }

    /** Mini apps (attach menu and side menu bots, web apps): only in the two modes. */
    public static boolean miniAppsHidden() {
        return messengerMode() || privateMode();
    }

    /** Shared empty list handed out instead of the attach menu bots while mini apps are hidden. */
    public static final org.telegram.tgnet.TLRPC.TL_attachMenuBots NO_BOTS = new org.telegram.tgnet.TLRPC.TL_attachMenuBots();

    /** True when the current mode keeps this chat out of the chat list, search and notifications. */
    public static boolean hiddenByMode(int account, long dialogId) {
        if (dialogId == 0 || DialogObject.isFolderDialogId(dialogId)) {
            return false;
        }
        if (privateMode()) {
            return !DialogObject.isEncryptedDialog(dialogId);
        }
        if (messengerMode()) {
            MessagesController mc = MessagesController.getInstance(account);
            if (DialogObject.isUserDialog(dialogId)) {
                TLRPC.User user = mc.getUser(dialogId);
                return user != null && user.bot;
            }
            if (DialogObject.isChatDialog(dialogId)) {
                TLRPC.Chat chat = mc.getChat(-dialogId);
                return chat != null && ChatObject.isChannelAndNotMegaGroup(chat);
            }
        }
        return false;
    }

    /** Lets open screens (tabs, chat list, stories row) re-read the switches. */
    public static void notifyChanged() {
        for (int a = 0; a < org.telegram.messenger.UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (!org.telegram.messenger.UserConfig.getInstance(a).isClientActivated()) {
                continue;
            }
            org.telegram.messenger.NotificationCenter nc = org.telegram.messenger.NotificationCenter.getInstance(a);
            nc.postNotificationName(org.telegram.messenger.NotificationCenter.appConfigUpdated);
            nc.postNotificationName(org.telegram.messenger.NotificationCenter.storiesEnabledUpdate);
            nc.postNotificationName(org.telegram.messenger.NotificationCenter.storiesUpdated);
            nc.postNotificationName(org.telegram.messenger.NotificationCenter.dialogsNeedReload);
            nc.postNotificationName(org.telegram.messenger.NotificationCenter.attachMenuBotsDidLoad);
        }
    }

    /** Whether any mode can hide chats right now (lets the chat list skip work when none does). */
    public static boolean anyChatMode() {
        return privateMode() || messengerMode();
    }
}

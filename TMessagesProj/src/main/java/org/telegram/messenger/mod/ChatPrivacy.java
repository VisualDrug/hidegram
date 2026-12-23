package org.telegram.messenger.mod;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DialogObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.MediaActivity;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.TopicsFragment;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/**
 * Hidden chats (not shown in the chat list, notifications muted) and locked chats
 * (open only after the current account's password). Per account. tgmod.
 */
public final class ChatPrivacy {

    private static final String PREFS = "tgmod_chats";
    private static final String HIDDEN = "hidden_";
    private static final String LOCKED = "locked_";

    /** Locked chats opened since the last app unlock: "account:dialogId". */
    private static final HashSet<String> unlockedNow = new HashSet<>();

    private ChatPrivacy() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** In-memory copy of the prefs: the chat list asks on every redraw. Key: kind + account. */
    private static final java.util.HashMap<String, Set<String>> cache = new java.util.HashMap<>();

    /** Read-only set; never modify it. */
    private static synchronized Set<String> read(String kind, int account) {
        Set<String> ids = cache.get(kind + account);
        if (ids == null) {
            ids = java.util.Collections.unmodifiableSet(new HashSet<>(prefs().getStringSet(kind + account, new HashSet<>())));
            cache.put(kind + account, ids);
        }
        return ids;
    }

    private static synchronized void write(String kind, int account, Set<String> ids) {
        cache.put(kind + account, java.util.Collections.unmodifiableSet(new HashSet<>(ids)));
        prefs().edit().putStringSet(kind + account, new HashSet<>(ids)).apply();
    }

    // ---- hidden ----

    public static Set<String> hidden(int account) {
        return read(HIDDEN, account);
    }

    /** Hidden by the user, or by messenger / private mode. */
    public static boolean isHidden(int account, long dialogId) {
        return read(HIDDEN, account).contains(String.valueOf(dialogId)) || ModFeatures.hiddenByMode(account, dialogId);
    }

    /** Only the chats the user hid by hand (not the messenger / private mode): used for the contacts list. */
    public static boolean isHiddenByUser(int account, long dialogId) {
        return read(HIDDEN, account).contains(String.valueOf(dialogId));
    }

    public static void setHidden(int account, long dialogId, boolean hidden) {
        Set<String> ids = new HashSet<>(read(HIDDEN, account));
        if (hidden) ids.add(String.valueOf(dialogId)); else ids.remove(String.valueOf(dialogId));
        write(HIDDEN, account, ids);
        if (DialogObject.isUserDialog(dialogId)) {
            // the contacts list and "New message" leave out users of hidden chats
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() ->
                    org.telegram.messenger.ContactsController.getInstance(account).rebuildSectionsForPrivacy());
        }
        if (hidden) {
            org.telegram.messenger.AndroidUtilities.runOnUIThread(() ->
                    dropHiddenPeers(account, org.telegram.messenger.MediaDataController.getInstance(account).hints));
        }
    }

    /** True when a search result (user, chat, secret chat, message, dialog) belongs to a hidden chat. */
    public static boolean isHiddenObject(int account, Object o) {
        // safegram: server search results may not be in MessagesController yet: judge the object itself
        if (ModFeatures.messengerMode() && !ModFeatures.privateMode()) {
            if (o instanceof TLRPC.User && ((TLRPC.User) o).bot) {
                return true;
            }
            if (o instanceof TLRPC.Chat && org.telegram.messenger.ChatObject.isChannelAndNotMegaGroup((TLRPC.Chat) o)) {
                return true;
            }
        }
        long did = 0;
        if (o instanceof TLRPC.User) {
            did = ((TLRPC.User) o).id;
        } else if (o instanceof TLRPC.Chat) {
            did = -((TLRPC.Chat) o).id;
        } else if (o instanceof TLRPC.EncryptedChat) {
            did = DialogObject.makeEncryptedDialogId(((TLRPC.EncryptedChat) o).id);
        } else if (o instanceof org.telegram.messenger.MessageObject) {
            did = ((org.telegram.messenger.MessageObject) o).getDialogId();
        } else if (o instanceof TLRPC.Dialog) {
            did = ((TLRPC.Dialog) o).id;
        } else if (o instanceof Long) {
            did = (Long) o;
        }
        return did != 0 && isHidden(account, did);
    }

    /** Removes hidden chats from a top-peers list ("people you talk to most"). */
    public static void dropHiddenPeers(int account, ArrayList<TLRPC.TL_topPeer> peers) {
        if (peers == null || read(HIDDEN, account).isEmpty() && !ModFeatures.anyChatMode()) {
            return;
        }
        for (int i = peers.size() - 1; i >= 0; i--) {
            TLRPC.TL_topPeer p = peers.get(i);
            if (p != null && p.peer != null && isHidden(account, DialogObject.getPeerDialogId(p.peer))) {
                peers.remove(i);
            }
        }
    }

    /** Returns the list without hidden chats (a copy only when something is hidden). */
    public static ArrayList<TLRPC.Dialog> filter(int account, ArrayList<TLRPC.Dialog> dialogs) {
        if (dialogs == null) {
            return null;
        }
        if (read(HIDDEN, account).isEmpty() && !ModFeatures.anyChatMode()) {
            return dialogs;
        }
        ArrayList<TLRPC.Dialog> result = new ArrayList<>(dialogs.size());
        for (TLRPC.Dialog d : dialogs) {
            if (d == null || !isHidden(account, d.id)) {
                result.add(d);
            }
        }
        return result;
    }

    // ---- locked ----

    public static Set<String> locked(int account) {
        return read(LOCKED, account);
    }

    public static boolean isLocked(int account, long dialogId) {
        return read(LOCKED, account).contains(String.valueOf(dialogId));
    }

    public static void setLocked(int account, long dialogId, boolean locked) {
        Set<String> ids = new HashSet<>(read(LOCKED, account));
        if (locked) ids.add(String.valueOf(dialogId)); else ids.remove(String.valueOf(dialogId));
        write(LOCKED, account, ids);
    }

    public static synchronized boolean needsUnlock(int account, long dialogId) {
        return dialogId != 0 && isLocked(account, dialogId) && !unlockedNow.contains(account + ":" + dialogId);
    }

    public static synchronized void markUnlocked(int account, long dialogId) {
        unlockedNow.add(account + ":" + dialogId);
    }

    /** Called when the app lock screen is passed: locked chats ask again. */
    public static synchronized void relockAll() {
        unlockedNow.clear();
    }

    /** Dialog id a ChatActivity will open, from its arguments (before onFragmentCreate). */
    public static long dialogIdFromArgs(Bundle args) {
        if (args == null) {
            return 0;
        }
        long chatId = args.getLong("chat_id", 0);
        if (chatId != 0) {
            return -chatId;
        }
        long userId = args.getLong("user_id", 0);
        if (userId != 0) {
            return userId;
        }
        int encId = args.getInt("enc_id", 0);
        if (encId != 0) {
            return DialogObject.makeEncryptedDialogId(encId);
        }
        return 0;
    }

    /** Dialog id whose content a chat, topics, profile or shared media screen shows; 0 for anything else and for the owner's own profile. */
    public static long dialogIdOfFragment(BaseFragment fragment) {
        Bundle args = fragment.getArguments();
        if (args == null) {
            return 0;
        }
        if (fragment instanceof ChatActivity || fragment instanceof TopicsFragment) {
            return dialogIdFromArgs(args);
        }
        if (fragment instanceof ProfileActivity) {
            if (args.getBoolean("my_profile", false)) {
                return 0;
            }
            long dialogId = args.getLong("dialog_id", 0); // secret chat
            return dialogId != 0 ? dialogId : dialogIdFromArgs(args);
        }
        if (fragment instanceof MediaActivity) {
            return args.getLong("dialog_id", 0);
        }
        return 0;
    }

    /** True while the fragment must not be created: it shows a locked chat that is not unlocked yet. */
    public static boolean needsUnlock(BaseFragment fragment) {
        return needsUnlock(fragment.getCurrentAccount(), dialogIdOfFragment(fragment));
    }

    public static void onLogout(int account) {
        write(HIDDEN, account, new HashSet<>());
        write(LOCKED, account, new HashSet<>());
    }
}

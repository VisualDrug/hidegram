package org.telegram.ui;

import android.content.Context;
import android.os.Bundle;
import android.view.View;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.messenger.mod.ChatPrivacy;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/** List of hidden or locked chats of the current account (tgmod). */
public class ModChatsActivity extends UniversalFragment {

    public static final int KIND_HIDDEN = 0;
    public static final int KIND_LOCKED = 1;

    private static final int ID_ADD = 1;

    private final int kind;

    public ModChatsActivity(int kind) {
        super();
        this.kind = kind;
    }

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
    protected CharSequence getTitle() {
        return kind == KIND_HIDDEN ? "Hidden chats" : "Locked chats";
    }

    private ArrayList<Long> ids() {
        ArrayList<Long> result = new ArrayList<>();
        for (String s : kind == KIND_HIDDEN ? ChatPrivacy.hidden(currentAccount) : ChatPrivacy.locked(currentAccount)) {
            try {
                result.add(Long.parseLong(s));
            } catch (NumberFormatException ignore) {
            }
        }
        return result;
    }

    private void set(long dialogId, boolean on) {
        if (kind == KIND_HIDDEN) {
            ChatPrivacy.setHidden(currentAccount, dialogId, on);
        } else {
            ChatPrivacy.setLocked(currentAccount, dialogId, on);
        }
        listView.adapter.update(true);
        getNotificationCenter().postNotificationName(org.telegram.messenger.NotificationCenter.dialogsNeedReload);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asButton(ID_ADD, R.drawable.msg_add, kind == KIND_HIDDEN ? "Hide a chat" : "Lock a chat").accent());
        items.add(UItem.asShadow(null));
        ArrayList<Long> ids = ids();
        if (!ids.isEmpty()) {
            for (long id : ids) {
                items.add(UItem.asFilterChat(true, id));
            }
            items.add(UItem.asShadow(kind == KIND_HIDDEN
                    ? "Tap a chat to open it or show it again."
                    : "Tap a chat to remove the lock."));
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_ADD) {
            Bundle args = new Bundle();
            args.putBoolean("onlySelect", true);
            args.putBoolean("checkCanWrite", false);
            args.putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_FORWARD);
            DialogsActivity fragment = new DialogsActivity(args);
            fragment.setDelegate((f, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment) -> {
                for (MessagesStorage.TopicKey key : dids) {
                    set(key.dialogId, true);
                }
                f.finishFragment();
                return true;
            });
            presentFragment(fragment);
        } else if (item.viewType == UniversalAdapter.VIEW_TYPE_FILTER_CHAT) {
            final long did = item.dialogId;
            if (kind == KIND_LOCKED) {
                set(did, false);
                return;
            }
            new AlertDialog.Builder(getParentActivity())
                    .setItems(new CharSequence[]{"Open chat", "Show in chat list"}, (d, which) -> {
                        if (which == 0) {
                            Bundle args = new Bundle();
                            if (DialogObject.isEncryptedDialog(did)) {
                                args.putInt("enc_id", DialogObject.getEncryptedChatId(did));
                            } else if (DialogObject.isUserDialog(did)) {
                                args.putLong("user_id", did);
                            } else {
                                args.putLong("chat_id", -did);
                            }
                            presentFragment(new ChatActivity(args));
                        } else {
                            set(did, false);
                        }
                    })
                    .show();
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}

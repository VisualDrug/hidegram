package org.telegram.messenger.mod;

import android.os.SystemClock;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.BuildVars;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.tgnet.tl.TL_stories;

/**
 * Looks at every outgoing request (tgmod): drops the ones that leak activity
 * (ghost mode, telemetry, link previews) and adjusts a few others.
 */
public final class RequestFilter {

    /** Dialogs the user marked as read by hand -> until when their read receipt may go out. */
    private static final java.util.HashMap<Long, Long> allowedReads = new java.util.HashMap<>();

    private RequestFilter() {
    }

    /** Lets this chat's read receipt through for a short time: the manual "Mark as read" action. */
    public static synchronized void allowReadsFor(long dialogId) {
        allowedReads.put(dialogId, SystemClock.elapsedRealtime() + 10_000);
    }

    private static synchronized boolean readAllowed(TLObject req) {
        long now = SystemClock.elapsedRealtime();
        allowedReads.values().removeIf(until -> until < now);
        long did = readDialogId(req);
        return did != 0 && allowedReads.containsKey(did);
    }

    /** Chat a read request is about, or 0. */
    static long readDialogId(TLObject req) {
        if (req instanceof TLRPC.TL_messages_readHistory) {
            return org.telegram.messenger.DialogObject.getPeerDialogId(((TLRPC.TL_messages_readHistory) req).peer);
        } else if (req instanceof TLRPC.TL_channels_readHistory) {
            TLRPC.InputChannel channel = ((TLRPC.TL_channels_readHistory) req).channel;
            return channel != null ? -channel.channel_id : 0;
        } else if (req instanceof TLRPC.TL_messages_readDiscussion) {
            return org.telegram.messenger.DialogObject.getPeerDialogId(((TLRPC.TL_messages_readDiscussion) req).peer);
        } else if (req instanceof TLRPC.TL_messages_readSavedHistory) {
            return org.telegram.messenger.DialogObject.getPeerDialogId(((TLRPC.TL_messages_readSavedHistory) req).parent_peer);
        } else if (req instanceof TLRPC.TL_messages_readEncryptedHistory) {
            TLRPC.TL_inputEncryptedChat chat = ((TLRPC.TL_messages_readEncryptedHistory) req).peer;
            return chat != null ? org.telegram.messenger.DialogObject.makeEncryptedDialogId(chat.chat_id) : 0;
        }
        return 0;
    }

    /** @return true if the request must not be sent. */
    public static boolean shouldDrop(int account, TLObject req) {
        if (req == null) {
            return false;
        }
        boolean drop = false;

        if (ModConfig.get(ModConfig.GHOST_READ)) {
            drop = (req instanceof TLRPC.TL_messages_readHistory
                    || req instanceof TLRPC.TL_channels_readHistory
                    || req instanceof TLRPC.TL_messages_readDiscussion
                    || req instanceof TLRPC.TL_messages_readEncryptedHistory
                    || req instanceof TLRPC.TL_messages_readSavedHistory)
                    && !readAllowed(req)
                    || req instanceof TLRPC.TL_messages_reportReadMetrics; // how long each channel post was on screen
        }
        if (!drop && ModConfig.get(ModConfig.GHOST_VOICE)) {
            drop = req instanceof TLRPC.TL_messages_readMessageContents
                    || req instanceof TLRPC.TL_channels_readMessageContents;
        }
        if (!drop && ModConfig.get(ModConfig.GHOST_TYPING)) {
            drop = req instanceof TLRPC.TL_messages_setTyping
                    || req instanceof TLRPC.TL_messages_setEncryptedTyping;
        }
        if (!drop && ModConfig.get(ModConfig.GHOST_STORIES)) {
            drop = req instanceof TL_stories.TL_stories_readStories
                    || req instanceof TL_stories.TL_stories_incrementStoryViews;
        }
        if (!drop && ModConfig.get(ModConfig.NO_TELEMETRY)) {
            // Kept on purpose: TL_reportMessagesDelivery. The server asks for it only on some messages (login codes
            // that a service sends through Telegram), and without it the service takes the code for undelivered.
            drop = req instanceof TLRPC.TL_help_saveAppLog
                    || req instanceof TLRPC.TL_messages_reportReadMetrics
                    || req instanceof TLRPC.TL_messages_reportFeedEvents
                    || req instanceof TLRPC.TL_messages_reportMusicListen
                    || req instanceof TL_account.reportSimBindDiagnostics;
        }
        if (!drop && ModConfig.get(ModConfig.NO_LINK_PREVIEW)) {
            drop = req instanceof TL_account.getWebPagePreview;
        }
        if (!drop && ModFeatures.aiDisabled()) {
            drop = req instanceof TLRPC.TL_messages_composeMessageWithAI
                    || req instanceof TLRPC.TL_messages_composeRichMessageWithAI
                    || req instanceof TLRPC.TL_messages_summarizeText
                    || req instanceof TLRPC.TL_messages_transcribeAudio
                    || req instanceof TLRPC.TL_messages_translateText
                    || req instanceof TLRPC.TL_messages_translateRichMessage
                    || req instanceof TLRPC.TL_messages_togglePeerTranslations
                    || req.getClass().getEnclosingClass() == org.telegram.tgnet.tl.TL_aicompose.class;
        }
        if (!drop && ModFeatures.storiesHidden()) {
            drop = req instanceof TL_stories.TL_stories_getAllStories
                    || req instanceof TL_stories.TL_stories_getPeerStories
                    || req instanceof TL_stories.TL_stories_getAllReadPeerStories;
        }
        if (!drop && ModFeatures.miniAppsHidden()) {
            drop = req instanceof TLRPC.TL_messages_getAttachMenuBots;
        }
        if (drop) {
            if (BuildVars.LOGS_ENABLED) {
                FileLog.d("tgmod: dropped " + req.getClass().getSimpleName());
            }
            return true;
        }

        if (ModConfig.get(ModConfig.GHOST_ONLINE)) {
            if (req instanceof TL_account.updateStatus) {
                ((TL_account.updateStatus) req).offline = true;
            } else if (isSend(req)) {
                // the server marks us online when we send something: go back offline right after it.
                // Queued behind the send on the stage queue, and invokeAfterMsg makes the server run it after
                // the send (sends use RequestFlagInvokeAfter too), so there is no online window of a set delay.
                TL_account.updateStatus offline = new TL_account.updateStatus();
                offline.offline = true;
                ConnectionsManager.getInstance(account).sendRequest(offline, null, ConnectionsManager.RequestFlagInvokeAfter);
            }
        }
        if (ModConfig.get(ModConfig.GHOST_READ) && req instanceof TLRPC.TL_messages_getMessagesViews) {
            ((TLRPC.TL_messages_getMessagesViews) req).increment = false; // views are still shown, not counted
        }
        if (ModConfig.get(ModConfig.NO_LINK_PREVIEW)) {
            if (req instanceof TLRPC.TL_messages_sendMessage) {
                ((TLRPC.TL_messages_sendMessage) req).no_webpage = true;
            } else if (req instanceof TLRPC.TL_messages_editMessage) {
                ((TLRPC.TL_messages_editMessage) req).no_webpage = true;
            }
        }
        return false;
    }

    /** Actions after which the server shows us as online. */
    static boolean isSend(TLObject req) {
        return req instanceof TLRPC.TL_messages_sendMessage
                || req instanceof TLRPC.TL_messages_sendMedia
                || req instanceof TLRPC.TL_messages_sendMultiMedia
                || req instanceof TLRPC.TL_messages_sendInlineBotResult
                || req instanceof TLRPC.TL_messages_forwardMessages
                || req instanceof TLRPC.TL_messages_sendScheduledMessages
                || req instanceof TLRPC.TL_messages_sendQuickReplyMessages
                || req instanceof TLRPC.TL_messages_sendEncrypted
                || req instanceof TLRPC.TL_messages_sendEncryptedFile
                || req instanceof TLRPC.TL_messages_sendEncryptedMultiMedia
                || req instanceof TLRPC.TL_messages_sendEncryptedService
                || req instanceof TLRPC.TL_messages_sendReaction
                || req instanceof TLRPC.TL_messages_sendPaidReaction
                || req instanceof TLRPC.TL_messages_sendVote
                || req instanceof TLRPC.TL_messages_editMessage
                || req instanceof TL_stories.TL_stories_sendStory
                || req instanceof TL_stories.TL_stories_editStory
                || req instanceof TL_stories.TL_stories_sendReaction;
    }
}

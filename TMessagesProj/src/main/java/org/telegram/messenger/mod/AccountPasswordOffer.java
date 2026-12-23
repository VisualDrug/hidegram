package org.telegram.messenger.mod;

import android.app.Activity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

/**
 * safegram: after logging in to an account, the first one included, offers once to give it its own password.
 * The pending state lives in prefs (AccountLock), so the offer survives the account switch and a recreated
 * screen right after login, and is cleared only by an answer, so it never comes back after that.
 */
public final class AccountPasswordOffer {

    private static boolean showing;

    private AccountPasswordOffer() {
    }

    /** Called from the main screen's onResume. Shows the offer if this account has one pending. */
    public static void maybeShow(BaseFragment fragment) {
        AndroidUtilities.runOnUIThread(() -> show(fragment), 500); // after the switch / screen transition
    }

    private static void show(BaseFragment fragment) {
        if (fragment == null || showing || fragment.isFinished || fragment.isPaused() || fragment.getParentActivity() == null
                || fragment.getVisibleDialog() != null || !fragment.isLastFragment()) {
            return;
        }
        final int account = fragment.getCurrentAccount();
        if (account != UserConfig.selectedAccount || !AccountLock.isPasswordOfferPending(account)) {
            return;
        }
        if (AndroidUtilities.needShowPasscode() || SharedConfig.isWaitingForPasscodeEnter) {
            return; // the lock screen is up: offer after it
        }
        if (AccountLock.hasLock(account)) {
            AccountLock.clearPasswordOffer(account); // already has one
            return;
        }
        final Activity activity = fragment.getParentActivity();
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Password for this account?")
                .setMessage("The account stays in the list, but opens only with its own password, and its notifications show no names or text.\n\n"
                        + "You can set or change it later in Privacy and Security → Account passwords.")
                .setPositiveButton("Set password", (d, w) -> {
                    AccountLock.clearPasswordOffer(account); // answered: Cancel in the next dialog does not bring it back
                    ModUi.askNewPassword(activity, "Account password", ModUi.NEW_PASSWORD_INFO, account,
                            password -> AccountLock.setPassword(account, password));
                })
                .setNegativeButton("Not now", (d, w) -> AccountLock.clearPasswordOffer(account))
                .create();
        dialog.setOnCancelListener(d -> AccountLock.clearPasswordOffer(account)); // back / outside tap = not now
        dialog.setOnDismissListener(d -> showing = false);
        showing = true;
        fragment.showDialog(dialog);
    }
}

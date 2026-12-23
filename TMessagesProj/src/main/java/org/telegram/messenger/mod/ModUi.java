package org.telegram.messenger.mod;

import android.app.Dialog;
import android.content.Context;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.widget.LinearLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;

/** Password dialogs used by tgmod screens. */
public final class ModUi {

    private ModUi() {
    }

    public static final String NEW_PASSWORD_INFO = "This account will ask for it when you open it. 4 digits make a PIN. "
            + "A forgotten password cannot be restored: only reinstalling the app and logging in again helps.";

    private static org.telegram.ui.Components.OutlineEditText passwordBox(Context context, String hint, boolean pin) {
        org.telegram.ui.Components.OutlineEditText box = new org.telegram.ui.Components.OutlineEditText(context);
        box.setHint(hint != null ? hint : (pin ? "PIN" : "Password"));
        EditTextBoldCursor input = box.getEditText();
        input.setInputType(pin
                ? InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setTransformationMethod(PasswordTransformationMethod.getInstance());
        input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 16);
        return box;
    }

    private static LinearLayout wrap(Context context, org.telegram.ui.Components.OutlineEditText... boxes) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(24), 0, AndroidUtilities.dp(24), 0);
        for (int i = 0; i < boxes.length; i++) {
            layout.addView(boxes[i], LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 58, 0, i == 0 ? 0 : 8, 0, 0));
        }
        return layout;
    }

    /** Shows the retry wait on the field and returns true while the lock screen back-off runs. */
    public static boolean showRetryWait(EditTextBoldCursor input) {
        long wait = SharedConfig.passcodeRetryLeftMs();
        if (wait <= 0) {
            return false;
        }
        input.setText("");
        input.setError("Try again in " + (wait / 1000 + 1) + " s");
        return true;
    }

    /** Asks for this account's own password. Runs onSuccess right away when it has none. */
    public static void askCurrentPassword(Context context, int account, String title, Runnable onSuccess) {
        if (!AccountLock.hasLock(account)) {
            if (context != null) onSuccess.run();
            return;
        }
        askPassword(context, title, password -> AccountLock.checkCurrent(account, password), password -> onSuccess.run());
    }

    /**
     * Before weakening a setting that covers every account. From an account without a password any account's
     * password fits, so a locked account cannot be weakened from an open one. Hidden accounts alone do not
     * make it ask: the question would tell that they exist.
     */
    public static void askSettingsPassword(Context context, int account, Runnable onSuccess) {
        boolean visibleLock = false;
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            visibleLock |= UserConfig.getInstance(a).isClientActivated() && AccountLock.hasLock(a) && !AccountLock.isMarkedHidden(a);
        }
        if (AccountLock.hasLock(account) || !visibleLock) {
            askCurrentPassword(context, account, "Enter this account's password", onSuccess);
            return;
        }
        askPassword(context, "Enter the password of a locked account", password -> AccountLock.findAccount(password) >= 0, password -> onSuccess.run());
    }

    public interface PasswordCheck {
        boolean fits(String password);
    }

    /** Password dialog with the lock screen's back-off; onSuccess gets the password that fitted. */
    public static void askPassword(Context context, String title, PasswordCheck check, Utilities.Callback<String> onSuccess) {
        if (context == null) {
            return;
        }
        // text keyboard always: an account password set under a text passcode must stay typeable after a switch to PIN
        org.telegram.ui.Components.OutlineEditText box = passwordBox(context, "Password", false);
        EditTextBoldCursor input = box.getEditText();
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(title)
                .setView(wrap(context, box))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .setPositiveButton(LocaleController.getString(R.string.OK), null)
                .create();
        dialog.setOnShowListener(d -> {
            dialog.getButton(Dialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                // same back-off as the lock screen: wrong tries here count there too
                if (showRetryWait(input)) {
                    return;
                }
                final String password = input.getText().toString();
                if (check.fits(password)) {
                    SharedConfig.badPasscodeTries = 0;
                    SharedConfig.passcodeRetryInMs = 0;
                    SharedConfig.saveConfig();
                    dialog.dismiss();
                    onSuccess.run(password);
                } else {
                    SharedConfig.increaseBadPasscodeTries();
                    input.setText("");
                    input.setError("Wrong password");
                }
            });
            input.requestFocus();
            AndroidUtilities.showKeyboard(input);
        });
        dialog.show();
    }

    /**
     * Asks twice for a new password that is not used by anything else. 4 digits make a PIN
     * (the lock screen shows the number pad), anything longer a text password. An "already used" answer counts as a wrong try,
     * so the check cannot be used to guess other passwords quickly.
     */
    public static void askNewPassword(Context context, String title, String message, int exceptAccount, Utilities.Callback<String> onDone) {
        if (context == null) {
            return;
        }
        org.telegram.ui.Components.OutlineEditText box = passwordBox(context, "4-digit PIN or password", false);
        org.telegram.ui.Components.OutlineEditText repeatBox = passwordBox(context, "Repeat", false);
        EditTextBoldCursor input = box.getEditText();
        EditTextBoldCursor repeat = repeatBox.getEditText();
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(title)
                .setMessage(message)
                .setView(wrap(context, box, repeatBox))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .setPositiveButton(LocaleController.getString(R.string.OK), null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(Dialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (showRetryWait(input)) {
                repeat.setText("");
                return;
            }
            String password = input.getText().toString();
            String error = null;
            if (password.length() < 4) {
                error = "At least 4 characters";
            } else if (!password.equals(repeat.getText().toString())) {
                repeat.setText("");
                repeat.setError("The passwords do not match");
                return;
            } else if (AccountLock.isPasswordTaken(password, exceptAccount)) {
                SharedConfig.increaseBadPasscodeTries();
                repeat.setText("");
                error = "This password is already used";
            }
            if (error != null) {
                input.setError(error);
                return;
            }
            dialog.dismiss();
            onDone.run(password);
        }));
        dialog.show();
    }
}

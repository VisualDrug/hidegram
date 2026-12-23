package org.telegram.ui;

import android.content.Context;
import android.view.View;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.mod.AccountLock;
import org.telegram.messenger.mod.ModUi;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.AlertsCreator;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.Wallet.GramWallet;
import org.telegram.ui.Wallet.GramWalletStorage;

import java.util.ArrayList;

/**
 * hidegram: "Account passwords" (in place of Telegram's Passcode Lock) and "Hidden accounts".
 * Both list only the accounts that may be shown right now, so neither page tells that others are hidden.
 */
public class ModAccountsActivity extends UniversalFragment {

    public static final int KIND_PASSWORDS = 0;
    public static final int KIND_HIDDEN = 1;

    private static final int ID_AUTO_LOCK = 1;
    private static final int ID_SCREEN_CAPTURE = 2;
    private static final int ID_WALLET_PASSWORD = 3;
    private static final int ID_WALLET_FINGERPRINT = 4;
    private static final int ID_OPEN_HIDDEN = 5;
    /** Rows of accounts: this plus the account number. */
    private static final int ID_ACCOUNT = 100;

    private static final int[] AUTO_LOCK_SECONDS = {0, 60, 60 * 5, 60 * 60, 60 * 60 * 5};

    private final int kind;

    public ModAccountsActivity(int kind) {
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
        update();
    }

    private void update() {
        if (listView != null) {
            listView.adapter.update(true);
        }
    }

    @Override
    protected CharSequence getTitle() {
        return kind == KIND_HIDDEN ? "Hidden accounts" : "Account passwords";
    }

    private static String name(int account) {
        return UserObject.getUserName(UserConfig.getInstance(account).getCurrentUser());
    }

    private static String autoLockText(int seconds) {
        if (seconds == 0) {
            return LocaleController.getString(R.string.AutoLockDisabled);
        }
        return LocaleController.formatString(R.string.AutoLockInTime, seconds < 60 * 60
                ? LocaleController.formatPluralString("Minutes", seconds / 60)
                : LocaleController.formatPluralString("Hours", seconds / 60 / 60));
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader("Accounts"));
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            // the opened account is listed even when it is hidden: its owner is inside
            if (!UserConfig.getInstance(a).isClientActivated() || a != currentAccount && AccountLock.isHidden(a)) {
                continue;
            }
            if (kind == KIND_HIDDEN) {
                items.add(UItem.asCheck(ID_ACCOUNT + a, name(a)).setChecked(AccountLock.isMarkedHidden(a)));
            } else {
                items.add(UItem.asButton(ID_ACCOUNT + a, name(a), AccountLock.hasLock(a) ? "On" : "Off"));
            }
        }
        if (kind == KIND_HIDDEN) {
            items.add(UItem.asShadow("A hidden account is not in the account list, and its notifications do not name it. It needs its own password. To open it, enter that password on any lock screen or here. To show it again, open it and switch it off on this page. All accounts can be hidden: the app then opens on a password screen without names."));
            items.add(UItem.asButton(ID_OPEN_HIDDEN, "Open a hidden account"));
            items.add(UItem.asShadow(null));
            return;
        }
        items.add(UItem.asShadow("An account with a password stays in the account list but opens only with its own password. Until then its notifications and widgets show no names or text. Accounts without a password open at once."));

        items.add(UItem.asButton(ID_AUTO_LOCK, LocaleController.getString(R.string.AutoLock), autoLockText(SharedConfig.autoLockIn)));
        items.add(UItem.asShadow("How long after leaving the app the opened account asks for its password again. Going to another account locks it at once."));

        items.add(UItem.asCheck(ID_SCREEN_CAPTURE, LocaleController.getString(R.string.ScreenCaptureShowContent)).setChecked(SharedConfig.allowScreenCapture));
        items.add(UItem.asShadow("When off, a locked account cannot be captured in screenshots and is blank in recent apps."));

        if (AccountLock.hasLock(currentAccount) && getMessagesController().config.walletAvailable.get()) {
            final GramWallet wallet = GramWallet.getInstance(currentAccount);
            items.add(UItem.asHeader(LocaleController.getString(R.string.WalletLock)));
            items.add(UItem.asCheck(ID_WALLET_PASSWORD, LocaleController.getString(R.string.WalletConfirmWithPasscode)).setChecked(wallet.needsPasscode()));
            if (GramWalletStorage.deviceHasFingerprint(ApplicationLoader.applicationContext)) {
                items.add(UItem.asCheck(ID_WALLET_FINGERPRINT, LocaleController.getString(R.string.WalletConfirmWithFingerprint)).setChecked(wallet.canSend() && wallet.needsFingerprint()));
            }
            items.add(UItem.asShadow(null));
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id >= ID_ACCOUNT) {
            final int account = item.id - ID_ACCOUNT;
            if (kind == KIND_HIDDEN) {
                onHideClick(account);
            } else {
                onPasswordClick(account);
            }
            return;
        }
        switch (item.id) {
            case ID_AUTO_LOCK:
                ModUi.askSettingsPassword(getParentActivity(), currentAccount, this::showAutoLock);
                break;
            case ID_SCREEN_CAPTURE:
                if (SharedConfig.allowScreenCapture) {
                    setScreenCapture(false);
                } else {
                    ModUi.askSettingsPassword(getParentActivity(), currentAccount, () -> setScreenCapture(true));
                }
                break;
            case ID_WALLET_PASSWORD: {
                final GramWallet wallet = GramWallet.getInstance(currentAccount);
                if (wallet.needsPasscode()) {
                    ModUi.askCurrentPassword(getParentActivity(), currentAccount, "Enter this account's password", () -> {
                        wallet.setNeedsPasscode(false);
                        update();
                    });
                } else {
                    wallet.setNeedsPasscode(true);
                    update();
                }
                break;
            }
            case ID_WALLET_FINGERPRINT: {
                final GramWallet wallet = GramWallet.getInstance(currentAccount);
                wallet.setNeedsFingerprint(!wallet.needsFingerprint(), success -> update()); // asks for the fingerprint itself
                break;
            }
            case ID_OPEN_HIDDEN:
                ModUi.askPassword(getParentActivity(), "Password of the hidden account",
                        password -> AccountLock.findHiddenAccount(password) >= 0,
                        password -> AccountLock.openAccount(AccountLock.findHiddenAccount(password)));
                break;
        }
    }

    private void onPasswordClick(int account) {
        if (!AccountLock.hasLock(account)) {
            askNewPassword(account, null);
            return;
        }
        ModUi.askCurrentPassword(getParentActivity(), account, "Password of " + name(account), () -> {
            if (getParentActivity() == null) {
                return;
            }
            showDialog(new AlertDialog.Builder(getParentActivity())
                    .setTitle(name(account))
                    .setItems(new CharSequence[]{"Change password", "Remove password"}, (d, which) -> {
                        if (which == 0) {
                            askNewPassword(account, null);
                        } else {
                            confirmRemove(account);
                        }
                    })
                    .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                    .create());
        });
    }

    private void askNewPassword(int account, Runnable then) {
        ModUi.askNewPassword(getParentActivity(), name(account), ModUi.NEW_PASSWORD_INFO, account, password -> {
            AccountLock.setPassword(account, password);
            update();
            if (then != null) {
                then.run();
            }
        });
    }

    private void confirmRemove(int account) {
        showDialog(new AlertDialog.Builder(getParentActivity())
                .setTitle("Remove password")
                .setMessage(AccountLock.isMarkedHidden(account)
                        ? "The account will open without a password and will be in the account list again."
                        : "The account will open without a password.")
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .setPositiveButton("Remove", (d, w) -> {
                    AccountLock.removePassword(account);
                    update();
                })
                .create());
    }

    private void onHideClick(int account) {
        if (AccountLock.isMarkedHidden(account)) {
            ModUi.askCurrentPassword(getParentActivity(), account, "Password of " + name(account), () -> {
                AccountLock.setHidden(account, false);
                update();
            });
            return;
        }
        if (!AccountLock.hasLock(account)) {
            askNewPassword(account, () -> hide(account));
            return;
        }
        ModUi.askPassword(getParentActivity(), "Password of " + name(account), password -> AccountLock.checkCurrent(account, password), password -> {
            if (AccountLock.isPasswordTaken(password, account)) {
                // possible after the update from the single app passcode: the lock screen could not tell the accounts apart
                AlertsCreator.showSimpleAlert(this, "Another account has the same password. Set a different one for this account first.");
                return;
            }
            hide(account);
        });
    }

    private void hide(int account) {
        AccountLock.setHidden(account, true);
        update();
    }

    private void setScreenCapture(boolean allow) {
        SharedConfig.allowScreenCapture = allow;
        SharedConfig.saveConfig();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetPasscode, false);
        update();
    }

    private void showAutoLock() {
        if (getParentActivity() == null) {
            return;
        }
        final CharSequence[] names = new CharSequence[AUTO_LOCK_SECONDS.length];
        for (int i = 0; i < names.length; i++) {
            names[i] = autoLockText(AUTO_LOCK_SECONDS[i]);
        }
        showDialog(new AlertDialog.Builder(getParentActivity())
                .setTitle(LocaleController.getString(R.string.AutoLock))
                .setItems(names, (d, which) -> {
                    SharedConfig.autoLockIn = AUTO_LOCK_SECONDS[which];
                    SharedConfig.saveConfig();
                    update();
                })
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null)
                .create());
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}

/*
 * This is the source code of Telegram for Android v. 1.3.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

package org.telegram.messenger;

import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.IBinder;

public class NotificationsService extends Service {

    @Override
    public void onCreate() {
        super.onCreate();
        ApplicationLoader.postInitApplication();
        startInForeground();
    }

    /** safegram: a plain background service is killed within a minute on Android 8+; a foreground one stays. */
    private void startInForeground() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                startForeground(org.telegram.messenger.mod.ModNotifications.SERVICE_NOTIFICATION_ID,
                        org.telegram.messenger.mod.ModNotifications.serviceNotification(),
                        android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(org.telegram.messenger.mod.ModNotifications.SERVICE_NOTIFICATION_ID,
                        org.telegram.messenger.mod.ModNotifications.serviceNotification());
            }
        } catch (Throwable e) {
            FileLog.e(e); // not allowed from the background (battery optimization on): runs as a plain service
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startInForeground();
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    public void onDestroy() {
        super.onDestroy();
        SharedPreferences preferences = MessagesController.getGlobalNotificationsSettings();
        if (preferences.getBoolean("pushService", true)) {
            Intent intent = new Intent("org.telegram.start");
            intent.setPackage(getPackageName());
            sendBroadcast(intent);
        }
    }
}

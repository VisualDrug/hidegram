package org.telegram.messenger.mod;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.ui.LaunchActivity;

/**
 * safegram notifications that do not come from a chat: the neutral "new message" of a hidden
 * account and the ongoing notification that keeps the background connection alive.
 */
public final class ModNotifications {

    /** Shared channel for hidden accounts and accounts with their own password: says nothing about them. */
    private static final String MESSAGES_CHANNEL = "messages";
    /** Channel id of older builds; its id and name named the feature. */
    private static final String OLD_HIDDEN_CHANNEL = "safegram_hidden";
    private static final String SERVICE_CHANNEL = "safegram_service";
    public static final int SERVICE_NOTIFICATION_ID = 0x5afe;

    private ModNotifications() {
    }

    private static Context context() {
        return ApplicationLoader.applicationContext;
    }

    /** Opens the app as a launcher tap does: no account or chat in the intent, so nothing hidden is revealed. */
    private static PendingIntent openAppIntent() {
        Intent intent = new Intent(context(), LaunchActivity.class);
        intent.setAction(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_LAUNCHER);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return PendingIntent.getActivity(context(), 0x5afe, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void ensureChannel(String id, String name, int importance) {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager nm = (NotificationManager) context().getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm.getNotificationChannel(id) == null) {
            NotificationChannel channel = new NotificationChannel(id, name, importance);
            channel.setShowBadge(false);
            channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
            nm.createNotificationChannel(channel);
        }
    }

    /** "safegram: new message" for an account that is hidden right now. Says nothing about the account or chat. */
    public static void showHiddenAccount(int notificationId, boolean alert) {
        try {
            Notification n = new NotificationCompat.Builder(context(), messagesChannel())
                    .setSmallIcon(R.drawable.notification)
                    .setContentTitle("hidegram")
                    .setContentText("New message")
                    .setContentIntent(openAppIntent())
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(!alert)
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .build();
            NotificationManagerCompat.from(context()).notify(notificationId, n);
        } catch (SecurityException e) {
            FileLog.e(e); // notifications permission not granted
        }
    }

    /** The shared, neutrally named channel ("Messages", no group). */
    public static String messagesChannel() {
        ensureChannel(MESSAGES_CHANNEL, "Messages", NotificationManager.IMPORTANCE_HIGH);
        return MESSAGES_CHANNEL;
    }

    /** Removes the channel older builds used for hidden accounts. */
    public static void deleteOldChannels() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) context().getSystemService(Context.NOTIFICATION_SERVICE);
            nm.deleteNotificationChannel(OLD_HIDDEN_CHANNEL);
        }
    }

    /** Ongoing, silent notification required to keep the background connection service running. */
    public static Notification serviceNotification() {
        ensureChannel(SERVICE_CHANNEL, "Background connection", NotificationManager.IMPORTANCE_MIN);
        return new NotificationCompat.Builder(context(), SERVICE_CHANNEL)
                .setSmallIcon(R.drawable.notification)
                .setContentTitle("hidegram")
                .setContentText("Connected")
                .setContentIntent(openAppIntent())
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .build();
    }

    public static boolean isIgnoringBatteryOptimizations() {
        PowerManager pm = (PowerManager) context().getSystemService(Context.POWER_SERVICE);
        return pm == null || pm.isIgnoringBatteryOptimizations(context().getPackageName());
    }

    /** System dialog that lets the app run in the background without being put to sleep. */
    public static Intent batteryOptimizationIntent() {
        Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
        intent.setData(android.net.Uri.parse("package:" + context().getPackageName()));
        return intent;
    }
}

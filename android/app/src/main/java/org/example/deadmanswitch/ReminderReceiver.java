package org.example.deadmanswitch;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import java.util.concurrent.TimeUnit;

public final class ReminderReceiver extends BroadcastReceiver {
    private static final String CHANNEL = "check-in-reminders", FIRE = "org.example.deadmanswitch.REMINDER";
    private static final int NOTIFICATION_ID = 7321;

    static void createChannel(Context context) {
        if (Build.VERSION.SDK_INT >= 26) {
            var manager = context.getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Check-in reminders", NotificationManager.IMPORTANCE_DEFAULT));
        }
    }

    static void update(Context context, long lastReset, long dueAt, int hours, boolean sent) {
        var prefs = context.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
        boolean changed = prefs.getLong("reminder_last_reset", 0) != lastReset || prefs.getLong("reminder_due_at", 0) != dueAt || prefs.getInt("reminder_hours", 24) != hours || prefs.getBoolean("reminder_sent", false) != sent;
        var edit = prefs.edit().putLong("reminder_last_reset", lastReset).putLong("reminder_due_at", dueAt).putInt("reminder_hours", hours).putBoolean("reminder_sent", sent);
        if (changed) edit.putLong("reminder_next_at", firstReminder(lastReset, dueAt, hours, sent));
        edit.apply();
        schedule(context);
    }

    private static long firstReminder(long lastReset, long dueAt, int hours, boolean sent) {
        long latest = dueAt - 60;
        if (sent || hours <= 0 || lastReset <= 0 || latest <= System.currentTimeMillis() / 1000) return 0;
        long next = Math.min(lastReset + TimeUnit.HOURS.toSeconds(hours), latest);
        return next > System.currentTimeMillis() / 1000 ? next : Math.min(System.currentTimeMillis() / 1000 + 60, latest);
    }

    private static PendingIntent alarmIntent(Context context) {
        Intent intent = new Intent(context, ReminderReceiver.class).setAction(FIRE);
        return PendingIntent.getBroadcast(context, NOTIFICATION_ID, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void schedule(Context context) {
        var prefs = context.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
        long next = prefs.getLong("reminder_next_at", 0), dueAt = prefs.getLong("reminder_due_at", 0);
        if (next <= 0 || dueAt <= System.currentTimeMillis() / 1000 || prefs.getBoolean("reminder_sent", false)) { cancel(context); return; }
        long triggerAt = Math.max(next * 1000, System.currentTimeMillis() + 1000);
        if (triggerAt >= (dueAt - 30) * 1000) { cancel(context); return; }
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, alarmIntent(context));
    }

    private static void cancel(Context context) {
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        manager.cancel(alarmIntent(context));
    }

    @Override public void onReceive(Context context, Intent intent) {
        var prefs = context.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
        long next = prefs.getLong("reminder_next_at", 0), dueAt = prefs.getLong("reminder_due_at", 0), now = System.currentTimeMillis() / 1000;
        int hours = prefs.getInt("reminder_hours", 24);
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) { schedule(context); return; }
        if (next <= 0 || dueAt <= now || prefs.getBoolean("reminder_sent", false)) { cancel(context); return; }
        if (now + 5 < next) { schedule(context); return; }
        createChannel(context);
        if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            long remaining = dueAt - now;
            String when = remaining < 3600 ? Math.max(1, remaining / 60) + " minutes" : remaining < 86400 ? remaining / 3600 + " hours" : remaining / 86400 + " days";
            Intent open = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent content = PendingIntent.getActivity(context, NOTIFICATION_ID, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder builder = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(context, CHANNEL) : new Notification.Builder(context);
            Notification notification = builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("A little check-in nudge").setContentText("Your switch is due in " + when + ". Tap to check in.").setContentIntent(content).setAutoCancel(true).build();
            context.getSystemService(NotificationManager.class).notify(NOTIFICATION_ID, notification);
        }
        long latest = dueAt - 60;
        long following = Math.min(now + TimeUnit.HOURS.toSeconds(hours), latest);
        prefs.edit().putLong("reminder_next_at", following > now ? following : 0).apply();
        schedule(context);
    }
}

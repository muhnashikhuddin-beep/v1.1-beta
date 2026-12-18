package com.kalender.falak;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class PrayerAlarmReceiver extends BroadcastReceiver {

    public static final String ACTION_PRAYER_ALARM = "com.kalender.falak.ACTION_PRAYER_ALARM";
    public static final String ACTION_STOP_PRAYER_SOUND = "com.kalender.falak.ACTION_STOP_PRAYER_SOUND";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        final String action = intent.getAction();
        final Context appCtx = context.getApplicationContext();

        try {
            if (ACTION_STOP_PRAYER_SOUND.equals(action)) {
                PrayerAudioService.stopPlayback(appCtx);
                return;
            }

            if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                    || "android.intent.action.QUICKBOOT_POWERON".equals(action)
                    || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                    || Intent.ACTION_TIME_CHANGED.equals(action)
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
                    || Intent.ACTION_DATE_CHANGED.equals(action)) {
                final PendingResult pr = goAsync();
                FalakWidgetProvider.runInBackground(() -> {
                    try {
                        PrayerAlarmScheduler.scheduleNextAlarm(appCtx);
                        FalakWidgetProvider.updateAllWidgets(appCtx);
                        FalakLiveNotifService.refreshIfRunning(appCtx);
                    } catch (Throwable ignored) {
                    } finally {
                        try { pr.finish(); } catch (Throwable ignored) {}
                    }
                });
                return;
            }

            if (ACTION_PRAYER_ALARM.equals(action)) {
                String prayerKey = intent.getStringExtra("prayerKey");
                String prayerName = intent.getStringExtra("prayerName");
                String timeStr = intent.getStringExtra("timeStr");
                String location = intent.getStringExtra("location");
                String toneId = intent.getStringExtra("toneId");

                if (prayerName == null || prayerName.isEmpty()) prayerName = "Sholat";
                if (timeStr == null) timeStr = "";
                if (location == null || location.isEmpty()) location = "Kalender Falak";
                if (toneId == null || toneId.isEmpty()) toneId = "default";

                PrayerAudioService.startPrayerPlayback(
                        appCtx, prayerKey, prayerName, timeStr, location, toneId);

                final PendingResult pr = goAsync();
                FalakWidgetProvider.runInBackground(() -> {
                    try {
                        FalakWidgetProvider.updateAllWidgets(appCtx);
                        FalakLiveNotifService.refreshIfRunning(appCtx);
                        FalakWidgetProvider.ensureBackgroundSchedules(appCtx);
                        PrayerAlarmScheduler.scheduleNextAlarm(appCtx);
                    } catch (Throwable ignored) {
                    } finally {
                        try { pr.finish(); } catch (Throwable ignored) {}
                    }
                });
            }
        } catch (Throwable ignored) {
        }
    }
}

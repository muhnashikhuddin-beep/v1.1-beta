package com.kalender.falak;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

public class PrayerAudioService extends Service {

    public static final String ACTION_PLAY_PRAYER = "com.kalender.falak.ACTION_PLAY_PRAYER";
    public static final String ACTION_STOP_PRAYER = "com.kalender.falak.ACTION_STOP_PRAYER";
    public static final String CHANNEL_ID = "kalender_falak_prayer_ch_v1";
    public static final int NOTIF_ID = 4201;

    private static final long WAKELOCK_TIMEOUT_MS = 6L * 60L * 1000L;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wakeLock;
    private int latestStartId = -1;

    public static void startPrayerPlayback(
            Context context,
            String prayerKey,
            String prayerName,
            String timeStr,
            String location,
            String toneId) {
        if (context == null) return;
        Context appCtx = context.getApplicationContext();
        Intent svc = new Intent(appCtx, PrayerAudioService.class);
        svc.setAction(ACTION_PLAY_PRAYER);
        svc.putExtra("prayerKey", prayerKey);
        svc.putExtra("prayerName", prayerName);
        svc.putExtra("timeStr", timeStr);
        svc.putExtra("location", location);
        svc.putExtra("toneId", toneId);

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appCtx.startForegroundService(svc);
            } else {
                appCtx.startService(svc);
            }
        } catch (Throwable e) {
            showFallbackNotification(appCtx, prayerKey, prayerName, timeStr, location);
            PrayerSoundPlayer.playTone(appCtx, toneId, false);
        }
    }

    public static void stopPlayback(Context context) {
        PrayerSoundPlayer.stop();
        if (context == null) return;
        Context appCtx = context.getApplicationContext();
        try {
            NotificationManager nm = (NotificationManager) appCtx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_ID);
        } catch (Throwable ignored) {
        }
        try {
            appCtx.stopService(new Intent(appCtx, PrayerAudioService.class));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        latestStartId = startId;

        if (intent != null && ACTION_STOP_PRAYER.equals(intent.getAction())) {
            PrayerSoundPlayer.stop();
            stopForegroundSafe(true);
            cancelNotif();
            releaseWakeLock();
            stopSelf();
            return START_NOT_STICKY;
        }

        String prayerKey = intent != null ? intent.getStringExtra("prayerKey") : null;
        String prayerName = intent != null ? intent.getStringExtra("prayerName") : null;
        String timeStr = intent != null ? intent.getStringExtra("timeStr") : null;
        String location = intent != null ? intent.getStringExtra("location") : null;
        String toneId = intent != null ? intent.getStringExtra("toneId") : null;

        if (prayerName == null || prayerName.isEmpty()) prayerName = "Sholat";
        if (timeStr == null) timeStr = "";
        if (location == null || location.isEmpty()) location = "Kalender Falak";
        if (toneId == null || toneId.isEmpty()) toneId = "default";

        Notification notif = buildNotification(this, prayerKey, prayerName, timeStr, location);
        startForegroundSafe(notif);
        acquireWakeLock();

        final int expectedStartId = startId;
        PrayerSoundPlayer.playTone(this, toneId, false, () -> mainHandler.post(() -> {
            if (expectedStartId != latestStartId) return;
            releaseWakeLock();
            stopForegroundSafe(false);
            stopSelf(expectedStartId);
        }));

        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        releaseWakeLock();
        super.onDestroy();
    }

    private void startForegroundSafe(Notification notif) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIF_ID, notif);
            }
        } catch (Throwable ignored) {
        }
    }

    private void stopForegroundSafe(boolean removeNotification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(removeNotification ? STOP_FOREGROUND_REMOVE : STOP_FOREGROUND_DETACH);
            } else {
                stopForeground(removeNotification);
            }
        } catch (Throwable ignored) {
        }
    }

    private void cancelNotif() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_ID);
        } catch (Throwable ignored) {
        }
    }

    private void acquireWakeLock() {
        try {
            if (wakeLock == null) {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KalenderFalak:PrayerAudioLock");
                    wakeLock.setReferenceCounted(false);
                }
            }
            if (wakeLock != null) {
                wakeLock.acquire(WAKELOCK_TIMEOUT_MS);
            }
        } catch (Throwable ignored) {
        }
    }

    private void releaseWakeLock() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "Notifikasi Waktu Sholat",
                    NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Pengingat otomatis waktu Imsak dan Sholat 5 Waktu");
            ch.setSound(null, null);
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        } catch (Throwable ignored) {
        }
    }

    private static Notification buildNotification(
            Context context, String prayerKey, String prayerName, String timeStr, String location) {
        ensureChannel(context);

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.putExtra(FalakWidgetProvider.EXTRA_OPEN_TAB, "sholat");
        openIntent.putExtra("stop_prayer_sound", true);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(
                context, 4202, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stopIntent = new Intent(context, PrayerAlarmReceiver.class);
        stopIntent.setAction(PrayerAlarmReceiver.ACTION_STOP_PRAYER_SOUND);
        PendingIntent stopPi = PendingIntent.getBroadcast(
                context, 4203, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = "imsak".equals(prayerKey)
                ? ("Waktu Imsak • " + timeStr)
                : ("Waktu " + prayerName + " Telah Tiba • " + timeStr);
        String body = location + " • Ketuk untuk membuka Jadwal Sholat";

        Notification.Builder b = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ? new Notification.Builder(context, CHANNEL_ID)
                : new Notification.Builder(context);

        b.setSmallIcon(R.drawable.ic_cal_gold)
                .setContentTitle(title)
                .setContentText(body)
                .setCategory(Notification.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setContentIntent(openPi)
                .setDeleteIntent(stopPi)
                .addAction(0, "Matikan Suara", stopPi);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            b.setPriority(Notification.PRIORITY_HIGH);
        }

        return b.build();
    }

    private static void showFallbackNotification(
            Context context, String prayerKey, String prayerName, String timeStr, String location) {
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            nm.notify(NOTIF_ID, buildNotification(context, prayerKey, prayerName, timeStr, location));
        } catch (Throwable ignored) {
        }
    }
}

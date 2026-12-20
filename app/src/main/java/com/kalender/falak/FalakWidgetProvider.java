package com.kalender.falak;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FalakWidgetProvider extends AppWidgetProvider {

    public static final String PREFS_NAME = "kalender_falak_widget_prefs";
    public static final String KEY_PAYLOAD = "widget_json_payload";
    public static final String ACTION_REFRESH = "com.kalender.falak.ACTION_REFRESH_WIDGET";
    private static final String ACTION_TICK = "com.kalender.falak.ACTION_WIDGET_MINUTE_TICK";
    public static final String EXTRA_OPEN_TAB = "open_tab";
    private static final ExecutorService BG_EXEC = Executors.newSingleThreadExecutor();
    private static final String TAG = "FalakWidget";
    // Cache is process-local: after restart, send one complete layout again.
    private static final Map<Integer, RenderState> RENDER_CACHE = new HashMap<>();
    private static final class RenderState {
        final List<Object> signature;
        final String countdown;
        RenderState(List<Object> signature, String countdown) {
            this.signature = signature;
            this.countdown = countdown;
        }
    }

    public static void runInBackground(Runnable task) {
        if (task == null) return;
        try {
            BG_EXEC.execute(task);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        if (context == null || appWidgetManager == null || appWidgetIds == null) return;
        final Context appCtx = context.getApplicationContext();
        final int[] idsCopy = appWidgetIds.clone();
        final PendingResult pr = goAsync();
        runInBackground(() -> {
            try {
                AppWidgetManager mgr = AppWidgetManager.getInstance(appCtx);
                for (int appWidgetId : idsCopy) {
                    updateAppWidgetSafe(appCtx, mgr, appWidgetId, false);
                }
                ensureBackgroundSchedules(appCtx);
            } catch (Throwable ignored) {
            } finally {
                try { pr.finish(); } catch (Throwable ignored) {}
            }
        });
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager, int appWidgetId, Bundle newOptions) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions);
        if (context == null) return;
        final Context appCtx = context.getApplicationContext();
        final PendingResult pr = goAsync();
        runInBackground(() -> {
            try {
                updateAppWidgetSafe(appCtx, AppWidgetManager.getInstance(appCtx), appWidgetId, false);
                ensureBackgroundSchedules(appCtx);
            } finally {
                if (pr != null) pr.finish();
            }
        });
    }

    @Override
    public void onEnabled(Context context) {
        super.onEnabled(context);
        if (context == null) return;
        // onUpdate performs the initial render; do not draw twice on first placement.
        ensureBackgroundSchedules(context.getApplicationContext());
    }

    static int[] allWidgetIds(Context context, AppWidgetManager mgr) {
        java.util.ArrayList<Integer> list = new java.util.ArrayList<>();
        for (Class<?> type : new Class<?>[]{FalakWidgetProvider.class, FalakWidgetCenterProvider.class, FalakWidgetCompactProvider.class}) {
            int[] ids = mgr.getAppWidgetIds(new ComponentName(context,type));
            if (ids != null) for (int id : ids) list.add(id);
        }
        int[] out = new int[list.size()];
        for (int i=0;i<out.length;i++) out[i]=list.get(i);
        return out;
    }
    private static boolean hasFullWidgets(Context context, AppWidgetManager mgr) {
        int[] ids = mgr.getAppWidgetIds(new ComponentName(context, FalakWidgetProvider.class));
        if (ids != null && ids.length > 0) return true;
        int[] cIds = mgr.getAppWidgetIds(new ComponentName(context, FalakWidgetCompactProvider.class));
        return cIds != null && cIds.length > 0;
    }
    static String widgetModeFor(AppWidgetManager mgr,int id) {
        android.appwidget.AppWidgetProviderInfo info = mgr.getAppWidgetInfo(id);
        String name = info == null || info.provider == null ? "" : info.provider.getClassName();
        if (name.endsWith("FalakWidgetCenterProvider")) return "center";
        if (name.endsWith("FalakWidgetCompactProvider")) return "compact";
        return "full";
    }
    public static boolean hasAnyActiveWidgets(Context context) {
        try {
            if (context == null) return false;
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            if (mgr == null) return false;
            int[] ids1 = allWidgetIds(context,mgr);
            return (ids1 != null && ids1.length > 0);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void cleanupSchedulesIfNoWidgets(Context context) {
        try {
            if (!hasAnyActiveWidgets(context)) {
                cancelRefresh(context);
                FalakWidgetJobService.cancelWatchdog(context);
            }
        } catch (Throwable ignored) {
        }
    }

    static String instanceStyleKey(int id) { return "widget_style_instance_" + id; }

    static JSONObject resolveWidgetStyle(SharedPreferences prefs, JSONObject payload, String mode, int id) {
        JSONObject merged = new JSONObject();
        try {
            JSONObject defaults = payload == null ? null : payload.optJSONObject("widgetStyles");
            JSONObject source = defaults == null ? null : defaults.optJSONObject(mode);
            if (source == null && payload != null) source = payload.optJSONObject("widgetStyle");
            if (source != null) { java.util.Iterator<String> keys = source.keys(); while (keys.hasNext()) { String key = keys.next(); merged.put(key, source.get(key)); } }
            JSONObject overrides = new JSONObject(prefs.getString(instanceStyleKey(id), "{}"));
            java.util.Iterator<String> keys = overrides.keys(); while (keys.hasNext()) { String key = keys.next(); merged.put(key, overrides.get(key)); }
        } catch (Exception ignored) {}
        return merged;
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        super.onDeleted(context, appWidgetIds);
        if (appWidgetIds != null) {
            runInBackground(() -> {
                for (int id : appWidgetIds) { RENDER_CACHE.remove(id); context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().remove(instanceStyleKey(id)).apply(); }
                updateAllWidgets(context.getApplicationContext(), false);
                ensureBackgroundSchedules(context.getApplicationContext());
            });
        }
    }

    @Override
    public void onDisabled(Context context) {
        super.onDisabled(context);
        cleanupSchedulesIfNoWidgets(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            super.onReceive(context, intent);
            String action = intent != null ? intent.getAction() : null;
            if (context != null && (ACTION_REFRESH.equals(action)
                    || ACTION_TICK.equals(action)
                    || Intent.ACTION_BOOT_COMPLETED.equals(action)
                    || "android.intent.action.QUICKBOOT_POWERON".equals(action)
                    || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                    || Intent.ACTION_USER_PRESENT.equals(action)
                    || Intent.ACTION_TIME_CHANGED.equals(action)
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(action)
                    || Intent.ACTION_DATE_CHANGED.equals(action))) {
                final Context appCtx = context.getApplicationContext();
                final PendingResult pr = goAsync();
                runInBackground(() -> {
                    try {
                        updateAllWidgets(appCtx, ACTION_TICK.equals(action));
                        ensureBackgroundSchedules(appCtx);
                        if (!ACTION_TICK.equals(action)) PrayerAlarmScheduler.scheduleNextAlarm(appCtx);
                    } catch (Throwable ignored) {
                    } finally {
                        try { pr.finish(); } catch (Throwable ignored) {}
                    }
                });
            }
        } catch (Throwable ignored) {
        }
    }

    public static void ensureBackgroundSchedules(Context context) {
        try {
            if (hasAnyActiveWidgets(context)) FalakWidgetJobService.scheduleWatchdog(context);
            else cleanupSchedulesIfNoWidgets(context);
        } catch (Throwable ignored) {
        }
    }

    public static void updateAllWidgetsAsync(Context context) {
        if (context == null) return;
        final Context appCtx = context.getApplicationContext();
        runInBackground(() -> updateAllWidgets(appCtx));
    }

    public static void updateAllWidgets(Context context) {
        updateAllWidgets(context, true);
    }

    static void refreshForWatchdog(Context context) {
        updateAllWidgets(context, false);
        ensureBackgroundSchedules(context);
    }

    private static void updateAllWidgets(Context context, boolean allowPartial) {
        try {
            if (context == null) return;
            AppWidgetManager mgr = AppWidgetManager.getInstance(context);
            if (mgr == null) return;
            int[] ids = allWidgetIds(context,mgr);
            if (ids != null && ids.length > 0) {
                for (int id : ids) {
                    updateAppWidgetSafe(context, mgr, id, allowPartial);
                }
                if (!hasFullWidgets(context, mgr)) cancelMinuteRefresh(context);
            } else {
                RENDER_CACHE.clear();
                cleanupSchedulesIfNoWidgets(context);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Widget refresh failed", e);
        }
    }

    private static void updateAppWidgetSafe(Context context, AppWidgetManager mgr, int appWidgetId, boolean allowPartial) {
        if (mgr == null) return;
        try {
            updateAppWidget(context, mgr, appWidgetId, allowPartial);
        } catch (RuntimeException e) {
            RENDER_CACHE.remove(appWidgetId);
            Log.w(TAG, "Widget render failed for id " + appWidgetId, e);
        }
    }

    private static void scheduleExactRefreshAt(Context context, long triggerAtEpochMs) {
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(context, FalakWidgetProvider.class);
            i.setAction(ACTION_REFRESH);
            PendingIntent pi = PendingIntent.getBroadcast(
                    context, 1001, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            long minFuture = System.currentTimeMillis() + 1000L;
            long target = Math.max(minFuture, triggerAtEpochMs);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pi);
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pi);
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, target, pi);
            }
        } catch (Exception ignored) {
        }
    }

    private static void scheduleMinuteRefresh(Context context, long triggerAtEpochMs) {
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(context, FalakWidgetProvider.class).setAction(ACTION_TICK);
            PendingIntent pi = PendingIntent.getBroadcast(context, 1002, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            long target = Math.max(System.currentTimeMillis() + 1000L, triggerAtEpochMs);
            // RTC is non-wakeup: keep the widget current when visible without waking
            // the phone every minute. Exact wakeup is reserved for prayer transitions.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
                try {
                    am.setExact(AlarmManager.RTC, target, pi);
                    return;
                } catch (SecurityException ignored) {}
            }
            am.set(AlarmManager.RTC, target, pi);
        } catch (Exception ignored) {}
    }

    private static void cancelMinuteRefresh(Context context) {
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            for (String action : new String[]{ACTION_TICK}) {
                Intent i = new Intent(context, FalakWidgetProvider.class).setAction(action);
                PendingIntent pi = PendingIntent.getBroadcast(context, 1002, i,
                        PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
                if (pi != null) am.cancel(pi);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Unable to cancel widget minute tick", e);
        }
    }

    private static void cancelRefresh(Context context) {
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(context, FalakWidgetProvider.class);
            i.setAction(ACTION_REFRESH);
            PendingIntent pi = PendingIntent.getBroadcast(
                    context, 1001, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.cancel(pi);
            am.cancel(PendingIntent.getBroadcast(context, 1002, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            i.setAction(ACTION_TICK);
            am.cancel(PendingIntent.getBroadcast(context, 1002, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        } catch (Exception ignored) {
        }
    }

    private static final String[] SHORT_MONTHS_ID = {
            "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
            "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    };

    private static String computeDynamicAgendaDayLabel(String dIso, String todayIso, String tomIso, String fallback) {
        if (dIso == null || dIso.isEmpty()) return fallback != null ? fallback : "";
        if (dIso.equals(todayIso)) return "Hari Ini";
        if (dIso.equals(tomIso)) return "Besok";
        try {
            String[] p = dIso.split("-");
            if (p.length == 3) {
                int m = Integer.parseInt(p[1]);
                int d = Integer.parseInt(p[2]);
                if (m >= 1 && m <= 12) {
                    return d + " " + SHORT_MONTHS_ID[m - 1];
                }
            }
        } catch (Throwable ignored) {
        }
        return (fallback != null && !fallback.isEmpty()) ? fallback : dIso;
    }

    static JSONObject findDayInArray(JSONArray daysArr, String iso) {
        if (daysArr == null || iso == null) return null;
        for (int i = 0; i < daysArr.length(); i++) {
            JSONObject obj = daysArr.optJSONObject(i);
            if (obj != null && iso.equals(obj.optString("dateIso", ""))) {
                return obj;
            }
        }
        return null;
    }

    static int parseHexColorSafe(String hex, int fallback) {
        if (hex == null || hex.isEmpty()) return fallback;
        try {
            return Color.parseColor(hex.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    static int applyAlpha(int color, int alpha0to255) {
        int a = Math.max(0, Math.min(255, alpha0to255));
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }

    static Bitmap buildWidgetBgBitmap(
            Context context, int widthDp, int heightDp,
            int bgColor, int opacityPct, int radiusDp,
            boolean borderOn, int borderColor, float borderWidthDp) {
        float density = Math.min(2.0f, context.getResources().getDisplayMetrics().density);
        // A smaller, bounded bitmap limits launcher IPC and memory pressure.
        int wPx = Math.max(120, Math.min(360, Math.round(Math.max(180, Math.min(360, widthDp)) * density)));
        int hPx = Math.max(80, Math.min(220, Math.round(Math.max(96, Math.min(220, heightDp)) * density)));
        density = Math.min(density, Math.min(wPx / (float) Math.max(180, Math.min(360, widthDp)),
                hPx / (float) Math.max(96, Math.min(220, heightDp))));

        Bitmap bmp = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        float strokePx = borderOn ? Math.max(1f, borderWidthDp * density) : 0f;
        float halfStroke = strokePx * 0.5f;
        float rPx = Math.max(0f, radiusDp * density);

        RectF rect = new RectF(halfStroke, halfStroke, wPx - halfStroke, hPx - halfStroke);

        int alpha255 = Math.round((Math.max(0, Math.min(100, opacityPct)) / 100f) * 255f);
        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(applyAlpha(bgColor, alpha255));
        canvas.drawRoundRect(rect, rPx, rPx, fillPaint);

        if (borderOn && strokePx > 0f) {
            Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(strokePx);
            strokePaint.setColor(applyAlpha(borderColor, 200));
            canvas.drawRoundRect(rect, rPx, rPx, strokePaint);
        }
        return bmp;
    }

    private static String shortenUltraCompactDate(String masehiStr, String hijriStr, String dateFormat) {
        String safeM = masehiStr != null ? masehiStr.trim() : "";
        String dayPas = "";
        String mDatePart = safeM;
        int comma = safeM.indexOf(',');
        if (comma > 0) {
            dayPas = safeM.substring(0, comma).trim();
            mDatePart = safeM.substring(comma + 1).trim();
        }
        String shortDay = dayPas
                .replace("Senin", "Sen")
                .replace("Selasa", "Sel")
                .replace("Rabu", "Rab")
                .replace("Kamis", "Kam")
                .replace("Jum'at", "Jum")
                .replace("Jumat", "Jum")
                .replace("Sabtu", "Sab")
                .replace("Legi", "Lg")
                .replace("Pahing", "Ph")
                .replace("Pon", "Pn")
                .replace("Wage", "Wg")
                .replace("Kliwon", "Kl");

        if ("masehi".equals(dateFormat)) {
            String sm = mDatePart.replaceAll("\\b20(\\d{2})\\b", "'$1").replaceAll("\\b19(\\d{2})\\b", "'$1");
            return shortDay.isEmpty() ? sm : (shortDay + ", " + sm);
        }

        String sh = hijriStr != null ? hijriStr.trim() : "";
        sh = sh.replace("Muharram", "Muh")
                .replace("Shafar", "Saf")
                .replace("Rabi'ul Awwal", "Rab.I")
                .replace("Rabi'ul Akhir", "Rab.II")
                .replace("Jumadil Ula", "Jum.I")
                .replace("Jumadil Akhirah", "Jum.II")
                .replace("Rajab", "Raj")
                .replace("Sya'ban", "Sya")
                .replace("Ramadhan", "Ram")
                .replace("Syawal", "Syw")
                .replace("Dzulqa'dah", "Dzq")
                .replace("Dzulhijjah", "Dzh")
                .replaceAll("\\b14(\\d{2})\\s*H?$", "'$1")
                .replaceAll("\\b15(\\d{2})\\s*H?$", "'$1")
                .trim();
        return shortDay.isEmpty() ? sh : (shortDay + ", " + sh);
    }

    static void updateAppWidget(Context context, AppWidgetManager mgr, int appWidgetId, boolean allowPartial) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_PAYLOAD, null);

        String location = "Sarang, Rembang";
        double latDeg = -(6.0 + 44.0 / 60.0);
        double lonDeg = 111.0 + 40.0 / 60.0;
        int tz = 7;
        String zonaStr = "WIB";
        boolean isWis = false;
        double korTotalHours = 0.0;
        int hijriCorr = 0;

        double hSubuh = -19.0;
        double hMaghrib = -(1.0 + 13.0 / 60.0);
        double hIsya = -18.0;
        int ihtSub = 120, ihtDzu = 120, ihtAsh = 120, ihtMag = 120, ihtIsy = 120;

        String agendaTitle = "";
        String agendaTime = "";
        String agendaDayLabel = "";
        String agendaDateIso = "";
        JSONArray upcomingAgendasArr = null;
        JSONArray daysArr = null;
        JSONObject rootJson = null;
        JSONObject styleObj = null;
        String widgetMode = widgetModeFor(mgr, appWidgetId);

        if (raw != null && !raw.isEmpty()) {
            try {
                rootJson = new JSONObject(raw);
                location = rootJson.optString("location", location);
                latDeg = rootJson.optDouble("latDeg", latDeg);
                lonDeg = rootJson.optDouble("lonDeg", lonDeg);
                tz = rootJson.optInt("tz", tz);
                zonaStr = rootJson.optString("zonaStr", tz == 7 ? "WIB" : (tz == 8 ? "WITA" : "WIT"));
                isWis = "wis".equals(rootJson.optString("mode", "zona"));
                korTotalHours = rootJson.optDouble("korTotalHours", 0.0);
                hijriCorr = rootJson.optInt("hijriCorr", 0);

                hSubuh = rootJson.optDouble("hSubuh", hSubuh);
                hMaghrib = rootJson.optDouble("hMaghrib", hMaghrib);
                hIsya = rootJson.optDouble("hIsya", hIsya);
                ihtSub = rootJson.optInt("ihtSub", 120);
                ihtDzu = rootJson.optInt("ihtDzu", 120);
                ihtAsh = rootJson.optInt("ihtAsh", 120);
                ihtMag = rootJson.optInt("ihtMag", 120);
                ihtIsy = rootJson.optInt("ihtIsy", 120);

                agendaTitle = rootJson.optString("nearestAgendaTitle", "");
                agendaTime = rootJson.optString("nearestAgendaTime", "");
                agendaDayLabel = rootJson.optString("nearestAgendaDayLabel", "");
                agendaDateIso = rootJson.optString("nearestAgendaDateIso", "");
                upcomingAgendasArr = rootJson.optJSONArray("upcomingAgendas");
                daysArr = rootJson.optJSONArray("days");
                JSONObject stylesMap = rootJson.optJSONObject("widgetStyles");
                if (stylesMap != null) {
                    styleObj = stylesMap.optJSONObject(widgetMode);
                }
                if (styleObj == null) {
                    styleObj = rootJson.optJSONObject("widgetStyle");
                }
            } catch (Exception ignored) {
            }
        }

        styleObj = resolveWidgetStyle(prefs, rootJson, widgetMode, appWidgetId);
        boolean textOutline = styleObj.optBoolean("textOutline", styleObj.optInt("opacity", 78) <= 45);
        boolean textShadow = styleObj.optBoolean("textShadow", false);
        int outlineColor = parseHexColorSafe(styleObj.optString("outlineColor", "#000000"), Color.BLACK);
        float outlineDp = (Math.max(0, Math.min(5, styleObj.optInt("outlineStep", 2))) + 1) * .5f;
        int bgColor = Color.parseColor("#0A261E");
        int opacityPct = 78;
        int radiusDp = 20;
        boolean borderOn = true;
        int borderColor = Color.parseColor("#EAC676");
        float borderWidthDp = 1.5f;
        String fontScaleStr = "normal";
        int primaryTextColor = Color.parseColor("#FFFFFF");
        int accentTextColor = Color.parseColor("#FDE68A");
        int secondaryTextColor = Color.parseColor("#D6EEE5");
        String layoutStyle = "columns";
        String dateFormat = "full";
        boolean showLocation = true;
        String prayer5Mode = "auto";
        String agendaMode = "always";
        int agendaCount = 1;
        boolean showDivider = true;
        boolean showRefresh = true;

        if (styleObj != null) {
            bgColor = parseHexColorSafe(styleObj.optString("bgColor", "#0A261E"), bgColor);
            opacityPct = styleObj.optInt("opacity", 78);
            radiusDp = styleObj.optInt("radius", 20);
            borderOn = styleObj.optBoolean("borderOn", true);
            borderColor = parseHexColorSafe(styleObj.optString("borderColor", "#EAC676"), borderColor);
            try {
                borderWidthDp = Float.parseFloat(styleObj.optString("borderWidth", "1.5"));
            } catch (Exception ignored) {
                borderWidthDp = 1.5f;
            }
            fontScaleStr = styleObj.optString("fontScale", "normal");
            primaryTextColor = parseHexColorSafe(styleObj.optString("primaryText", "#FFFFFF"), primaryTextColor);
            accentTextColor = parseHexColorSafe(styleObj.optString("accentText", "#FDE68A"), accentTextColor);
            secondaryTextColor = parseHexColorSafe(styleObj.optString("secondaryText", "#D6EEE5"), secondaryTextColor);
            layoutStyle = styleObj.optString("layoutStyle", "columns");
            dateFormat = styleObj.optString("dateFormat", "full");
            showLocation = styleObj.optBoolean("showLocation", true);
            prayer5Mode = styleObj.optString("prayer5Mode", "auto");
            agendaMode = styleObj.optString("agendaMode", "always");
            agendaCount = Math.max(1, Math.min(5, styleObj.optInt("agendaCount", 1)));
            showDivider = styleObj.optBoolean("showDivider", true);
            showRefresh = styleObj.optBoolean("showRefresh", true);
        }

        float scale = "small".equals(fontScaleStr) ? 0.86f : ("large".equals(fontScaleStr) ? 1.14f : 1.0f);
        String unitLabel = isWis ? "WIS" : zonaStr;

        Calendar mkNow = FalakMiniCalc.getCalendarForTz(tz);
        int tY = mkNow.get(Calendar.YEAR);
        int tM = mkNow.get(Calendar.MONTH) + 1;
        int tD = mkNow.get(Calendar.DAY_OF_MONTH);
        String todayIso = String.format(Locale.US, "%04d-%02d-%02d", tY, tM, tD);
        long todayStartMs = FalakMiniCalc.dayStartEpochMs(tY, tM, tD, tz);

        Calendar mkTom = FalakMiniCalc.getCalendarForTz(tz);
        mkTom.add(Calendar.DAY_OF_MONTH, 1);
        int tomY = mkTom.get(Calendar.YEAR);
        int tomM = mkTom.get(Calendar.MONTH) + 1;
        int tomD = mkTom.get(Calendar.DAY_OF_MONTH);
        String tomIso = String.format(Locale.US, "%04d-%02d-%02d", tomY, tomM, tomD);
        long tomStartMs = FalakMiniCalc.dayStartEpochMs(tomY, tomM, tomD, tz);

        String hijriStr = null;
        String masehiStr = null;
        int[] prayerSecs = new int[5];
        String[] prayerStrs = new String[5];
        boolean usedSyncedToday = false;

        JSONObject syncedToday = findDayInArray(daysArr, todayIso);
        if (syncedToday == null && rootJson != null && todayIso.equals(rootJson.optString("dateIso", ""))) {
            syncedToday = rootJson;
        }
        if (syncedToday != null) {
            korTotalHours = syncedToday.optDouble("korTotalHours", korTotalHours);
            hijriStr = syncedToday.optString("hijriStr", null);
            masehiStr = syncedToday.optString("masehiStr", null);
            prayerSecs[0] = syncedToday.optInt("subuhSec", 0);
            prayerSecs[1] = syncedToday.optInt("dzuhurSec", 0);
            prayerSecs[2] = syncedToday.optInt("asharSec", 0);
            prayerSecs[3] = syncedToday.optInt("maghribSec", 0);
            prayerSecs[4] = syncedToday.optInt("isyaSec", 0);
            prayerStrs[0] = syncedToday.optString("subuhStr", FalakMiniCalc.formatHHMM(prayerSecs[0], isWis, korTotalHours));
            prayerStrs[1] = syncedToday.optString("dzuhurStr", FalakMiniCalc.formatHHMM(prayerSecs[1], isWis, korTotalHours));
            prayerStrs[2] = syncedToday.optString("asharStr", FalakMiniCalc.formatHHMM(prayerSecs[2], isWis, korTotalHours));
            prayerStrs[3] = syncedToday.optString("maghribStr", FalakMiniCalc.formatHHMM(prayerSecs[3], isWis, korTotalHours));
            prayerStrs[4] = syncedToday.optString("isyaStr", FalakMiniCalc.formatHHMM(prayerSecs[4], isWis, korTotalHours));
            usedSyncedToday = (prayerSecs[1] > 0);
        }

        if (!usedSyncedToday) {
            FalakMiniCalc.DayData calc = FalakMiniCalc.computeForDate(
                    tY, tM, tD, latDeg, lonDeg, tz, hijriCorr,
                    hSubuh, hMaghrib, hIsya,
                    ihtSub, ihtDzu, ihtAsh, ihtMag, ihtIsy);
            hijriStr = calc.hijriStr;
            masehiStr = calc.masehiStr;
            korTotalHours = calc.korTotalHours;
            prayerSecs[0] = calc.subuhSec;
            prayerSecs[1] = calc.dzuhurSec;
            prayerSecs[2] = calc.asharSec;
            prayerSecs[3] = calc.maghribSec;
            prayerSecs[4] = calc.isyaSec;
            for (int i = 0; i < 5; i++) {
                prayerStrs[i] = FalakMiniCalc.formatHHMM(prayerSecs[i], isWis, korTotalHours);
            }
        }

        int tomSubuhSec;
        String tomSubuhStr;
        String tomHijriStr = null;
        JSONObject syncedTom = findDayInArray(daysArr, tomIso);
        if (syncedTom != null && syncedTom.optInt("subuhSec", 0) > 0) {
            double tomKor = syncedTom.optDouble("korTotalHours", korTotalHours);
            tomSubuhSec = syncedTom.optInt("subuhSec", prayerSecs[0]);
            tomSubuhStr = syncedTom.optString("subuhStr", FalakMiniCalc.formatHHMM(tomSubuhSec, isWis, tomKor));
            tomHijriStr = syncedTom.optString("hijriStr", null);
        } else {
            FalakMiniCalc.DayData calcTom = FalakMiniCalc.computeForDate(
                    tomY, tomM, tomD, latDeg, lonDeg, tz, hijriCorr,
                    hSubuh, hMaghrib, hIsya,
                    ihtSub, ihtDzu, ihtAsh, ihtMag, ihtIsy);
            tomSubuhSec = calcTom.subuhSec;
            tomSubuhStr = FalakMiniCalc.formatHHMM(tomSubuhSec, isWis, calcTom.korTotalHours);
            tomHijriStr = calcTom.hijriStr;
        }
        if (tomHijriStr == null || tomHijriStr.isEmpty()) {
            FalakMiniCalc.DayData calcTomH = FalakMiniCalc.computeForDate(
                    tomY, tomM, tomD, latDeg, lonDeg, tz, hijriCorr,
                    hSubuh, hMaghrib, hIsya,
                    ihtSub, ihtDzu, ihtAsh, ihtMag, ihtIsy);
            tomHijriStr = calcTomH.hijriStr;
        }

        long nowEpochMs = System.currentTimeMillis();
        // Pergantian hari Kalender Hijriyah sejak Ghurub (Maghrib), bukan 00:00
        long maghribEpochMs = todayStartMs + prayerSecs[3] * 1000L;
        if (prayerSecs[3] > 0 && nowEpochMs >= maghribEpochMs && tomHijriStr != null && !tomHijriStr.isEmpty()) {
            hijriStr = tomHijriStr;
        }
        String[] namesUpper = {"SUBUH", "DZUHUR", "ASHAR", "MAGHRIB", "ISYA'"};
        int nextIdx = -1;
        long nextPrayerEpochMs = 0L;

        for (int i = 0; i < 5; i++) {
            long candEpochMs = todayStartMs + prayerSecs[i] * 1000L;
            if (candEpochMs > nowEpochMs) {
                nextIdx = i;
                nextPrayerEpochMs = candEpochMs;
                break;
            }
        }

        String nextHeader;
        if (nextIdx == -1) {
            nextPrayerEpochMs = tomStartMs + tomSubuhSec * 1000L;
            nextHeader = "MENUJU SUBUH BESOK • " + tomSubuhStr;
        } else {
            nextHeader = "MENUJU " + namesUpper[nextIdx] + " • " + prayerStrs[nextIdx];
        }

        Bundle opts = mgr.getAppWidgetOptions(appWidgetId);
        int maxH = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110) : 110;
        int minH = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110) : 110;
        int minW = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) : 250;
        int maxW = opts != null ? opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minW) : minW;
        boolean landscape = context.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        int effW = FalakWidgetLayoutRules.width(minW,maxW,landscape);
        int effH = FalakWidgetLayoutRules.height(minH,maxH,landscape);
        boolean vertical = FalakWidgetLayoutRules.vertical(widgetMode,layoutStyle,effW,effH);
        float fontRatio = context.getResources().getDisplayMetrics().scaledDensity / Math.max(.1f,context.getResources().getDisplayMetrics().density);
        float clockSize = FalakWidgetLayoutRules.clock(widgetMode,vertical,effW,effH,scale,fontRatio);
        boolean showDates = FalakWidgetLayoutRules.showDates(effH,vertical);
        float dateScale = FalakWidgetLayoutRules.dateScale(widgetMode, vertical, effW, scale, fontRatio);

        String tzIdToUse;
        String fmt12;
        String fmt24;
        if (isWis) {
            int wisOffsetMin = (int) Math.round((tz - korTotalHours) * 60.0);
            String sign = wisOffsetMin >= 0 ? "+" : "-";
            int absMin = Math.abs(wisOffsetMin);
            int offH = Math.min(23, absMin / 60);
            int offM = absMin % 60;
            tzIdToUse = String.format(Locale.US, "GMT%s%02d:%02d", sign, offH, offM);
            fmt12 = "hh:mm";
            fmt24 = "hh:mm";
        } else {
            tzIdToUse = (tz == 7) ? "Asia/Jakarta"
                    : (tz == 8 ? "Asia/Makassar"
                    : (tz == 9 ? "Asia/Jayapura" : String.format(Locale.US, "GMT%+03d:00", tz)));
            fmt12 = "HH:mm";
            fmt24 = "HH:mm";
        }

        long nextTransitionMs = Math.min(nextPrayerEpochMs + 250L, tomStartMs + 250L);
        scheduleExactRefreshAt(context, nextTransitionMs);
        if ("full".equals(widgetMode) || "compact".equals(widgetMode)) {
            scheduleMinuteRefresh(context, FalakWidgetTiming.nextRefreshEpochMs(nowEpochMs, nextPrayerEpochMs));
        } else if (!hasFullWidgets(context, mgr)) {
            cancelMinuteRefresh(context);
        }

        String nowHM = String.format(Locale.US, "%02d:%02d", mkNow.get(Calendar.HOUR_OF_DAY), mkNow.get(Calendar.MINUTE));
        String[] validTitles = new String[5];
        String[] validTags = new String[5];
        int validAgendaCount = 0;

        if (upcomingAgendasArr != null) {
            for (int k = 0; k < upcomingAgendasArr.length() && validAgendaCount < 5; k++) {
                JSONObject agObj = upcomingAgendasArr.optJSONObject(k);
                if (agObj == null) continue;
                String t = agObj.optString("title", "").trim();
                String tm = agObj.optString("time", "").trim();
                String dIso = agObj.optString("dateIso", "").trim();
                String dLbl = agObj.optString("dayLabel", "").trim();
                String endTime = agObj.has("endTime") ? agObj.optString("endTime", "") : null;
                if (!t.isEmpty() && FalakWidgetTiming.agendaRelevant(dIso, todayIso, nowHM, tm, endTime)) {
                    validTitles[validAgendaCount] = !tm.isEmpty() ? (tm + " • " + t) : t;
                    validTags[validAgendaCount] = computeDynamicAgendaDayLabel(dIso, todayIso, tomIso, dLbl);
                    validAgendaCount++;
                }
            }
        }
        if (validAgendaCount == 0 && (upcomingAgendasArr == null || upcomingAgendasArr.length() == 0)
                && agendaTitle != null && !agendaTitle.isEmpty()
                && (agendaDateIso == null || agendaDateIso.isEmpty() || agendaDateIso.compareTo(todayIso) >= 0)) {
            validTitles[0] = (agendaTime != null && !agendaTime.isEmpty())
                    ? (agendaTime + " • " + agendaTitle)
                    : agendaTitle;
            validTags[0] = computeDynamicAgendaDayLabel(
                    agendaDateIso != null ? agendaDateIso.trim() : "",
                    todayIso, tomIso,
                    agendaDayLabel != null ? agendaDayLabel : "");
            validAgendaCount = 1;
        }

        long minutes = FalakWidgetTiming.remainingMinutes(nowEpochMs, nextPrayerEpochMs);
        String remainingText = String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60);
        String[] namesTitle = {"Subuh", "Dzuhur", "Ashar", "Maghrib", "Isya'"};
        // Apply the same line break during full renders and minute-only updates.
        String countdownSeparator = FalakWidgetLayoutRules.compactSplitPrayer(effW, effH, scale)
                ? "\n-" : " • -";
        String compactPrayerVal = (nextIdx == -1)
                ? ("Subuh " + tomSubuhStr + countdownSeparator + remainingText)
                : (namesTitle[nextIdx] + " " + prayerStrs[nextIdx] + countdownSeparator + remainingText);
        boolean fullMode = "full".equals(widgetMode);
        boolean compactMode = "compact".equals(widgetMode);
        // Compare everything affecting the static view, including the visible agenda list.
        List<Object> signature = Arrays.asList(raw, styleObj.toString(), widgetMode, todayIso, masehiStr, hijriStr,
                nextHeader, tzIdToUse, Arrays.asList(prayerStrs), Arrays.asList(validTitles),
                Arrays.asList(validTags), validAgendaCount, minW, minH, maxH, maxW, fontRatio,
                context.getResources().getDisplayMetrics().density,
                context.getResources().getConfiguration().orientation);
        RenderState previous = RENDER_CACHE.get(appWidgetId);
        if (allowPartial && previous != null && signature.equals(previous.signature)) {
            if ((fullMode || compactMode) && !remainingText.equals(previous.countdown)) {
                FalakWidgetViews delta = new FalakWidgetViews(context,textOutline,outlineColor,outlineDp,textShadow);
                if (fullMode) {
                    delta.setTextViewText(R.id.chrWidgetCountdown, remainingText);
                    delta.setTextViewText(R.id.chrWidgetCountdownCentered, remainingText);
                } else {
                    delta.setTextViewText(R.id.tvAesPrayerVal, compactPrayerVal);
                }
                try {
                    mgr.partiallyUpdateAppWidget(appWidgetId, delta.remote);
                    RENDER_CACHE.put(appWidgetId, new RenderState(signature, remainingText));
                    return;
                } catch (RuntimeException e) {
                    // If launcher lost the old layout, restore it with a full render below.
                    Log.w(TAG, "Partial widget refresh failed; restoring full layout", e);
                }
            } else {
                return;
            }
        }

        FalakWidgetViews views = new FalakWidgetViews(context,textOutline,outlineColor,outlineDp,textShadow);
        // Restore symmetric build-99 spacing; adapt only when the host is small.
        float padDensity = context.getResources().getDisplayMetrics().density;
        int padX = Math.round(FalakWidgetLayoutRules.horizontalPadding(widgetMode, effW) * padDensity);
        int padY = Math.round(FalakWidgetLayoutRules.verticalPadding(widgetMode, effH) * padDensity);
        for (int container : new int[]{R.id.boxWidgetModeFull, R.id.boxWidgetModeCenter, R.id.boxWidgetModeCompact, R.id.boxWidgetModeAesthetic}) {
            views.remote.setViewPadding(container, padX, padY, padX, padY);
        }
        try {
            Bitmap bgBmp = buildWidgetBgBitmap(context, Math.max(110, effW), Math.max(100, effH),
                    bgColor, opacityPct, radiusDp, borderOn, borderColor, borderWidthDp);
            if (bgBmp != null) {
                views.setImageViewBitmap(R.id.ivWidgetBg, bgBmp);
            }
        } catch (Throwable ignored) {
        }

        if ("compact".equals(widgetMode)) {
            views.setViewVisibility(R.id.boxWidgetModeFull, View.GONE);
            views.setViewVisibility(R.id.boxWidgetModeCenter, View.GONE);
            views.setViewVisibility(R.id.boxWidgetModeCompact, View.GONE);
            views.setViewVisibility(R.id.boxWidgetModeAesthetic, View.VISIBLE);

            String fmtHour = isWis ? "hh" : "HH";
            String fmtMin = "mm";
            float aesClockSize = Math.max(30f, Math.min(54f, clockSize * 1.15f));
            float aesColonSize = Math.max(26f, aesClockSize * 0.88f);

            views.setString(R.id.tcAesHour, "setTimeZone", tzIdToUse);
            views.setCharSequence(R.id.tcAesHour, "setFormat12Hour", fmtHour);
            views.setCharSequence(R.id.tcAesHour, "setFormat24Hour", fmtHour);
            views.setTextColor(R.id.tcAesHour, primaryTextColor);
            views.setTextViewTextSize(R.id.tcAesHour, TypedValue.COMPLEX_UNIT_SP, aesClockSize);

            views.setTextViewText(R.id.tvAesColon, ":");
            views.setTextColor(R.id.tvAesColon, accentTextColor);
            views.setTextViewTextSize(R.id.tvAesColon, TypedValue.COMPLEX_UNIT_SP, aesColonSize);

            views.setString(R.id.tcAesMin, "setTimeZone", tzIdToUse);
            views.setCharSequence(R.id.tcAesMin, "setFormat12Hour", fmtMin);
            views.setCharSequence(R.id.tcAesMin, "setFormat24Hour", fmtMin);
            views.setTextColor(R.id.tcAesMin, primaryTextColor);
            views.setTextViewTextSize(R.id.tcAesMin, TypedValue.COMPLEX_UNIT_SP, aesClockSize);

            views.setTextViewText(R.id.tvAesZone, unitLabel);
            views.setTextColor(R.id.tvAesZone, accentTextColor);
            views.setTextViewTextSize(R.id.tvAesZone, TypedValue.COMPLEX_UNIT_SP, 10f * dateScale);

            // Use a separate village line where the launcher provides enough height.
            String safeM = masehiStr != null ? masehiStr : "";
            String dayPasaran = safeM;
            int cIdx = safeM.indexOf(',');
            if (cIdx > 0) dayPasaran = safeM.substring(0, cIdx).trim();
            String shortH = FalakMiniCalc.shortenHijri(hijriStr != null ? hijriStr : "");
            String shortLoc = location != null ? location.trim() : "";
            int locComma = shortLoc.indexOf(',');
            if (locComma > 0) shortLoc = shortLoc.substring(0, locComma).trim();

            String metaLine;
            if ("masehi".equals(dateFormat)) {
                metaLine = safeM;
            } else {
                metaLine = dayPasaran.isEmpty() ? shortH : (dayPasaran + ", " + shortH);
            }
            metaLine = FalakWidgetLayoutRules.compactMeta(
                    "hide".equals(dateFormat) ? "" : metaLine, showLocation ? shortLoc : "", effH, scale);
            boolean showMetaAes = !metaLine.isEmpty();
            views.setViewVisibility(R.id.tvAesMeta, showMetaAes ? View.VISIBLE : View.GONE);
            views.setTextViewText(R.id.tvAesMeta, metaLine);
            views.setTextColor(R.id.tvAesMeta, secondaryTextColor);
            views.setTextViewTextSize(R.id.tvAesMeta, TypedValue.COMPLEX_UNIT_SP, 10.5f * dateScale);

            views.setViewVisibility(R.id.vAesDiv, showDivider ? View.VISIBLE : View.GONE);
            views.setInt(R.id.vAesDiv, "setBackgroundColor", applyAlpha(borderColor, 150));

            // Center both sections together. Enlarging the widget increases the gap,
            // while the title yields space to the agenda time on shorter layouts.
            int gapPx = Math.round(FalakWidgetLayoutRules.compactGap(effH, scale) * padDensity);
            views.remote.setViewPadding(R.id.boxAesAgenda, 0, gapPx, 0, 0);
            boolean labels = effH >= 78 * scale;
            views.setViewVisibility(R.id.tvAesPrayerLbl, labels ? View.VISIBLE : View.GONE);
            views.setViewVisibility(R.id.tvAesAgendaLbl, labels ? View.VISIBLE : View.GONE);
            views.setTextViewText(R.id.tvAesPrayerLbl, "SHOLAT BERIKUTNYA");
            views.setTextColor(R.id.tvAesPrayerLbl, accentTextColor);
            views.setTextViewTextSize(R.id.tvAesPrayerLbl, TypedValue.COMPLEX_UNIT_SP, 8.5f * dateScale);

            views.setTextViewText(R.id.tvAesPrayerVal, compactPrayerVal);
            views.setTextColor(R.id.tvAesPrayerVal, primaryTextColor);
            views.setTextViewTextSize(R.id.tvAesPrayerVal, TypedValue.COMPLEX_UNIT_SP, 11.5f * dateScale);

            views.setTextViewText(R.id.tvAesAgendaLbl, "AGENDA TERDEKAT");
            views.setTextColor(R.id.tvAesAgendaLbl, accentTextColor);
            views.setTextViewTextSize(R.id.tvAesAgendaLbl, TypedValue.COMPLEX_UNIT_SP, 8.5f * dateScale);

            if (validAgendaCount > 0 && validTitles[0] != null) {
                String rawFirst = validTitles[0];
                String agTimePart = "";
                String agNamePart = rawFirst;
                int dotIdx = rawFirst.indexOf(" • ");
                if (dotIdx > 0 && rawFirst.substring(0, dotIdx).matches("[0-9]{1,2}[:.][0-9]{2}")) {
                    agTimePart = rawFirst.substring(0, dotIdx).trim();
                    agNamePart = rawFirst.substring(dotIdx + 3).trim();
                }
                String agSub = validTags[0] != null ? validTags[0] : "";
                if (!agTimePart.isEmpty()) {
                    agSub = agSub.isEmpty() ? agTimePart : (agSub + " • " + agTimePart);
                }
                views.setTextViewText(R.id.tvAesAgendaTitle, agNamePart);
                views.setTextColor(R.id.tvAesAgendaTitle, primaryTextColor);
                views.setTextViewTextSize(R.id.tvAesAgendaTitle, TypedValue.COMPLEX_UNIT_SP, 11.5f * dateScale);

                views.setViewVisibility(R.id.tvAesAgendaSub, agSub.isEmpty() ? View.GONE : View.VISIBLE);
                views.setTextViewText(R.id.tvAesAgendaSub, agSub);
                views.setTextColor(R.id.tvAesAgendaSub, secondaryTextColor);
                views.setTextViewTextSize(R.id.tvAesAgendaSub, TypedValue.COMPLEX_UNIT_SP, 10f * dateScale);
            } else {
                views.setTextViewText(R.id.tvAesAgendaTitle, "Belum ada agenda");
                views.setTextColor(R.id.tvAesAgendaTitle, secondaryTextColor);
                views.setTextViewTextSize(R.id.tvAesAgendaTitle, TypedValue.COMPLEX_UNIT_SP, 11f * dateScale);
                views.setViewVisibility(R.id.tvAesAgendaSub, View.GONE);
            }

            views.setOnClickPendingIntent(R.id.widgetRoot, makeOpenTabIntent(context, "kalender", 2001));
            views.setOnClickPendingIntent(R.id.boxAesLeft, makeOpenTabIntent(context, "kalender", 2002));
            views.setOnClickPendingIntent(R.id.boxAesPrayer, makeOpenTabIntent(context, "sholat", 2003));
            views.setOnClickPendingIntent(R.id.boxAesAgenda, makeOpenTabIntent(context, "agenda", 2004));
            mgr.updateAppWidget(appWidgetId, views.remote);
            RENDER_CACHE.put(appWidgetId, new RenderState(signature, remainingText));
            return;
        }

        if ("center".equals(widgetMode)) {
            views.setViewVisibility(R.id.boxWidgetModeFull, View.GONE);
            views.setViewVisibility(R.id.boxWidgetModeAesthetic, View.GONE);
            views.setViewVisibility(R.id.boxWidgetModeCompact, View.GONE);
            views.setViewVisibility(R.id.boxWidgetModeCenter, View.VISIBLE);

            String textAlign = styleObj != null ? styleObj.optString("textAlign", "center") : "center";
            int hGravity = "left".equals(textAlign) ? Gravity.START
                    : ("right".equals(textAlign) ? Gravity.END : Gravity.CENTER_HORIZONTAL);
            views.setInt(R.id.boxWidgetModeCenter, "setGravity", Gravity.CENTER_VERTICAL | hGravity);
            views.setInt(R.id.boxCenterClockV, "setGravity", hGravity);

            boolean isStacked = "vertical".equals(layoutStyle) || "centered".equals(layoutStyle);
            views.setViewVisibility(R.id.boxCenterClockH, isStacked ? View.GONE : View.VISIBLE);
            views.setViewVisibility(R.id.boxCenterClockV, isStacked ? View.VISIBLE : View.GONE);

            String fmtHour = isWis ? "hh" : "HH";
            String fmtMin = "mm";

            // Top short date (1 line, ultra-compact)
            boolean showTopDate = !"hide".equals(dateFormat);
            String topDateTxt = shortenUltraCompactDate(masehiStr, hijriStr, dateFormat);
            views.setViewVisibility(R.id.tvCenterTopDate, showTopDate ? View.VISIBLE : View.GONE);
            views.setTextViewText(R.id.tvCenterTopDate, topDateTxt);
            views.setTextColor(R.id.tvCenterTopDate, accentTextColor);
            views.setTextViewTextSize(R.id.tvCenterTopDate, TypedValue.COMPLEX_UNIT_SP, 11.5f * dateScale);

            if (isStacked) {
                float stackedSize = Math.max(28f, Math.min(58f, clockSize * 1.10f));
                views.setString(R.id.tcCenterHourV, "setTimeZone", tzIdToUse);
                views.setCharSequence(R.id.tcCenterHourV, "setFormat12Hour", fmtHour);
                views.setCharSequence(R.id.tcCenterHourV, "setFormat24Hour", fmtHour);
                views.setTextColor(R.id.tcCenterHourV, primaryTextColor);
                views.setTextViewTextSize(R.id.tcCenterHourV, TypedValue.COMPLEX_UNIT_SP, stackedSize);

                views.setString(R.id.tcCenterMinV, "setTimeZone", tzIdToUse);
                views.setCharSequence(R.id.tcCenterMinV, "setFormat12Hour", fmtMin);
                views.setCharSequence(R.id.tcCenterMinV, "setFormat24Hour", fmtMin);
                views.setTextColor(R.id.tcCenterMinV, primaryTextColor);
                views.setTextViewTextSize(R.id.tcCenterMinV, TypedValue.COMPLEX_UNIT_SP, stackedSize);
            } else {
                float horizSize = Math.max(30f, Math.min(58f, clockSize * 1.15f));
                float colonSize = Math.max(24f, horizSize * 0.86f);
                views.setString(R.id.tcCenterHourH, "setTimeZone", tzIdToUse);
                views.setCharSequence(R.id.tcCenterHourH, "setFormat12Hour", fmtHour);
                views.setCharSequence(R.id.tcCenterHourH, "setFormat24Hour", fmtHour);
                views.setTextColor(R.id.tcCenterHourH, primaryTextColor);
                views.setTextViewTextSize(R.id.tcCenterHourH, TypedValue.COMPLEX_UNIT_SP, horizSize);

                views.setTextViewText(R.id.tvCenterColonH, ":");
                views.setTextColor(R.id.tvCenterColonH, accentTextColor);
                views.setTextViewTextSize(R.id.tvCenterColonH, TypedValue.COMPLEX_UNIT_SP, colonSize);

                views.setString(R.id.tcCenterMinH, "setTimeZone", tzIdToUse);
                views.setCharSequence(R.id.tcCenterMinH, "setFormat12Hour", fmtMin);
                views.setCharSequence(R.id.tcCenterMinH, "setFormat24Hour", fmtMin);
                views.setTextColor(R.id.tcCenterMinH, primaryTextColor);
                views.setTextViewTextSize(R.id.tcCenterMinH, TypedValue.COMPLEX_UNIT_SP, horizSize);
            }

            // Bottom short location (desa/kecamatan saja)
            String shortLoc = location != null ? location.trim() : "";
            int locComma = shortLoc.indexOf(',');
            if (locComma > 0) shortLoc = shortLoc.substring(0, locComma).trim();
            views.setViewVisibility(R.id.tvCenterLoc, (showLocation && !shortLoc.isEmpty()) ? View.VISIBLE : View.GONE);
            views.setTextViewText(R.id.tvCenterLoc, shortLoc);
            views.setTextColor(R.id.tvCenterLoc, secondaryTextColor);
            views.setTextViewTextSize(R.id.tvCenterLoc, TypedValue.COMPLEX_UNIT_SP, 11f * dateScale);

            views.setOnClickPendingIntent(R.id.widgetRoot, makeOpenTabIntent(context, "kalender", 2001));
            mgr.updateAppWidget(appWidgetId, views.remote);
            RENDER_CACHE.put(appWidgetId, new RenderState(signature, remainingText));
            return;
        }

        views.setViewVisibility(R.id.boxWidgetModeFull, View.VISIBLE);
        views.setViewVisibility(R.id.boxWidgetModeAesthetic, View.GONE);
        views.setViewVisibility(R.id.boxWidgetModeCenter, View.GONE);
        views.setViewVisibility(R.id.boxWidgetModeCompact, View.GONE);

        views.setString(R.id.tcWidgetClock, "setTimeZone", tzIdToUse);
        views.setCharSequence(R.id.tcWidgetClock, "setFormat12Hour", fmt12);
        views.setCharSequence(R.id.tcWidgetClock, "setFormat24Hour", fmt24);
        views.setTextViewText(R.id.tvWidgetZone, unitLabel);

        views.setString(R.id.tcWidgetClockCentered, "setTimeZone", tzIdToUse);
        views.setCharSequence(R.id.tcWidgetClockCentered, "setFormat12Hour", fmt12);
        views.setCharSequence(R.id.tcWidgetClockCentered, "setFormat24Hour", fmt24);
        views.setTextViewText(R.id.tvWidgetZoneCentered, unitLabel);



        views.setTextViewText(R.id.tvWidgetNextHeader, nextHeader);
        views.setTextViewText(R.id.chrWidgetCountdown, remainingText);

        views.setTextViewText(R.id.tvWidgetNextHeaderCentered, nextHeader);
        views.setTextViewText(R.id.chrWidgetCountdownCentered, remainingText);

        if (vertical) {
            views.setViewVisibility(R.id.boxTopColumns, View.GONE);
            views.setViewVisibility(R.id.boxTopCentered, View.VISIBLE);
        } else {
            views.setViewVisibility(R.id.boxTopColumns, View.VISIBLE);
            views.setViewVisibility(R.id.boxTopCentered, View.GONE);
        }

        views.setViewVisibility(R.id.boxWidgetPrayerCentered, effH >= 90 ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.boxWidgetPrayer, effW >= 225 && effH >= 48 ? View.VISIBLE : View.GONE);
        views.setTextColor(R.id.tcWidgetClock, primaryTextColor);
        views.setTextColor(R.id.tcWidgetClockCentered, primaryTextColor);
        views.setTextColor(R.id.tvWidgetZone, accentTextColor);
        views.setTextColor(R.id.tvWidgetZoneCentered, accentTextColor);
        views.setTextColor(R.id.tvWidgetNextHeader, secondaryTextColor);
        views.setTextColor(R.id.tvWidgetNextHeaderCentered, secondaryTextColor);
        views.setTextColor(R.id.chrWidgetCountdown, accentTextColor);
        views.setTextColor(R.id.chrWidgetCountdownCentered, accentTextColor);

        views.setTextColor(R.id.tvWidgetLocation, primaryTextColor);
        views.setTextColor(R.id.tvWidgetDateCombined, secondaryTextColor);

        views.setTextColor(R.id.tvWSubuhLbl, secondaryTextColor);
        views.setTextColor(R.id.tvWDzuhurLbl, secondaryTextColor);
        views.setTextColor(R.id.tvWAsharLbl, secondaryTextColor);
        views.setTextColor(R.id.tvWMaghribLbl, secondaryTextColor);
        views.setTextColor(R.id.tvWIsyaLbl, secondaryTextColor);

        views.setTextColor(R.id.tvWSubuh, primaryTextColor);
        views.setTextColor(R.id.tvWDzuhur, primaryTextColor);
        views.setTextColor(R.id.tvWAshar, primaryTextColor);
        views.setTextColor(R.id.tvWMaghrib, primaryTextColor);
        views.setTextColor(R.id.tvWIsya, primaryTextColor);

        views.setTextColor(R.id.tvWidgetAgendaText, primaryTextColor);
        views.setTextColor(R.id.tvWidgetAgendaTag, accentTextColor);
        views.setTextColor(R.id.tvWidgetAgendaText2, primaryTextColor);
        views.setTextColor(R.id.tvWidgetAgendaTag2, accentTextColor);
        views.setTextColor(R.id.tvWidgetAgendaText3, primaryTextColor);
        views.setTextColor(R.id.tvWidgetAgendaTag3, accentTextColor);
        views.setTextColor(R.id.tvWidgetAgendaText4, primaryTextColor);
        views.setTextColor(R.id.tvWidgetAgendaTag4, accentTextColor);
        views.setTextColor(R.id.tvWidgetAgendaText5, primaryTextColor);
        views.setTextColor(R.id.tvWidgetAgendaTag5, accentTextColor);
        views.setTextColor(R.id.btnWidgetRefresh, accentTextColor);

        views.setTextViewTextSize(R.id.tcWidgetClock, TypedValue.COMPLEX_UNIT_SP, clockSize);
        views.setTextViewTextSize(R.id.tcWidgetClockCentered, TypedValue.COMPLEX_UNIT_SP, clockSize);
        views.setTextViewTextSize(R.id.tvWidgetZone, TypedValue.COMPLEX_UNIT_SP, 11.5f * dateScale);
        views.setTextViewTextSize(R.id.tvWidgetZoneCentered, TypedValue.COMPLEX_UNIT_SP, 11.5f * dateScale);
        views.setTextViewTextSize(R.id.tvWidgetNextHeader, TypedValue.COMPLEX_UNIT_SP, 10f * dateScale);
        views.setTextViewTextSize(R.id.tvWidgetNextHeaderCentered, TypedValue.COMPLEX_UNIT_SP, 10.5f * dateScale);
        views.setTextViewTextSize(R.id.chrWidgetCountdown, TypedValue.COMPLEX_UNIT_SP, 23f * dateScale);
        views.setTextViewTextSize(R.id.chrWidgetCountdownCentered, TypedValue.COMPLEX_UNIT_SP, 14f * dateScale);
        views.setTextViewTextSize(R.id.tvWidgetLocation, TypedValue.COMPLEX_UNIT_SP, 10.5f * dateScale);
        views.setTextViewTextSize(R.id.tvWidgetDateCombined, TypedValue.COMPLEX_UNIT_SP, 10f * dateScale);
        views.setTextViewTextSize(R.id.tvWSubuh, TypedValue.COMPLEX_UNIT_SP, 11f * dateScale);
        views.setTextViewTextSize(R.id.tvWDzuhur, TypedValue.COMPLEX_UNIT_SP, 11f * dateScale);
        views.setTextViewTextSize(R.id.tvWAshar, TypedValue.COMPLEX_UNIT_SP, 11f * dateScale);
        views.setTextViewTextSize(R.id.tvWMaghrib, TypedValue.COMPLEX_UNIT_SP, 11f * dateScale);
        views.setTextViewTextSize(R.id.tvWIsya, TypedValue.COMPLEX_UNIT_SP, 11f * dateScale);
        views.setTextViewTextSize(R.id.tvWidgetAgendaText, TypedValue.COMPLEX_UNIT_SP, 10.5f * dateScale);
        views.setTextViewTextSize(R.id.tvWidgetAgendaText2, TypedValue.COMPLEX_UNIT_SP, 10.5f * dateScale);
        views.setTextViewTextSize(R.id.tvWidgetAgendaText3, TypedValue.COMPLEX_UNIT_SP, 10.5f * dateScale);
        views.setTextViewTextSize(R.id.tvWidgetAgendaText4, TypedValue.COMPLEX_UNIT_SP, 10.5f * dateScale);
        views.setTextViewTextSize(R.id.tvWidgetAgendaText5, TypedValue.COMPLEX_UNIT_SP, 10.5f * dateScale);

        views.setInt(R.id.vWidgetDivider, "setBackgroundColor", applyAlpha(borderColor, 110));
        views.setViewVisibility(R.id.vWidgetDivider, showDivider && showDates ? View.VISIBLE : View.GONE);

        views.setTextViewText(R.id.tvWSubuh, prayerStrs[0]);
        views.setTextViewText(R.id.tvWDzuhur, prayerStrs[1]);
        views.setTextViewText(R.id.tvWAshar, prayerStrs[2]);
        views.setTextViewText(R.id.tvWMaghrib, prayerStrs[3]);
        views.setTextViewText(R.id.tvWIsya, prayerStrs[4]);

        views.setTextViewText(R.id.tvWidgetLocation, location);
        views.setViewVisibility(R.id.ivWidgetPin, showLocation ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.tvWidgetLocation, showLocation ? View.VISIBLE : View.GONE);

        String shortM = FalakMiniCalc.shortenMasehi(masehiStr);
        String shortH = FalakMiniCalc.shortenHijri(hijriStr);
        String combinedDate;
        if ("hijri".equals(dateFormat)) {
            combinedDate = shortH;
        } else if ("masehi".equals(dateFormat)) {
            combinedDate = shortM;
        } else {
            combinedDate = shortM + " • " + shortH;
        }
        views.setTextViewText(R.id.tvWidgetDateCombined, combinedDate);

        boolean hideDateBySetting = "hide".equals(dateFormat);
        boolean hideDateByWidth = !showDates;
        boolean showMeta = showDates && (showLocation || !hideDateBySetting);
        views.setViewVisibility(R.id.tvWidgetDateCombined, (hideDateBySetting || hideDateByWidth) ? View.GONE : View.VISIBLE);
        views.setViewVisibility(R.id.boxWidgetMetaRow, showMeta ? View.VISIBLE : View.GONE);

        boolean agendaStillValid = (validAgendaCount > 0);
        if (agendaStillValid) {
            views.setTextViewText(R.id.tvWidgetAgendaText, validTitles[0]);
            views.setTextViewText(R.id.tvWidgetAgendaTag, validTags[0]);
        } else {
            views.setTextViewText(R.id.tvWidgetAgendaText, "Belum ada agenda terdekat");
            views.setTextViewText(R.id.tvWidgetAgendaTag, "");
        }

        views.setViewVisibility(R.id.btnWidgetRefresh, showRefresh ? View.VISIBLE : View.GONE);

        boolean showPrayer5;
        if ("show".equals(prayer5Mode)) {
            showPrayer5 = true;
        } else if ("hide".equals(prayer5Mode)) {
            showPrayer5 = false;
        } else {
            showPrayer5 = (effH >= 150);
        }

        showPrayer5 = showPrayer5 && FalakWidgetLayoutRules.showPrayerRow(effH,vertical) && effW >= 250;
        int availableAgendaRows = FalakWidgetLayoutRules.agendaRows(effH,vertical,showPrayer5,showMeta);
        boolean showAgendaBox;
        if ("hide".equals(agendaMode)) {
            showAgendaBox = false;
        } else if ("if_any".equals(agendaMode)) {
            showAgendaBox = agendaStillValid;
        } else {
            showAgendaBox = !(effH > 0 && effH < 88);
        }

        showAgendaBox = showAgendaBox && availableAgendaRows > 0;
        views.setViewVisibility(R.id.boxWidgetPrayerRow5, showPrayer5 ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.boxWidgetAgenda, showAgendaBox ? View.VISIBLE : View.GONE);

        int[] extraBoxIds = {R.id.boxWidgetAgenda2, R.id.boxWidgetAgenda3, R.id.boxWidgetAgenda4, R.id.boxWidgetAgenda5};
        int[] extraTxtIds = {R.id.tvWidgetAgendaText2, R.id.tvWidgetAgendaText3, R.id.tvWidgetAgendaText4, R.id.tvWidgetAgendaText5};
        int[] extraTagIds = {R.id.tvWidgetAgendaTag2, R.id.tvWidgetAgendaTag3, R.id.tvWidgetAgendaTag4, R.id.tvWidgetAgendaTag5};
        int[] extraReqCodes = {2012, 2013, 2014, 2015};
        int targetRows = Math.min(availableAgendaRows,Math.min(agendaCount, validAgendaCount));

        for (int idx = 0; idx < 4; idx++) {
            int rowSlot = idx + 1;
            if (showAgendaBox && rowSlot < targetRows && validTitles[rowSlot] != null) {
                views.setTextViewText(extraTxtIds[idx], validTitles[rowSlot]);
                views.setTextViewText(extraTagIds[idx], validTags[rowSlot] != null ? validTags[rowSlot] : "");
                views.setViewVisibility(extraBoxIds[idx], View.VISIBLE);
                views.setOnClickPendingIntent(extraBoxIds[idx], makeOpenTabIntent(context, "agenda", extraReqCodes[idx]));
            } else {
                views.setViewVisibility(extraBoxIds[idx], View.GONE);
            }
        }

        views.setOnClickPendingIntent(R.id.widgetRoot, makeOpenTabIntent(context, "kalender", 2001));
        views.setOnClickPendingIntent(R.id.boxWidgetClock, makeOpenTabIntent(context, "kalender", 2002));
        views.setOnClickPendingIntent(R.id.boxWidgetClockCentered, makeOpenTabIntent(context, "kalender", 2007));
        views.setOnClickPendingIntent(R.id.boxWidgetPrayer, makeOpenTabIntent(context, "sholat", 2003));
        views.setOnClickPendingIntent(R.id.boxWidgetPrayerCentered, makeOpenTabIntent(context, "sholat", 2008));
        views.setOnClickPendingIntent(R.id.boxWidgetPrayerRow5, makeOpenTabIntent(context, "sholat", 2006));
        views.setOnClickPendingIntent(R.id.boxWidgetAgenda, makeOpenTabIntent(context, "agenda", 2004));

        Intent refreshIntent = new Intent(context, FalakWidgetProvider.class);
        refreshIntent.setAction(ACTION_REFRESH);
        PendingIntent refreshPi = PendingIntent.getBroadcast(
                context, 2005, refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.btnWidgetRefresh, refreshPi);

        mgr.updateAppWidget(appWidgetId, views.remote);
        RENDER_CACHE.put(appWidgetId, new RenderState(signature, remainingText));
    }

    private static PendingIntent makeOpenTabIntent(Context context, String tabId, int reqCode) {
        Intent i = new Intent(context, MainActivity.class);
        i.putExtra(EXTRA_OPEN_TAB, tabId);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(
                context, reqCode, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}

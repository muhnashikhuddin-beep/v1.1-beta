package com.kalender.falak;

import android.Manifest;
import android.accounts.Account;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CalendarContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class GoogleCalendarSyncHelper {

    public static long parseLongSafe(String s, long fallback) {
        if (s == null) return fallback;
        try {
            String t = s.trim();
            if (t.isEmpty()) return fallback;
            return Long.parseLong(t);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    public static boolean hasCalendarPermission(Context context) {
        if (context == null) return false;
        try {
            return context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
                    && context.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static class CalEntry {
        long id;
        String displayName;
        String accountName;
        String accountType;
        boolean isPrimary;
        boolean isGoogle;
        boolean syncEvents;
        boolean visible;
        int accessLevel;
    }

    public static void requestImmediateSyncForCalendar(Context context, long calendarId, boolean uploadOnly) {
        if (!hasCalendarPermission(context) || calendarId <= 0L) return;
        Cursor c = null;
        try {
            ContentResolver cr = context.getContentResolver();
            Uri calUri = ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, calendarId);
            c = cr.query(calUri, new String[]{
                    CalendarContract.Calendars.ACCOUNT_NAME,
                    CalendarContract.Calendars.ACCOUNT_TYPE
            }, null, null, null);
            if (c != null && c.moveToFirst()) {
                String accName = c.getString(0);
                String accType = c.getString(1);
                if (accName != null && !accName.trim().isEmpty() && accType != null && !accType.trim().isEmpty()) {
                    Account account = new Account(accName, accType);
                    try {
                        ContentResolver.setSyncAutomatically(account, CalendarContract.AUTHORITY, true);
                    } catch (Throwable ignored) {}
                    Bundle extras = new Bundle();
                    extras.putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true);
                    extras.putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true);
                    if (uploadOnly) {
                        extras.putBoolean(ContentResolver.SYNC_EXTRAS_UPLOAD, true);
                    }
                    ContentResolver.requestSync(account, CalendarContract.AUTHORITY, extras);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) {
                try { c.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private static long getCalendarIdOfEvent(ContentResolver cr, long eventId) {
        Cursor c = null;
        try {
            Uri uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId);
            c = cr.query(uri, new String[]{CalendarContract.Events.CALENDAR_ID}, null, null, null);
            if (c != null && c.moveToFirst()) {
                return c.getLong(0);
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) {
                try { c.close(); } catch (Throwable ignored) {}
            }
        }
        return 0L;
    }

    public static String listWritableCalendarsJson(Context context) {
        JSONArray arr = new JSONArray();
        if (!hasCalendarPermission(context)) return arr.toString();

        List<CalEntry> list = new ArrayList<>();
        String[] projection = new String[]{
                CalendarContract.Calendars._ID,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME,
                CalendarContract.Calendars.ACCOUNT_TYPE,
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
                CalendarContract.Calendars.IS_PRIMARY,
                CalendarContract.Calendars.SYNC_EVENTS,
                CalendarContract.Calendars.VISIBLE
        };
        String selection = CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL + " >= ?";
        String[] selArgs = new String[]{String.valueOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR)};

        Cursor cursor = null;
        try {
            ContentResolver cr = context.getContentResolver();
            cursor = cr.query(CalendarContract.Calendars.CONTENT_URI, projection, selection, selArgs, null);
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    CalEntry e = new CalEntry();
                    e.id = cursor.getLong(0);
                    e.displayName = cursor.getString(1);
                    e.accountName = cursor.getString(2);
                    e.accountType = cursor.getString(3);
                    e.accessLevel = cursor.getInt(4);
                    e.isPrimary = cursor.getInt(5) == 1;
                    e.syncEvents = cursor.getInt(6) == 1;
                    e.visible = cursor.getInt(7) == 1;
                    if (e.displayName == null) e.displayName = "Kalender #" + e.id;
                    if (e.accountName == null) e.accountName = "";
                    if (e.accountType == null) e.accountType = "";
                    e.isGoogle = "com.google".equalsIgnoreCase(e.accountType);
                    String lowerAcc = e.accountName.toLowerCase(Locale.US);
                    if (lowerAcc.contains("#holiday@group.v.calendar.google.com")
                            || lowerAcc.contains("#contacts@group.v.calendar.google.com")) {
                        continue;
                    }
                    list.add(e);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (cursor != null) {
                try { cursor.close(); } catch (Throwable ignored) {}
            }
        }

        Collections.sort(list, (a, b) -> {
            int sa = (a.isGoogle ? 100 : 0) + (a.syncEvents ? 40 : 0) + (a.isPrimary ? 20 : 0)
                    + (a.visible ? 10 : 0) + (a.accessLevel >= CalendarContract.Calendars.CAL_ACCESS_OWNER ? 5 : 0);
            int sb = (b.isGoogle ? 100 : 0) + (b.syncEvents ? 40 : 0) + (b.isPrimary ? 20 : 0)
                    + (b.visible ? 10 : 0) + (b.accessLevel >= CalendarContract.Calendars.CAL_ACCESS_OWNER ? 5 : 0);
            if (sa != sb) return Integer.compare(sb, sa);
            return a.displayName.compareToIgnoreCase(b.displayName);
        });

        try {
            for (CalEntry e : list) {
                JSONObject o = new JSONObject();
                o.put("id", String.valueOf(e.id));
                o.put("displayName", e.displayName);
                o.put("accountName", e.accountName);
                o.put("accountType", e.accountType);
                o.put("isPrimary", e.isPrimary);
                o.put("isGoogle", e.isGoogle);
                o.put("syncEvents", e.syncEvents);
                String label = e.displayName;
                if (!e.accountName.isEmpty() && !e.accountName.equalsIgnoreCase(e.displayName)) {
                    label = e.displayName + " (" + e.accountName + ")";
                }
                if (e.isGoogle) {
                    label = (e.isPrimary ? "[Google Utama] " : "[Google] ") + label;
                }
                if (!e.syncEvents) {
                    label += " [Sync Off]";
                }
                o.put("label", label);
                arr.put(o);
            }
        } catch (Throwable ignored) {
        }
        return arr.toString();
    }

    private static long parseDateTimeMs(String dateIso, String hhmm, TimeZone tz) {
        String[] dp = (dateIso != null ? dateIso.trim() : "").split("-");
        if (dp.length != 3) return -1L;
        int y = Integer.parseInt(dp[0]);
        int m = Integer.parseInt(dp[1]);
        int d = Integer.parseInt(dp[2]);
        int hh = 8, mm = 0;
        if (hhmm != null && hhmm.contains(":")) {
            String[] tp = hhmm.trim().split(":");
            if (tp.length >= 2) {
                hh = Math.max(0, Math.min(23, Integer.parseInt(tp[0])));
                mm = Math.max(0, Math.min(59, Integer.parseInt(tp[1])));
            }
        }
        Calendar c = Calendar.getInstance(tz);
        c.clear();
        c.set(y, m - 1, d, hh, mm, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static boolean isEventRecurring(ContentResolver cr, long eventId) {
        Cursor c = null;
        try {
            Uri uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId);
            c = cr.query(uri, new String[]{CalendarContract.Events.RRULE}, null, null, null);
            if (c != null && c.moveToFirst()) {
                String rrule = c.getString(0);
                return rrule != null && !rrule.trim().isEmpty();
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) {
                try { c.close(); } catch (Throwable ignored) {}
            }
        }
        return false;
    }

    public static long upsertEventToAndroid(
            Context context,
            long calendarId,
            long existingEventId,
            String title,
            String dateIso,
            String startHHMM,
            String endHHMM,
            String location) {
        return upsertEventToAndroid(context, calendarId, existingEventId, title, dateIso, startHHMM, endHHMM, location, null);
    }
    public static long upsertEventToAndroid(Context context, long calendarId, long existingEventId,
            String title, String dateIso, String startHHMM, String endHHMM, String location, String note) {
        return upsertEventToAndroidInternal(context, calendarId, existingEventId, title, dateIso, startHHMM, endHHMM, location, note, true);
    }

    private static long upsertEventToAndroidInternal(
            Context context,
            long calendarId,
            long existingEventId,
            String title,
            String dateIso,
            String startHHMM,
            String endHHMM,
            String location,
            String note,
            boolean triggerSyncNow) {
        if (!hasCalendarPermission(context) || calendarId <= 0 || title == null || title.trim().isEmpty()) {
            return -1L;
        }
        try {
            TimeZone tz = TimeZone.getDefault();
            long startMs = parseDateTimeMs(dateIso, startHHMM, tz);
            if (startMs <= 0L) return -1L;
            long endMs = parseDateTimeMs(dateIso, endHHMM, tz);
            if (endMs <= startMs) {
                endMs = startMs + 60L * 60L * 1000L;
            }

            ContentResolver cr = context.getContentResolver();

            if (existingEventId > 0L) {
                long owner = getCalendarIdOfEvent(cr, existingEventId);
                if (owner > 0L && owner != calendarId) return -1L;
                boolean recurring = isEventRecurring(cr, existingEventId);
                ContentValues uv = new ContentValues();
                uv.put(CalendarContract.Events.TITLE, title.trim());
                uv.put(CalendarContract.Events.EVENT_LOCATION, location != null ? location.trim() : "");
                if (note != null) uv.put(CalendarContract.Events.DESCRIPTION, note);
                if (!recurring) {
                    uv.put(CalendarContract.Events.DTSTART, startMs);
                    uv.put(CalendarContract.Events.DTEND, endMs);
                    uv.put(CalendarContract.Events.EVENT_TIMEZONE, tz.getID());
                    uv.put(CalendarContract.Events.ALL_DAY, 0);
                    uv.putNull(CalendarContract.Events.DURATION);
                }
                Uri updateUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existingEventId);
                int rows = cr.update(updateUri, uv, null, null);
                if (rows > 0) {
                    if (triggerSyncNow) requestImmediateSyncForCalendar(context, calendarId, true);
                    return existingEventId;
                }
            }

            ContentValues cv = new ContentValues();
            cv.put(CalendarContract.Events.CALENDAR_ID, calendarId);
            cv.put(CalendarContract.Events.TITLE, title.trim());
            cv.put(CalendarContract.Events.DTSTART, startMs);
            cv.put(CalendarContract.Events.DTEND, endMs);
            cv.put(CalendarContract.Events.EVENT_TIMEZONE, tz.getID());
            cv.put(CalendarContract.Events.EVENT_LOCATION, location != null ? location.trim() : "");
            if (note != null) cv.put(CalendarContract.Events.DESCRIPTION, note);
            cv.put(CalendarContract.Events.ALL_DAY, 0);
            cv.put(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_BUSY);

            Uri inserted = cr.insert(CalendarContract.Events.CONTENT_URI, cv);
            if (inserted != null) {
                long newId = ContentUris.parseId(inserted);
                if (triggerSyncNow) requestImmediateSyncForCalendar(context, calendarId, true);
                return newId;
            }
        } catch (Throwable ignored) {
        }
        return -1L;
    }

    public static boolean deleteEventFromAndroid(Context context, long existingEventId) {
        if (!hasCalendarPermission(context) || existingEventId <= 0L) return false;
        try {
            ContentResolver cr = context.getContentResolver();
            long calId = getCalendarIdOfEvent(cr, existingEventId);
            Uri delUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existingEventId);
            boolean deleted = cr.delete(delUri, null, null) > 0;
            if (deleted && calId > 0L) {
                requestImmediateSyncForCalendar(context, calId, true);
            }
            return deleted;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String fmtIsoDate(Calendar c) {
        return String.format(Locale.US, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    private static String fmtHHMM(Calendar c) {
        return String.format(Locale.US, "%02d:%02d",
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    public static String pullEventsFromAndroidJson(Context context, long calendarId) {
        JSONObject res = new JSONObject();
        JSONArray eventsArr = new JSONArray();
        try {
            res.put("ok", false);
            res.put("complete", false);
            res.put("calendarId", String.valueOf(calendarId));
            res.put("events", eventsArr);

            if (!hasCalendarPermission(context) || calendarId <= 0L) {
                res.put("error", "no_permission_or_calendar");
                return res.toString();
            }

            // Paksa Android SyncManager menyinkronkan akun Google Kalender segera
            requestImmediateSyncForCalendar(context, calendarId, false);

            TimeZone localTz = TimeZone.getDefault();
            TimeZone utcTz = TimeZone.getTimeZone("UTC");

            Calendar cStart = Calendar.getInstance(localTz);
            cStart.add(Calendar.DAY_OF_YEAR, -90);
            cStart.set(Calendar.HOUR_OF_DAY, 0);
            cStart.set(Calendar.MINUTE, 0);
            cStart.set(Calendar.SECOND, 0);
            cStart.set(Calendar.MILLISECOND, 0);
            long rangeStartMs = cStart.getTimeInMillis();

            Calendar cEnd = Calendar.getInstance(localTz);
            cEnd.add(Calendar.DAY_OF_YEAR, 540);
            cEnd.set(Calendar.HOUR_OF_DAY, 23);
            cEnd.set(Calendar.MINUTE, 59);
            cEnd.set(Calendar.SECOND, 59);
            cEnd.set(Calendar.MILLISECOND, 999);
            long rangeEndMs = cEnd.getTimeInMillis();

            res.put("windowStartIso", fmtIsoDate(cStart));
            res.put("windowEndIso", fmtIsoDate(cEnd));

            Uri.Builder builder = CalendarContract.Instances.CONTENT_URI.buildUpon();
            ContentUris.appendId(builder, rangeStartMs);
            ContentUris.appendId(builder, rangeEndMs);

            String[] projection = new String[]{
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.EVENT_LOCATION,
                    CalendarContract.Instances.ALL_DAY,
                    CalendarContract.Instances.CALENDAR_ID,
                    CalendarContract.Instances.DESCRIPTION
            };
            String selection = CalendarContract.Instances.CALENDAR_ID + " = ?";
            String[] selArgs = new String[]{String.valueOf(calendarId)};

            Cursor cursor = null;
            int count = 0;
            try {
                ContentResolver cr = context.getContentResolver();
                // A missing calendar or unavailable provider is not an empty agenda list.
                Uri selected = ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, calendarId);
                try (Cursor calendar = cr.query(selected, new String[]{CalendarContract.Calendars._ID}, null, null, null)) {
                    if (calendar == null || !calendar.moveToFirst()) {
                        res.put("error", "calendar_unavailable");
                        return res.toString();
                    }
                }
                cursor = cr.query(builder.build(), projection, selection, selArgs, CalendarContract.Instances.BEGIN + " ASC");
                if (cursor == null) {
                    res.put("error", "calendar_query_failed");
                    return res.toString();
                }
                if (cursor != null) {
                    Calendar tmpStart = Calendar.getInstance(localTz);
                    Calendar tmpEnd = Calendar.getInstance(localTz);
                    Calendar tmpUtc = Calendar.getInstance(utcTz);

                    while (cursor.moveToNext() && count < 600) {
                        long eventId = cursor.getLong(0);
                        long beginMs = cursor.getLong(1);
                        long endMs = cursor.getLong(2);
                        String title = cursor.getString(3);
                        String loc = cursor.getString(4);
                        boolean allDay = cursor.getInt(5) == 1;

                        if (title == null || title.trim().isEmpty()) continue;

                        String dateIso;
                        String startStr;
                        String endStr;

                        if (allDay) {
                            tmpUtc.setTimeInMillis(beginMs);
                            dateIso = fmtIsoDate(tmpUtc);
                            startStr = "00:00";
                            endStr = "23:59";
                        } else {
                            tmpStart.setTimeInMillis(beginMs);
                            tmpEnd.setTimeInMillis(endMs > beginMs ? endMs : (beginMs + 3600000L));
                            dateIso = fmtIsoDate(tmpStart);
                            startStr = fmtHHMM(tmpStart);
                            endStr = fmtHHMM(tmpEnd);
                        }

                        JSONObject ev = new JSONObject();
                        ev.put("nativeEventId", String.valueOf(eventId));
                        ev.put("instanceKey", eventId + "_" + dateIso + "_" + startStr);
                        ev.put("title", title.trim());
                        ev.put("date", dateIso);
                        ev.put("start", startStr);
                        ev.put("end", endStr);
                        ev.put("location", loc != null ? loc.trim() : "");
                        ev.put("note", cursor.getString(7) == null ? "" : cursor.getString(7));
                        ev.put("allDay", allDay);
                        eventsArr.put(ev);
                        count++;
                    }
                }
            } finally {
                if (cursor != null) {
                    try { cursor.close(); } catch (Throwable ignored) {}
                }
            }

            // At the limit, completeness cannot be guaranteed. Never delete absent items.
            res.put("complete", count < 600);
            res.put("ok", true);
            res.put("count", count);
        } catch (Throwable e) {
            try {
                res.put("ok", false);
                res.put("error", e.getMessage() != null ? e.getMessage() : "sync_error");
            } catch (Throwable ignored) {}
        }
        return res.toString();
    }

    public static String pushBulkAgendasJson(Context context, long calendarId, String agendasJsonStr) {
        JSONArray mapped = new JSONArray();
        if (!hasCalendarPermission(context) || calendarId <= 0L || agendasJsonStr == null || agendasJsonStr.isEmpty()) {
            return mapped.toString();
        }
        boolean anyPushed = false;
        try {
            JSONArray input = new JSONArray(agendasJsonStr);
            for (int i = 0; i < input.length(); i++) {
                JSONObject ag = input.optJSONObject(i);
                if (ag == null) continue;
                String agendaId = ag.optString("id", "");
                String title = ag.optString("title", "");
                String date = ag.optString("date", "");
                String start = ag.optString("start", "08:00");
                String end = ag.optString("end", "09:00");
                String loc = ag.optString("location", "");
                long existingEvId = parseLongSafe(ag.optString("nativeEventId", "0"), 0L);

                long newEvId = upsertEventToAndroidInternal(context, calendarId, existingEvId, title, date, start, end, loc, ag.has("note") && !ag.isNull("note") ? ag.optString("note", "") : null, false);
                if (newEvId > 0L) {
                    anyPushed = true;
                    JSONObject item = new JSONObject();
                    item.put("agendaId", agendaId);
                    item.put("nativeEventId", String.valueOf(newEvId));
                    item.put("calendarId", String.valueOf(calendarId));
                    mapped.put(item);
                }
            }
            if (anyPushed) {
                requestImmediateSyncForCalendar(context, calendarId, true);
            }
        } catch (Throwable ignored) {
        }
        return mapped.toString();
    }
}

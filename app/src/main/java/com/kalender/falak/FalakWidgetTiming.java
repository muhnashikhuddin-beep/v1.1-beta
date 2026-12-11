package com.kalender.falak;

/** Pure timing rules shared by the home-screen widget and regression tests. */
final class FalakWidgetTiming {
    private static final long MINUTE_MS = 60_000L;

    private FalakWidgetTiming() {}

    static long remainingMinutes(long nowMs, long targetMs) {
        long remaining = Math.max(0L, targetMs - nowMs);
        return remaining / MINUTE_MS + (remaining % MINUTE_MS == 0 ? 0 : 1);
    }

    static long nextRefreshEpochMs(long nowMs, long targetMs) {
        // Align to both the civil minute (agenda) and the countdown's minute boundary.
        long nextCivilMinute = nowMs - Math.floorMod(nowMs, MINUTE_MS) + MINUTE_MS;
        long minutes = remainingMinutes(nowMs, targetMs);
        if (minutes == 0) return nextCivilMinute;
        long nextCountdownMinute = targetMs - (minutes - 1) * MINUTE_MS;
        return Math.min(nextCivilMinute, nextCountdownMinute) + 100L;
    }

    static boolean agendaRelevant(String dateIso, String todayIso, String nowHM,
                                  String startTime, String endTime) {
        if (dateIso == null || dateIso.isEmpty()) return true;
        int cmp = dateIso.compareTo(todayIso);
        if (cmp != 0) return cmp > 0;
        // A pre-v96 payload does not store end times; keep it until a fresh sync.
        if (endTime == null) return true;
        String until = isClock(endTime) ? endTime : startTime;
        return !isClock(until) || until.compareTo(nowHM) >= 0;
    }

    private static boolean isClock(String text) {
        return text != null && text.matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]");
    }
}

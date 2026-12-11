package com.kalender.falak;

public final class FalakWidgetTimingTest {
    private static int checks = 0;

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        checks++;
    }

    public static void main(String[] args) {
        long m = 60_000L;
        long t = 200L * m + 23_000L;
        check(FalakWidgetTiming.remainingMinutes(t - 201*m, t) == 201, "3:21 exact");
        check(FalakWidgetTiming.remainingMinutes(t - 200*m - 1, t) == 201, "round up before boundary");
        check(FalakWidgetTiming.remainingMinutes(t - 200*m, t) == 200, "decrement at boundary");
        check(FalakWidgetTiming.remainingMinutes(t - 1, t) == 1, "last millisecond");
        check(FalakWidgetTiming.remainingMinutes(t, t) == 0, "at prayer");
        check(FalakWidgetTiming.remainingMinutes(t + 1, t) == 0, "never negative");
        check(FalakWidgetTiming.nextRefreshEpochMs(t - 200*m - 500, t) == t - 200*m + 500, "minimum one-second gap");
        check(FalakWidgetTiming.nextRefreshEpochMs(t - 24_000L, t) == t + 100, "single countdown boundary");
        check(FalakWidgetTiming.nextRefreshEpochMs(t - 4*m + 100, t) == t - 3*m + 100, "one tick per minute");
        check(FalakWidgetTiming.nextRefreshEpochMs(t, t) > t, "expired target not a busy loop");
        String d = "2026-12-11";
        check(FalakWidgetTiming.agendaRelevant(d,d,"11:34","12:00",""), "upcoming today");
        check(FalakWidgetTiming.agendaRelevant(d,d,"12:30","12:00","13:00"), "ongoing");
        check(!FalakWidgetTiming.agendaRelevant(d,d,"13:01","12:00","13:00"), "finished");
        check(!FalakWidgetTiming.agendaRelevant(d,d,"12:01","12:00",""), "start-only finished");
        check(FalakWidgetTiming.agendaRelevant(d,d,"12:00","12:00",""), "current minute");
        check(FalakWidgetTiming.agendaRelevant(d,d,"23:59","Tahunan",""), "annual");
        check(FalakWidgetTiming.agendaRelevant("2026-12-12",d,"23:59","04:00",""), "future");
        check(!FalakWidgetTiming.agendaRelevant("2026-12-10",d,"00:00","23:00",""), "past day");
        check(FalakWidgetTiming.agendaRelevant(d,d,"23:00","12:00",null), "legacy payload");
        System.out.println("Widget timing: "+checks+" checks passed");
    }
}

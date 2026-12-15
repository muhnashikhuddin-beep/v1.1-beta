package com.kalender.falak;

/** Widget space calculations, in dp and sp, independent of launcher APIs. */
final class FalakWidgetLayoutRules {
    private FalakWidgetLayoutRules() {}
    static int width(int minW, int maxW, boolean landscape) {
        int w = landscape ? maxW : minW;
        return w > 0 ? w : (minW > 0 ? minW : 180);
    }
    static int height(int minH, int maxH, boolean landscape) {
        int h = landscape ? minH : maxH;
        return h > 0 ? h : (minH > 0 ? minH : 100);
    }
    // Reserve a separate 32dp touch area and 20dp content padding.
    static int contentWidth(int w) { return Math.max(16, w - 52); }
    static boolean vertical(String mode, String layout, int w, int h) {
        if ("vertical".equals(layout) || "centered".equals(layout)) return true;
        int available = contentWidth(w);
        if ("full".equals(mode)) return available < 205;
        if ("center".equals(mode) && !"horizontal".equals(layout)) return true;
        return available < 175;
    }
    static float font(float wanted, float availableDp, float emWidth, float fontRatio) {
        float ratio = Math.max(1f, fontRatio);
        return Math.max(6f, Math.min(wanted, Math.max(0f, availableDp) / (emWidth * ratio)));
    }
    static float clock(String mode, boolean vertical, int w, int h, float scale, float fontRatio) {
        float base = "center".equals(mode) ? 48f : ("compact".equals(mode) ? 40f : 34f);
        int available = contentWidth(w);
        float clockW = vertical ? available - 4f : ("full".equals(mode) ? available * .51f - 30f : available * .48f - 5f);
        float maxHeight = h < 65 ? Math.max(12f, h - 22f) : (vertical ? Math.max(16f, h * .30f) : Math.max(16f, h * .52f));
        return font(base * scale, Math.min(clockW, maxHeight * 3.15f), 3.15f, fontRatio);
    }
    static boolean showDates(int h, boolean vertical) { return h >= (vertical ? 76 : 48); }
    static boolean showPrayerRow(int h, boolean vertical) { return h >= (vertical ? 148 : 112); }
    static int agendaRows(int h, boolean vertical, boolean prayer, boolean meta) {
        int reserved = (vertical ? 62 : 43) + (prayer ? 35 : 0) + (meta ? 18 : 0) + 14;
        return Math.max(0, Math.min(5, (h - reserved) / 19));
    }
}

package com.kalender.falak;

/** Widget space calculations in dp/sp; preserve build-99 proportions when space permits. */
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
    static int horizontalPadding(String mode, int w) {
        int normal = "full".equals(mode) ? 12 : 14;
        return w < 160 ? 6 : normal;
    }
    static int verticalPadding(String mode, int h) {
        int normal = "center".equals(mode) ? 10 : 8;
        return h < 65 ? 4 : (h < 90 ? 6 : normal);
    }
    static int contentWidth(String mode, int w) {
        return Math.max(16, w - 2 * horizontalPadding(mode, w));
    }
    static boolean vertical(String mode, String layout, int w, int h) {
        if ("vertical".equals(layout) || "centered".equals(layout)) return true;
        int available = contentWidth(mode, w);
        if ("full".equals(mode)) return available < 205;
        if ("center".equals(mode) && !"horizontal".equals(layout)) return h >= 76 || available < 175;
        return available < 175;
    }
    static float font(float wanted, float availableDp, float emWidth, float fontRatio) {
        float ratio = Math.max(1f, fontRatio);
        return Math.max(6f, Math.min(wanted, Math.max(0f, availableDp) / (emWidth * ratio)));
    }
    static float clock(String mode, boolean vertical, int w, int h, float scale, float fontRatio) {
        float base = "center".equals(mode) ? 48f : ("compact".equals(mode) ? 40f : 34f);
        int available = contentWidth(mode, w);
        float clockW = vertical ? available - 4f : ("full".equals(mode) ? available * .52f - 26f : available * .48f - 5f);
        int contentH = Math.max(12, h - 2 * verticalPadding(mode, h));
        float maxHeight = h < 65 ? Math.max(12f, contentH - 8f)
                : (vertical ? Math.max(16f, contentH * .40f) : Math.max(16f, contentH * .70f));
        return font(base * scale, Math.min(clockW, maxHeight * 3.15f), 3.15f, fontRatio);
    }
    static float dateScale(String mode, boolean vertical, int w, float scale, float fontRatio) {
        int normalWidth = "full".equals(mode) ? (vertical ? 150 : 245) : (vertical ? 130 : 240);
        float fit = Math.max(.65f, (float)contentWidth(mode,w) / normalWidth);
        return Math.min(scale, fit) / Math.max(1f,fontRatio);
    }
    // Keep the date/time footer outside the title's flexible space.
    static int compactGap(int height, float scale) {
        int usable = height - 2 * verticalPadding("compact", height);
        int spare = usable - Math.round(88f * scale);
        return Math.max(2, Math.min(40, 4 + Math.round(spare * .24f)));
    }
    static String compactMeta(String date, String village, int height, float scale) {
        if (date.isEmpty()) return village;
        if (village.isEmpty()) return date;
        return date + (height >= 105 * scale ? "\n" : " • ") + village;
    }
    static boolean compactSplitPrayer(int width, int height, float scale) {
        float right = (contentWidth("compact", width) - 20f) / 2.32f;
        return height >= 125 * scale && right < 134 * scale;
    }
    static boolean showDates(int h, boolean vertical) { return h >= (vertical ? 76 : 48); }
    static boolean showPrayerRow(int h, boolean vertical) { return h >= (vertical ? 148 : 112); }
    static int agendaRows(int h, boolean vertical, boolean prayer, boolean meta) {
        int reserved = (vertical ? 62 : 43) + (prayer ? 35 : 0) + (meta ? 18 : 0) + 14;
        return Math.max(0, Math.min(5, (h - reserved) / 19));
    }
}

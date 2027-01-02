package com.example.brahmastra.widgets;

import android.content.Context;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.brahmastra.utils.HomePagesLayoutHelper;
import com.example.brahmastra.utils.LauncherPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Registry and persistence manager for Brahmastra's built-in in-process Material 3 widgets.
 * Delegates enabled widgets and clock style to {@link LauncherPreferences}.
 */
public final class WidgetRegistry {

    private static final String KEY_WIDGET_PAGES = "pref_widget_pages";
    private static final String KEY_WIDGET_ROW_SPANS = "pref_widget_row_spans";
    private static final String KEY_WIDGET_ORDER = "pref_widget_order";
    private static final String KEY_AT_A_GLANCE_VARIANT = "pref_at_a_glance_variant";

    public static final int MIN_WIDGET_ROW_SPAN = 1;
    public static final int MAX_WIDGET_ROW_SPAN = 4;

    public static final String WIDGET_AT_A_GLANCE = "at_a_glance";
    public static final String WIDGET_M3_CLOCK = "m3_clock";
    public static final String WIDGET_DEVICE_HEALTH = "device_health_kiosk";
    public static final String WIDGET_SESSION_SHIFT = "kiosk_shift_notes";
    public static final String WIDGET_TODO_LIST = "todo_list";
    public static final String WIDGET_STACK = "live_widget_stack";

    public static final class WidgetSpec {
        @NonNull public final String id;
        @NonNull public final String title;
        @NonNull public final String description;
        public final int defaultPage;
        @NonNull public final List<String> styleVariants;

        public WidgetSpec(
                @NonNull String id,
                @NonNull String title,
                @NonNull String description,
                int defaultPage,
                @NonNull List<String> styleVariants) {
            this.id = id;
            this.title = title;
            this.description = description;
            this.defaultPage = defaultPage;
            this.styleVariants = Collections.unmodifiableList(styleVariants);
        }
    }

    private static final List<WidgetSpec> SPECS = Collections.unmodifiableList(Arrays.asList(
            new WidgetSpec(
                    WIDGET_AT_A_GLANCE,
                    "At a Glance",
                    "Date, greeting, kiosk shield & live micro-status",
                    0,
                    Arrays.asList("expressive", "compact")
            ),
            new WidgetSpec(
                    WIDGET_M3_CLOCK,
                    "Material You Clock",
                    "Stacked digital, compact pill, or scalloped analog dial",
                    0,
                    Arrays.asList(
                            LauncherPreferences.CLOCK_STACKED,
                            LauncherPreferences.CLOCK_COMPACT,
                            LauncherPreferences.CLOCK_ANALOG
                    )
            ),
            new WidgetSpec(
                    WIDGET_DEVICE_HEALTH,
                    "Device Health & Kiosk",
                    "Battery, Wi-Fi/BT policy, lock guard & storage",
                    1,
                    Collections.emptyList()
            ),
            new WidgetSpec(
                    WIDGET_SESSION_SHIFT,
                    "Session & Shift Notes",
                    "30-min session countdown, operator badge & local note",
                    1,
                    Collections.emptyList()
            ),
            new WidgetSpec(
                    WIDGET_TODO_LIST,
                    "To-Do List",
                    "Interactive checklist with progress bar & resizable height",
                    0,
                    Arrays.asList("1 row", "2 rows", "3 rows", "4 rows")
            ),
            new WidgetSpec(
                    WIDGET_STACK,
                    "Live Widget Stack",
                    "Swipeable Clock, To-Do & Battery/Device in one compact slot",
                    0,
                    Arrays.asList("1 row", "2 rows", "3 rows", "4 rows")
            )
    ));

    private WidgetRegistry() {
    }

    @NonNull
    public static List<WidgetSpec> getAllWidgets() {
        return SPECS;
    }

    @Nullable
    public static WidgetSpec getWidgetSpec(@Nullable String widgetId) {
        if (widgetId == null) return null;
        for (WidgetSpec spec : SPECS) {
            if (spec.id.equals(widgetId)) {
                return spec;
            }
        }
        return null;
    }

    @NonNull
    public static Set<String> getEnabledWidgetIds(@NonNull Context context) {
        return LauncherPreferences.getInstance(context).getEnabledWidgets();
    }

    public static boolean isWidgetEnabled(@NonNull Context context, @NonNull String widgetId) {
        return LauncherPreferences.getInstance(context).isWidgetEnabled(widgetId);
    }

    public static void setWidgetEnabled(@NonNull Context context, @NonNull String widgetId, boolean enabled) {
        LauncherPreferences.getInstance(context).setWidgetEnabled(widgetId, enabled);
    }

    public static int getWidgetPage(@NonNull Context context, @NonNull String widgetId) {
        Map<String, Integer> map = loadPageMap(context);
        Integer page = map.get(widgetId);
        int maxPage = HomePagesLayoutHelper.DEFAULT_MAX_PAGES - 1;
        if (page != null) {
            return Math.max(0, Math.min(maxPage, page));
        }
        WidgetSpec spec = getWidgetSpec(widgetId);
        return spec != null ? spec.defaultPage : 0;
    }

    public static void setWidgetPage(@NonNull Context context, @NonNull String widgetId, int pageIndex) {
        int maxPage = HomePagesLayoutHelper.DEFAULT_MAX_PAGES - 1;
        int clamped = Math.max(0, Math.min(maxPage, pageIndex));
        Map<String, Integer> map = loadPageMap(context);
        map.put(widgetId, clamped);
        savePageMap(context, map);
    }

    public static int getWidgetRowSpan(@NonNull Context context, @NonNull String widgetId) {
        Map<String, Integer> spans = loadIntMap(context, KEY_WIDGET_ROW_SPANS);
        Integer custom = spans.get(widgetId);
        if (custom != null) {
            return Math.max(MIN_WIDGET_ROW_SPAN, Math.min(MAX_WIDGET_ROW_SPAN, custom));
        }
        return getWidgetRowCost(widgetId);
    }

    public static void setWidgetRowSpan(@NonNull Context context, @NonNull String widgetId, int rowSpan) {
        int clamped = Math.max(MIN_WIDGET_ROW_SPAN, Math.min(MAX_WIDGET_ROW_SPAN, rowSpan));
        Map<String, Integer> spans = loadIntMap(context, KEY_WIDGET_ROW_SPANS);
        spans.put(widgetId, clamped);
        saveIntMap(context, KEY_WIDGET_ROW_SPANS, spans);
    }

    public static boolean moveWidgetOnPage(@NonNull Context context, int pageIndex, @NonNull String widgetId, int delta) {
        List<String> onPage = getCanvasWidgetsForPage(context, pageIndex);
        int idx = onPage.indexOf(widgetId);
        int target = idx + delta;
        if (idx < 0 || target < 0 || target >= onPage.size()) {
            return false;
        }
        Collections.swap(onPage, idx, target);

        List<String> existingOrder = getWidgetOrder(context);
        List<String> fullOrder = new ArrayList<>(existingOrder.size());
        int pageCursor = 0;
        for (String id : existingOrder) {
            if (onPage.contains(id)) {
                fullOrder.add(onPage.get(pageCursor++));
            } else {
                fullOrder.add(id);
            }
        }
        while (pageCursor < onPage.size()) {
            fullOrder.add(onPage.get(pageCursor++));
        }
        context.getSharedPreferences(LauncherPreferences.getInstance(context).getPrefsName(), Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_WIDGET_ORDER, TextUtils.join(",", fullOrder))
                .apply();
        return true;
    }

    /**
     * Swaps widget page assignments between {@code pageA} and {@code pageB} (excluding header At a Glance).
     */
    public static void swapPages(@NonNull Context context, int pageA, int pageB) {
        if (pageA == pageB) {
            return;
        }
        Map<String, Integer> map = loadPageMap(context);
        for (WidgetSpec spec : SPECS) {
            if (WIDGET_AT_A_GLANCE.equals(spec.id)) continue;
            if (!map.containsKey(spec.id)) {
                map.put(spec.id, spec.defaultPage);
            }
        }
        for (String id : getEnabledWidgetIds(context)) {
            if (!WIDGET_AT_A_GLANCE.equals(id) && !map.containsKey(id)) {
                map.put(id, getWidgetPage(context, id));
            }
        }
        boolean changed = false;
        for (Map.Entry<String, Integer> entry : map.entrySet()) {
            if (WIDGET_AT_A_GLANCE.equals(entry.getKey())) continue;
            int p = entry.getValue();
            if (p == pageA) {
                entry.setValue(pageB);
                changed = true;
            } else if (p == pageB) {
                entry.setValue(pageA);
                changed = true;
            }
        }
        if (changed) {
            savePageMap(context, map);
        }
    }

    /**
     * Shifts down widget page indices greater than {@code removedPage} after deleting a blank page.
     */
    public static void removePageIndex(@NonNull Context context, int removedPage) {
        Map<String, Integer> map = loadPageMap(context);
        for (WidgetSpec spec : SPECS) {
            if (WIDGET_AT_A_GLANCE.equals(spec.id)) continue;
            if (!map.containsKey(spec.id)) {
                map.put(spec.id, spec.defaultPage);
            }
        }
        boolean changed = false;
        for (Map.Entry<String, Integer> entry : map.entrySet()) {
            if (WIDGET_AT_A_GLANCE.equals(entry.getKey())) continue;
            int p = entry.getValue();
            if (p > removedPage) {
                entry.setValue(p - 1);
                changed = true;
            }
        }
        if (changed) {
            savePageMap(context, map);
        }
    }

    @NonNull
    public static List<String> getWidgetOrder(@NonNull Context context) {
        String raw = context.getSharedPreferences(LauncherPreferences.getInstance(context).getPrefsName(), Context.MODE_PRIVATE)
                .getString(KEY_WIDGET_ORDER, "");
        List<String> result = new ArrayList<>();
        if (raw != null && !raw.isEmpty()) {
            for (String token : raw.split(",")) {
                String trimmed = token.trim();
                if (!trimmed.isEmpty() && !result.contains(trimmed)) {
                    result.add(trimmed);
                }
            }
        }
        for (WidgetSpec spec : SPECS) {
            if (!result.contains(spec.id)) {
                result.add(spec.id);
            }
        }
        // Include any enabled third-party AppWidget IDs (appwidget:<id>)
        for (String enabledId : getEnabledWidgetIds(context)) {
            if (AppWidgetHostManager.isExternalWidgetId(enabledId) && !result.contains(enabledId)) {
                result.add(enabledId);
            }
        }
        return result;
    }

    private static Map<String, Integer> loadIntMap(@NonNull Context context, @NonNull String key) {
        Map<String, Integer> map = new HashMap<>();
        String raw = context.getSharedPreferences(LauncherPreferences.getInstance(context).getPrefsName(), Context.MODE_PRIVATE)
                .getString(key, "");
        if (raw != null && !raw.isEmpty()) {
            for (String pair : raw.split(",")) {
                String[] parts = pair.split(":");
                if (parts.length == 2) {
                    try {
                        map.put(parts[0].trim(), Integer.parseInt(parts[1].trim()));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return map;
    }

    private static void saveIntMap(@NonNull Context context, @NonNull String key, @NonNull Map<String, Integer> map) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : map.entrySet()) {
            parts.add(entry.getKey() + ":" + entry.getValue());
        }
        context.getSharedPreferences(LauncherPreferences.getInstance(context).getPrefsName(), Context.MODE_PRIVATE)
                .edit()
                .putString(key, TextUtils.join(",", parts))
                .apply();
    }

    @NonNull
    public static List<String> getEnabledWidgetsForPage(@NonNull Context context, int pageIndex) {
        Set<String> enabled = getEnabledWidgetIds(context);
        List<String> result = new ArrayList<>();
        for (WidgetSpec spec : SPECS) {
            if (enabled.contains(spec.id) && getWidgetPage(context, spec.id) == pageIndex) {
                result.add(spec.id);
            }
        }
        return result;
    }

    /**
     * Returns enabled widgets placed inside ViewPager2 pages (excludes At a Glance header).
     */
    @NonNull
    public static List<String> getCanvasWidgetsForPage(@NonNull Context context, int pageIndex) {
        Set<String> enabled = getEnabledWidgetIds(context);
        List<String> result = new ArrayList<>();
        for (String id : getWidgetOrder(context)) {
            if (WIDGET_AT_A_GLANCE.equals(id)) {
                continue;
            }
            if (enabled.contains(id) && getWidgetPage(context, id) == pageIndex) {
                result.add(id);
            }
        }
        return result;
    }

    /**
     * Pure JVM-testable vertical row cost for a built-in widget inside a home grid.
     * At a Glance lives in the fixed top header, so its canvas row cost is {@code 0}.
     */
    public static int getWidgetRowCost(@Nullable String widgetId) {
        if (widgetId == null) {
            return 1;
        }
        if (AppWidgetHostManager.isExternalWidgetId(widgetId)) {
            return 2;
        }
        switch (widgetId) {
            case WIDGET_AT_A_GLANCE:
                return 0;
            case WIDGET_M3_CLOCK:
            case WIDGET_SESSION_SHIFT:
            case WIDGET_TODO_LIST:
            case WIDGET_STACK:
                return 2;
            case WIDGET_DEVICE_HEALTH:
                return 1;
            default:
                return 1;
        }
    }

    /**
     * Pure JVM-testable maximum number of app tiles allowed on a single page.
     * Guarantees at least one full row of apps can fit even if widgets fill the grid.
     */
    public static int getPageAppCapacity(int rows, int cols, int widgetRows) {
        int safeCols = Math.max(1, cols);
        int availableRows = Math.max(1, rows - Math.max(0, widgetRows));
        return availableRows * safeCols;
    }

    /**
     * Total vertical row cost consumed by enabled canvas widgets on the given page.
     */
    public static int getCanvasWidgetRowCostForPage(@NonNull Context context, int pageIndex) {
        int total = 0;
        for (String id : getCanvasWidgetsForPage(context, pageIndex)) {
            total += getWidgetRowSpan(context, id);
        }
        return total;
    }

    public static int getHighestAssignedCanvasWidgetPage(@NonNull Context context) {
        Set<String> enabled = getEnabledWidgetIds(context);
        int maxPage = 0;
        for (String id : enabled) {
            if (WIDGET_AT_A_GLANCE.equals(id)) {
                continue;
            }
            int p = getWidgetPage(context, id);
            if (p > maxPage) {
                maxPage = p;
            }
        }
        return maxPage;
    }

    public static int getHighestAssignedWidgetPage(@NonNull Context context) {
        Set<String> enabled = getEnabledWidgetIds(context);
        int maxPage = 0;
        for (String id : enabled) {
            int p = getWidgetPage(context, id);
            if (p > maxPage) {
                maxPage = p;
            }
        }
        return maxPage;
    }

    @NonNull
    public static String getClockStyle(@NonNull Context context) {
        return LauncherPreferences.getInstance(context).getClockStyle();
    }

    public static void setClockStyle(@NonNull Context context, @NonNull String style) {
        LauncherPreferences.getInstance(context).setClockStyle(style);
    }

    @NonNull
    public static String getAtAGlanceVariant(@NonNull Context context) {
        String raw = LauncherPreferences.getInstance(context).getRawPrefs()
                .getString(KEY_AT_A_GLANCE_VARIANT, "expressive");
        return raw != null ? raw : "expressive";
    }

    public static void setAtAGlanceVariant(@NonNull Context context, @NonNull String variant) {
        LauncherPreferences.getInstance(context).getRawPrefs()
                .edit()
                .putString(KEY_AT_A_GLANCE_VARIANT, variant)
                .apply();
    }

    private static Map<String, Integer> loadPageMap(@NonNull Context context) {
        String raw = LauncherPreferences.getInstance(context).getRawPrefs()
                .getString(KEY_WIDGET_PAGES, "");
        Map<String, Integer> map = new HashMap<>();
        if (TextUtils.isEmpty(raw)) {
            return map;
        }
        for (String entry : raw.split(",")) {
            int eq = entry.indexOf('=');
            if (eq <= 0 || eq >= entry.length() - 1) continue;
            try {
                map.put(entry.substring(0, eq).trim(), Integer.parseInt(entry.substring(eq + 1).trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        return map;
    }

    private static void savePageMap(@NonNull Context context, @NonNull Map<String, Integer> map) {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        LauncherPreferences.getInstance(context).getRawPrefs()
                .edit()
                .putString(KEY_WIDGET_PAGES, sb.toString())
                .apply();
    }
}

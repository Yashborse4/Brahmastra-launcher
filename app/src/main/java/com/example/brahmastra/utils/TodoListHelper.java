package com.example.brahmastra.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Pure-Java helper for storing and manipulating To-Do List widget items.
 * Encodes one task per line as {@code id\t(0|1)\ttext}.
 */
public final class TodoListHelper {

    public static final class TodoItem {
        @NonNull public final String id;
        @NonNull public final String text;
        public final boolean done;

        public TodoItem(@NonNull String id, @NonNull String text, boolean done) {
            this.id = id;
            this.text = text;
            this.done = done;
        }
    }

    private static final String LINE_SEP = "\n";
    private static final String FIELD_SEP = "\t";

    private TodoListHelper() {
    }

    @NonNull
    public static List<TodoItem> parse(@Nullable String raw) {
        List<TodoItem> items = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) {
            return items;
        }
        for (String line : raw.split(LINE_SEP)) {
            if (line == null || line.isEmpty()) {
                continue;
            }
            int firstTab = line.indexOf(FIELD_SEP);
            int secondTab = firstTab >= 0 ? line.indexOf(FIELD_SEP, firstTab + 1) : -1;
            if (firstTab <= 0 || secondTab <= firstTab) {
                continue;
            }
            String id = line.substring(0, firstTab).trim();
            boolean done = "1".equals(line.substring(firstTab + 1, secondTab).trim());
            String text = sanitizeText(line.substring(secondTab + 1));
            if (!id.isEmpty() && !text.isEmpty()) {
                items.add(new TodoItem(id, text, done));
            }
        }
        return items;
    }

    @NonNull
    public static String serialize(@NonNull List<TodoItem> items) {
        StringBuilder sb = new StringBuilder();
        for (TodoItem item : items) {
            String text = sanitizeText(item.text);
            if (text.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(LINE_SEP);
            }
            sb.append(item.id)
                    .append(FIELD_SEP)
                    .append(item.done ? "1" : "0")
                    .append(FIELD_SEP)
                    .append(text);
        }
        return sb.toString();
    }

    @NonNull
    public static List<TodoItem> addItem(@NonNull List<TodoItem> items, @Nullable String text) {
        List<TodoItem> out = new ArrayList<>(items);
        String clean = sanitizeText(text);
        if (clean.isEmpty()) {
            return out;
        }
        out.add(0, new TodoItem(UUID.randomUUID().toString(), clean, false));
        return out;
    }

    @NonNull
    public static List<TodoItem> toggleItem(@NonNull List<TodoItem> items, @NonNull String id) {
        List<TodoItem> out = new ArrayList<>(items.size());
        for (TodoItem item : items) {
            if (item.id.equals(id)) {
                out.add(new TodoItem(item.id, item.text, !item.done));
            } else {
                out.add(item);
            }
        }
        return out;
    }

    @NonNull
    public static List<TodoItem> updateItemText(
            @NonNull List<TodoItem> items, @NonNull String id, @Nullable String newText) {
        String clean = sanitizeText(newText);
        if (clean.isEmpty()) {
            return new ArrayList<>(items);
        }
        List<TodoItem> out = new ArrayList<>(items.size());
        for (TodoItem item : items) {
            if (item.id.equals(id)) {
                out.add(new TodoItem(item.id, clean, item.done));
            } else {
                out.add(item);
            }
        }
        return out;
    }

    @NonNull
    public static List<TodoItem> deleteItem(@NonNull List<TodoItem> items, @NonNull String id) {
        List<TodoItem> out = new ArrayList<>(items.size());
        for (TodoItem item : items) {
            if (!item.id.equals(id)) {
                out.add(item);
            }
        }
        return out;
    }

    @NonNull
    public static List<TodoItem> clearCompleted(@NonNull List<TodoItem> items) {
        List<TodoItem> out = new ArrayList<>(items.size());
        for (TodoItem item : items) {
            if (!item.done) {
                out.add(item);
            }
        }
        return out;
    }

    public static int countRemaining(@NonNull List<TodoItem> items) {
        int count = 0;
        for (TodoItem item : items) {
            if (!item.done) {
                count++;
            }
        }
        return count;
    }

    public static int countCompleted(@NonNull List<TodoItem> items) {
        return items.size() - countRemaining(items);
    }

    public static int getMaxVisibleItemsForRowSpan(int rowSpan) {
        if (rowSpan <= 1) return 2;
        if (rowSpan == 2) return 4;
        if (rowSpan == 3) return 7;
        return 12;
    }

    @NonNull
    public static String getSizeBadgeLabel(int rowSpan) {
        if (rowSpan <= 1) return "S";
        if (rowSpan == 2) return "M";
        if (rowSpan == 3) return "L";
        return "XL";
    }

    public static int getMinHeightDpForRowSpan(int rowSpan) {
        if (rowSpan <= 1) return 136;
        if (rowSpan == 2) return 212;
        if (rowSpan == 3) return 296;
        return 396;
    }

    @NonNull
    private static String sanitizeText(@Nullable String text) {
        if (text == null) {
            return "";
        }
        return text.replace(LINE_SEP, " ").replace(FIELD_SEP, " ").trim();
    }
}

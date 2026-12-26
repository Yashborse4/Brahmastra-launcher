package com.example.brahmastra.utils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure JVM-testable helper for managing per-page home screen app layouts.
 * Zero Android dependencies so unit tests run directly on the JVM.
 */
public final class HomePagesLayoutHelper {

    public static final int DEFAULT_MAX_PAGES = 8;
    private static final String PAGE_SEP = "\n";
    private static final String PKG_SEP = ",";

    private HomePagesLayoutHelper() {
    }

    /**
     * Encodes pages into a compact newline/comma-delimited string.
     */
    public static String encode(List<List<String>> pages) {
        if (pages == null || pages.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < pages.size(); i++) {
            if (i > 0) {
                sb.append(PAGE_SEP);
            }
            List<String> page = pages.get(i);
            if (page == null) {
                continue;
            }
            boolean firstPkg = true;
            for (String pkg : page) {
                if (pkg == null) {
                    continue;
                }
                String trimmed = pkg.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                if (!firstPkg) {
                    sb.append(PKG_SEP);
                }
                firstPkg = false;
                sb.append(trimmed);
            }
        }
        return sb.toString();
    }

    /**
     * Decodes a persisted layout string into mutable per-page lists.
     * Always returns at least 1 page (page 0), deduplicating packages across slides.
     */
    public static List<List<String>> decode(String raw) {
        List<List<String>> pages = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            pages.add(new ArrayList<>());
            return pages;
        }
        Set<String> seen = new HashSet<>();
        String[] pageTokens = raw.split(PAGE_SEP, -1);
        for (String pageToken : pageTokens) {
            List<String> page = new ArrayList<>();
            if (pageToken != null && !pageToken.isEmpty()) {
                for (String pkgToken : pageToken.split(PKG_SEP)) {
                    String trimmed = pkgToken != null ? pkgToken.trim() : "";
                    if (!trimmed.isEmpty() && seen.add(trimmed)) {
                        page.add(trimmed);
                    }
                }
            }
            pages.add(page);
        }
        if (pages.isEmpty()) {
            pages.add(new ArrayList<>());
        }
        return pages;
    }

    /**
     * Deep-copies a page layout list.
     */
    public static List<List<String>> copy(List<List<String>> pages) {
        List<List<String>> copy = new ArrayList<>();
        if (pages != null) {
            for (List<String> page : pages) {
                copy.add(page != null ? new ArrayList<>(page) : new ArrayList<>());
            }
        }
        if (copy.isEmpty()) {
            copy.add(new ArrayList<>());
        }
        return copy;
    }

    /**
     * Removes any empty page that has no apps AND is not in {@code pagesWithWidgets},
     * always guaranteeing at least 1 slide (page 0) exists.
     */
    public static List<List<String>> pruneEmptyPages(
            List<List<String>> pages,
            Set<Integer> pagesWithWidgets) {
        List<List<String>> result = new ArrayList<>();
        if (pages != null) {
            for (int i = 0; i < pages.size(); i++) {
                List<String> page = pages.get(i);
                boolean hasApps = page != null && !page.isEmpty();
                boolean hasWidgets = pagesWithWidgets != null && pagesWithWidgets.contains(i);
                if (hasApps || hasWidgets) {
                    result.add(page != null ? new ArrayList<>(page) : new ArrayList<>());
                }
            }
        }
        if (result.isEmpty()) {
            result.add(new ArrayList<>());
        }
        return result;
    }

    /**
     * Moves or adds {@code pkg} onto {@code targetPage}, removing any existing occurrences
     * across all slides so duplicates can never exist, then prunes unused empty slides.
     */
    public static List<List<String>> moveAppToPage(
            List<List<String>> pages,
            String pkg,
            int targetPage,
            int maxPages,
            Set<Integer> pagesWithWidgets) {
        List<List<String>> updated = copy(pages);
        if (pkg == null || pkg.trim().isEmpty()) {
            return pruneEmptyPages(updated, pagesWithWidgets);
        }
        String trimmed = pkg.trim();
        int effectiveMax = Math.max(1, maxPages);
        int clampedTarget = Math.max(0, Math.min(effectiveMax - 1, targetPage));

        for (List<String> page : updated) {
            page.removeIf(p -> p == null || p.trim().equals(trimmed));
        }

        while (updated.size() <= clampedTarget) {
            updated.add(new ArrayList<>());
        }
        updated.get(clampedTarget).add(trimmed);

        return pruneEmptyPages(updated, pagesWithWidgets);
    }

    /**
     * Removes {@code pkg} from all slides and immediately prunes empty slides
     * (always keeping at least page 0).
     */
    public static List<List<String>> removeApp(
            List<List<String>> pages,
            String pkg,
            Set<Integer> pagesWithWidgets) {
        List<List<String>> updated = copy(pages);
        if (pkg != null && !pkg.trim().isEmpty()) {
            String trimmed = pkg.trim();
            for (List<String> page : updated) {
                page.removeIf(p -> p == null || p.trim().equals(trimmed));
            }
        }
        return pruneEmptyPages(updated, pagesWithWidgets);
    }

    /**
     * Result of an overflow-aware insert or rebalance operation.
     */
    public static final class CascadeResult {
        public final List<List<String>> pages;
        public final boolean overflowedToNextSlide;
        public final int firstOverflowTargetPage;
        public final boolean overflowDropped;

        public CascadeResult(
                List<List<String>> pages,
                boolean overflowedToNextSlide,
                int firstOverflowTargetPage,
                boolean overflowDropped) {
            this.pages = pages;
            this.overflowedToNextSlide = overflowedToNextSlide;
            this.firstOverflowTargetPage = firstOverflowTargetPage;
            this.overflowDropped = overflowDropped;
        }
    }

    /**
     * Returns capacity for {@code pageIndex}, falling back to the last entry or {@code fallbackCapacity}.
     */
    public static int getCapacityForPage(int[] pageCapacities, int pageIndex, int fallbackCapacity) {
        int fallback = Math.max(1, fallbackCapacity);
        if (pageCapacities == null || pageCapacities.length == 0) {
            return fallback;
        }
        if (pageIndex >= 0 && pageIndex < pageCapacities.length) {
            return Math.max(1, pageCapacities[pageIndex]);
        }
        return Math.max(1, pageCapacities[pageCapacities.length - 1]);
    }

    /**
     * Inserts or moves {@code pkg} onto {@code targetPage}, deduplicating across all slides,
     * and cascades any excess tail items forward onto subsequent slides.
     * If all slides up to {@code maxPages} are completely full, rejects the addition and returns
     * the original snapshot with {@code overflowDropped = true} so no app is silently lost.
     */
    public static CascadeResult insertAndCascadeOverflow(
            List<List<String>> pages,
            String pkg,
            int targetPage,
            int maxPages,
            int[] pageCapacities,
            Set<Integer> pagesWithWidgets) {
        List<List<String>> original = copy(pages);
        if (pkg == null || pkg.trim().isEmpty()) {
            return new CascadeResult(pruneEmptyPages(original, pagesWithWidgets), false, -1, false);
        }
        String trimmed = pkg.trim();
        int effectiveMax = Math.max(1, maxPages);
        int clampedTarget = Math.max(0, Math.min(effectiveMax - 1, targetPage));

        List<List<String>> updated = copy(pages);
        for (List<String> page : updated) {
            page.removeIf(p -> p == null || p.trim().equals(trimmed));
        }
        while (updated.size() <= clampedTarget) {
            updated.add(new ArrayList<>());
        }
        updated.get(clampedTarget).add(trimmed);

        boolean overflowed = false;
        int firstTarget = -1;
        for (int i = clampedTarget; i < effectiveMax && i < updated.size(); i++) {
            int cap = getCapacityForPage(pageCapacities, i, 25);
            while (updated.get(i).size() > cap) {
                if (i + 1 >= effectiveMax) {
                    return new CascadeResult(pruneEmptyPages(original, pagesWithWidgets), false, -1, true);
                }
                String evicted = updated.get(i).remove(updated.get(i).size() - 1);
                while (updated.size() <= i + 1) {
                    updated.add(new ArrayList<>());
                }
                updated.get(i + 1).add(0, evicted);
                overflowed = true;
                if (firstTarget == -1) {
                    firstTarget = i + 1;
                }
            }
        }

        return new CascadeResult(pruneEmptyPages(updated, pagesWithWidgets), overflowed, firstTarget, false);
    }

    /**
     * Rebalances all slides against current {@code pageCapacities}, pushing excess tail items
     * forward to the front of the next slide without ever silently deleting user apps.
     */
    public static CascadeResult rebalancePages(
            List<List<String>> pages,
            int maxPages,
            int[] pageCapacities,
            Set<Integer> pagesWithWidgets) {
        int effectiveMax = Math.max(1, maxPages);
        List<List<String>> updated = copy(pages);
        boolean overflowed = false;
        int firstTarget = -1;
        boolean overflowDropped = false;

        for (int i = 0; i < updated.size(); i++) {
            int cap = getCapacityForPage(pageCapacities, i, 25);
            if (updated.get(i).size() <= cap) {
                continue;
            }
            if (i + 1 >= effectiveMax) {
                overflowDropped = true;
                break;
            }
            while (updated.get(i).size() > cap) {
                String evicted = updated.get(i).remove(updated.get(i).size() - 1);
                while (updated.size() <= i + 1) {
                    updated.add(new ArrayList<>());
                }
                updated.get(i + 1).add(0, evicted);
                overflowed = true;
                if (firstTarget == -1) {
                    firstTarget = i + 1;
                }
            }
        }

        return new CascadeResult(pruneEmptyPages(updated, pagesWithWidgets), overflowed, firstTarget, overflowDropped);
    }

    /**
     * Flattens per-page lists into a single deduplicated ordered list for backward compatibility.
     */
    public static List<String> flatten(List<List<String>> pages) {
        Set<String> ordered = new LinkedHashSet<>();
        if (pages != null) {
            for (List<String> page : pages) {
                if (page == null) {
                    continue;
                }
                for (String pkg : page) {
                    if (pkg != null && !pkg.trim().isEmpty()) {
                        ordered.add(pkg.trim());
                    }
                }
            }
        }
        return new ArrayList<>(ordered);
    }
}

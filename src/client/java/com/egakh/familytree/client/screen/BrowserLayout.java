package com.egakh.familytree.client.screen;

import com.egakh.familytree.client.screen.HeaderFlow.Item;

import java.util.ArrayList;
import java.util.List;

/**
 * Lays out the browser header. Settings, Getting started, and Refresh sit in the title row when they fit beside the
 * title. Search and filters come next, then the tabs and species trees on rows of their own. When search, Find
 * existing pets, the filters, Sort, and Showing can't share one row, the status buttons become one button that cycles.
 * When the header leaves fewer than three list rows, the species row first shares a row with the tabs, then the status
 * buttons become one button, then the less used buttons fold into a More button, followed by Sort and Showing, then Find existing pets,
 * and last the tabs become one button that cycles through them.
 */
final class BrowserLayout {
    static final int TOP = 30, MARGIN = 16, BOTTOM_MARGIN = 16, ARROW = 20, SEARCH_MIN = 120, TITLE_Y = 8, TITLE_GAP = 12;
    static final int MIN_LIST = 2 * 42 + 8;
    static final int COMFORTABLE_LIST = 3 * 42 + 8;
    private static final int STAGES = 7;

    record Widths(int title, int planner, int discover, int[] filters, int statusCycle, int sort, int scope, int settings,
                  int help, int refresh, int more, int[] tabs, int tabCycle, int speciesLabel, int[] species) {}

    /**
     * Where each control goes. {@code titleSlots} holds the buttons placed in the title row; {@code inMore} lists the
     * controls the More screen holds instead of the header.
     */
    record Plan(HeaderFlow.Result flow, List<HeaderFlow.Slot> titleSlots, boolean statusCycle, List<String> inMore,
                boolean tabCycle, int listTop) {
        HeaderFlow.Slot slot(String key) {
            HeaderFlow.Slot slot = flow.find(key);
            if (slot != null) return slot;
            for (HeaderFlow.Slot title : titleSlots) if (title.key().equals(key)) return title;
            return null;
        }

        boolean collapsed() { return !inMore.isEmpty(); }

        boolean moves(String key) { return inMore.contains(key); }
    }

    private BrowserLayout() {}

    /** Cycling through the tabs costs the most, so it is used only to keep two rows, never to gain a third. */
    static Plan plan(Widths widths, int width, int height) {
        Plan fallback = null, last = null;
        for (int stage = 0; stage < STAGES; stage++) {
            last = attempt(widths, width, stage);
            int list = height - BOTTOM_MARGIN - last.listTop();
            if (list >= COMFORTABLE_LIST && !last.tabCycle()) return last;
            if (fallback == null && list >= MIN_LIST) fallback = last;
        }
        return fallback != null ? fallback : last;
    }

    private static Plan attempt(Widths widths, int width, int stage) {
        int left = MARGIN, right = width - MARGIN;
        boolean statusCycle = stage >= 2 || compact(widths, right - left);
        List<HeaderFlow.Slot> titleSlots = titleRow(widths, width);
        List<String> inMore = new ArrayList<>();
        if (stage >= 3 && titleSlots.isEmpty()) inMore.addAll(List.of("settings", "help", "refresh"));
        if (stage >= 4) {
            if (widths.sort() > 0) inMore.add("sort");
            if (widths.scope() > 0) inMore.add("scope");
        }
        if (stage >= 5) inMore.add("discover");
        boolean tabCycle = stage >= 6 && widths.tabs().length > 1;

        List<Item> items = new ArrayList<>();
        int group = 0;
        items.add(Item.flex("search", Math.max(SEARCH_MIN, (right - left) * 2 / 5), group, false));
        if (!inMore.contains("discover")) items.add(Item.fixed("discover", widths.discover(), group));
        group++;
        if (statusCycle) items.add(Item.fixed("status", widths.statusCycle(), group));
        else for (int i = 0; i < widths.filters().length; i++) items.add(Item.fixed("filter" + i, widths.filters()[i], group));
        if (widths.sort() > 0 && !inMore.contains("sort")) items.add(Item.fixed("sort", widths.sort(), ++group));
        if (widths.scope() > 0 && !inMore.contains("scope")) items.add(Item.fixed("scope", widths.scope(), ++group));
        if (!inMore.isEmpty()) {
            items.add(Item.fixed("more", widths.more(), ++group));
        } else if (titleSlots.isEmpty()) {
            group++;
            items.add(Item.right("settings", widths.settings(), group));
            items.add(Item.right("help", widths.help(), group));
            items.add(Item.right("refresh", widths.refresh(), group));
        }
        group++;
        if (tabCycle) items.add(Item.row("tabs", widths.tabCycle(), group));
        else for (int i = 0; i < widths.tabs().length; i++)
            items.add(i == 0 ? Item.row("tab0", widths.tabs()[0], group) : Item.fixed("tab" + i, widths.tabs()[i], group));
        if (widths.species().length > 0) {
            group++;
            items.add(stage == 0 ? Item.row("speciesLabel", widths.speciesLabel(), group)
                    : Item.fixed("speciesLabel", widths.speciesLabel(), group));
            items.add(Item.flex("species", stripMinimum(widths.species()), group, false));
        }
        HeaderFlow.Result flow = HeaderFlow.place(items, left, right, TOP);
        return new Plan(flow, titleSlots, statusCycle, List.copyOf(inMore), tabCycle, flow.bottom(TOP));
    }

    static boolean compact(Widths widths, int room) {
        int used = Math.max(SEARCH_MIN, room * 2 / 5) + HeaderFlow.GAP + widths.discover();
        for (int i = 0; i < widths.filters().length; i++) used += widths.filters()[i] + (i == 0 ? HeaderFlow.GROUP_GAP : HeaderFlow.GAP);
        if (widths.sort() > 0) used += HeaderFlow.GROUP_GAP + widths.sort();
        if (widths.scope() > 0) used += HeaderFlow.GROUP_GAP + widths.scope();
        return used > room;
    }

    /** Settings, Getting started, and Refresh left of the centered title, or nothing when they would touch it. */
    private static List<HeaderFlow.Slot> titleRow(Widths widths, int width) {
        int used = widths.settings() + widths.help() + widths.refresh() + 2 * HeaderFlow.GAP;
        int titleLeft = (width - widths.title()) / 2, titleRight = (width + widths.title()) / 2;
        if (MARGIN + used + TITLE_GAP > titleLeft || titleRight + TITLE_GAP > width - MARGIN - widths.planner()) return List.of();
        int x = MARGIN;
        List<HeaderFlow.Slot> slots = new ArrayList<>();
        slots.add(new HeaderFlow.Slot("settings", x, TITLE_Y, widths.settings()));
        x += widths.settings() + HeaderFlow.GAP;
        slots.add(new HeaderFlow.Slot("help", x, TITLE_Y, widths.help()));
        x += widths.help() + HeaderFlow.GAP;
        slots.add(new HeaderFlow.Slot("refresh", x, TITLE_Y, widths.refresh()));
        return slots;
    }

    static int stripWidth(int[] species) {
        int total = -HeaderFlow.GAP;
        for (int width : species) total += width + HeaderFlow.GAP;
        return total;
    }

    /** Room for both arrows and the widest species button, so every page shows at least one species. */
    static int stripMinimum(int[] species) {
        int widest = 0;
        for (int width : species) widest = Math.max(widest, width);
        return Math.min(stripWidth(species), 2 * (ARROW + HeaderFlow.GAP) + widest);
    }

    /** The species shown from {@code offset} in a strip of this width, as {@code [first, end)}; arrows are needed when not all fit. */
    static int[] visibleSpecies(int[] species, int offset, int width) {
        if (stripWidth(species) <= width) return new int[]{0, species.length};
        int room = width - 2 * (ARROW + HeaderFlow.GAP);
        int first = Math.max(0, Math.min(offset, species.length - 1));
        int used = -HeaderFlow.GAP, end = first;
        while (end < species.length && used + HeaderFlow.GAP + species[end] <= room) used += HeaderFlow.GAP + species[end++];
        if (end == first) end = first + 1;
        return new int[]{first, end};
    }

    /** The offset of the page before {@code offset}, filling the strip backwards. */
    static int previousPage(int[] species, int offset, int width) {
        int room = width - 2 * (ARROW + HeaderFlow.GAP);
        int used = -HeaderFlow.GAP, first = Math.min(offset, species.length);
        while (first > 0 && used + HeaderFlow.GAP + species[first - 1] <= room) used += HeaderFlow.GAP + species[--first];
        return first == offset ? Math.max(0, offset - 1) : first;
    }
}

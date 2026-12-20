package com.egakh.familytree.client.screen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Places the tree screen's tools. Tools that all fit beside the title share its row. Otherwise wide windows get rows
 * under the title, with some tools at the right of the title row. When those rows would take more than a quarter of the
 * window, as at GUI scale 4, the title row keeps the tools that fit by rank and a More button opens a drawer with the
 * rest, so the tree gets the whole width and almost all the height.
 */
final class TreeToolbar {
    static final int HEADER = 8;
    static final int TOP = 30;
    static final int ROW_HEIGHT = 18;
    static final int GAP = 4;
    static final int MARGIN = 8;
    static final int FOOTER = 32;
    static final int DRAWER_PADDING = 4;

    record Slot(int x, int y, int width, boolean inDrawer) {}

    record Box(int left, int top, int right, int bottom) {
        boolean contains(double x, double y) { return x >= left && x < right && y >= top && y < bottom; }
    }

    /** {@code more} and {@code drawer} are null when every tool fits without the drawer. */
    record Layout(List<Slot> slots, Slot more, Box drawer, int canvasTop, int canvasBottom) {
        boolean compact() { return more != null; }

        /** Where the title text has to end so it doesn't run under a tool in the title row. */
        int titleRight(int screenWidth) {
            int right = screenWidth - MARGIN;
            if (more != null) right = Math.min(right, more.x());
            for (Slot slot : slots) if (slot.y() == HEADER && !slot.inDrawer()) right = Math.min(right, slot.x());
            return right - MARGIN;
        }
    }

    private TreeToolbar() {}

    /**
     * {@code widths} are in display order. Tools marked {@code titleRow} sit at the right of the title row in a wide
     * window. In a short one, {@code rank} picks the tools that stay in the title row, lowest first, as far right as
     * {@code headerLeft} allows; the others go to the drawer.
     */
    static Layout arrange(int[] widths, int[] rank, boolean[] titleRow, int moreWidth, int headerLeft,
                          int screenWidth, int screenHeight) {
        int available = Math.max(1, screenWidth - MARGIN * 2);
        int canvasBottom = screenHeight - FOOTER;
        Slot[] slots = new Slot[widths.length];

        int total = 0;
        for (int width : widths) total += width + GAP;
        if (total - GAP <= screenWidth - MARGIN - Math.max(MARGIN, headerLeft)) {
            int right = screenWidth - MARGIN;
            for (int i = widths.length - 1; i >= 0; i--) {
                right -= widths[i];
                slots[i] = new Slot(right, HEADER, widths[i], false);
                right -= GAP;
            }
            return new Layout(List.of(slots), null, null, HEADER + ROW_HEIGHT + GAP, canvasBottom);
        }

        int count = 0;
        for (boolean top : titleRow) if (!top) count++;
        int[] rowWidths = new int[count];
        for (int i = 0, j = 0; i < widths.length; i++) if (!titleRow[i]) rowWidths[j++] = widths[i];
        List<Slot> rows = flow(rowWidths, MARGIN, available);
        int rowsBottom = bottom(rows);
        if (rowsBottom + 6 <= screenHeight / 4 || rowsBottom <= TOP + ROW_HEIGHT) {
            int right = screenWidth - MARGIN;
            for (int i = widths.length - 1; i >= 0; i--) {
                if (!titleRow[i]) continue;
                right -= widths[i];
                slots[i] = new Slot(right, HEADER, widths[i], false);
                right -= GAP;
            }
            for (int i = 0, j = 0; i < widths.length; i++) if (!titleRow[i]) slots[i] = rows.get(j++);
            return new Layout(List.of(slots), null, null, rowsBottom + 6, canvasBottom);
        }

        boolean[] kept = new boolean[widths.length];
        Integer[] byRank = new Integer[widths.length];
        for (int i = 0; i < widths.length; i++) byRank[i] = i;
        Arrays.sort(byRank, (a, b) -> Integer.compare(rank[a], rank[b]));
        Slot more = new Slot(screenWidth - MARGIN - moreWidth, HEADER, moreWidth, false);
        int room = more.x() - GAP - Math.max(MARGIN, headerLeft), used = 0;
        for (int index : byRank) {
            int next = used + (used > 0 ? GAP : 0) + widths[index];
            if (next > room) break;
            kept[index] = true;
            used = next;
        }

        int x = more.x() - GAP, widest = 0, inDrawer = 0;
        for (int i = widths.length - 1; i >= 0; i--) {
            if (!kept[i]) continue;
            x -= widths[i];
            slots[i] = new Slot(x, HEADER, widths[i], false);
            x -= GAP;
        }
        for (int i = 0; i < widths.length; i++) {
            if (kept[i]) continue;
            widest = Math.max(widest, Math.min(widths[i], available - DRAWER_PADDING * 2));
            inDrawer++;
        }
        int drawerTop = HEADER + ROW_HEIGHT + GAP;
        int columns = inDrawer > 2 && fits(2, widest, available) ? 2 : 1;
        // A column more than fits narrows every cell, so a wide control such as the page arrows never pushes the
        // drawer past the footer.
        while (columns < inDrawer && drawerTop + DRAWER_PADDING * 2 + gridHeight(inDrawer, columns) > canvasBottom) {
            columns++;
            if (!fits(columns, widest, available))
                widest = Math.max(1, (available - DRAWER_PADDING * 2 - (columns - 1) * GAP) / columns);
        }
        int gridWidth = columns * (widest + GAP) - GAP;
        int drawerRight = screenWidth - MARGIN, drawerLeft = drawerRight - gridWidth - DRAWER_PADDING * 2;
        for (int i = 0, cell = 0; i < widths.length; i++) {
            if (kept[i]) continue;
            int column = cell % columns, row = cell / columns;
            slots[i] = new Slot(drawerLeft + DRAWER_PADDING + column * (widest + GAP),
                    drawerTop + DRAWER_PADDING + row * (ROW_HEIGHT + GAP), widest, true);
            cell++;
        }
        Box drawer = new Box(drawerLeft, drawerTop, drawerRight,
                drawerTop + DRAWER_PADDING * 2 + Math.max(0, gridHeight(inDrawer, columns)));
        return new Layout(List.of(slots), inDrawer == 0 ? null : more, inDrawer == 0 ? null : drawer,
                HEADER + ROW_HEIGHT + GAP, canvasBottom);
    }

    private static boolean fits(int columns, int widest, int available) {
        return columns * (widest + GAP) - GAP + DRAWER_PADDING * 2 <= available;
    }

    private static int gridHeight(int count, int columns) {
        int rows = (count + columns - 1) / columns;
        return rows * (ROW_HEIGHT + GAP) - GAP;
    }

    private static int bottom(List<Slot> slots) {
        int bottom = TOP;
        for (Slot slot : slots) bottom = Math.max(bottom, slot.y() + ROW_HEIGHT);
        return bottom;
    }

    /** Greedy centered rows. Each slot keeps its index. */
    private static List<Slot> flow(int[] widths, int left, int available) {
        Slot[] slots = new Slot[widths.length];
        int y = TOP, start = 0;
        while (start < widths.length) {
            int end = start, used = 0;
            while (end < widths.length) {
                int next = used + (end > start ? GAP : 0) + Math.min(widths[end], available);
                if (end > start && next > available) break;
                used = next;
                end++;
            }
            int x = left + (available - used) / 2;
            for (int i = start; i < end; i++) {
                int width = Math.min(widths[i], available);
                slots[i] = new Slot(x, y, width, false);
                x += width + GAP;
            }
            y += ROW_HEIGHT + GAP;
            start = end;
        }
        return new ArrayList<>(List.of(slots));
    }
}

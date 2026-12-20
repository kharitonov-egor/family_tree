package com.egakh.familytree.client.screen;

/** Camera coordinates in GUI pixels. Cards, edges and hit testing use the same transform. */
final class TreeViewport {
    /** Fit stops here, where cards still show a name, and centers on one card instead of shrinking a large family to a line. */
    static final double MIN_FIT_ZOOM = 0.25;
    /** Scrolling out stops where cards are still distinct boxes. */
    static final double MIN_ZOOM = 0.1;
    static final int MIN_PADDING = 4;
    /**
     * The "+N" generation markers in FamilyTreeViewScreen.markers() reach 13 pixels above or below their card, and rounding
     * the card's position and height separately can add one more.
     */
    static final int MARKER_ROOM = 14;
    static final double MAX_ZOOM = 2.75;
    double panX;
    double panY;
    double zoom = 1.0;

    /**
     * Fits the tree inside the canvas, narrowing the margin to {@link #MIN_PADDING}, or {@link #MARKER_ROOM} on a side with
     * generation markers, before giving up. When it is still too large to fit at {@link #MIN_FIT_ZOOM}, centers on
     * {@code anchor}, or puts the first card of the top row in the top left corner without one, and returns false.
     */
    boolean fit(TreeLayout.Result tree, TreeLayout.Node anchor, int left, int right, int top, int bottom) {
        if (tree.nodes.isEmpty()) return true;
        int padding = Math.max(MIN_PADDING, Math.min(16, Math.min(right - left, bottom - top) / 12));
        double whole = wholeZoom(tree, left + padding, right - padding, top + padding, bottom - padding);
        int fitTop = top, fitBottom = bottom;
        if (whole < MIN_FIT_ZOOM) {
            int narrowTop = top + (tree.olderHidden.isEmpty() ? MIN_PADDING : MARKER_ROOM);
            int narrowBottom = bottom - (tree.youngerHidden.isEmpty() ? MIN_PADDING : MARKER_ROOM);
            double narrow = wholeZoom(tree, left + MIN_PADDING, right - MIN_PADDING, narrowTop, narrowBottom);
            if (narrow > whole) {
                whole = narrow;
                fitTop = narrowTop;
                fitBottom = narrowBottom;
            }
        }
        zoom = Math.min(1.25, Math.max(MIN_FIT_ZOOM, whole));
        if (whole >= MIN_FIT_ZOOM) {
            center((tree.minX + tree.maxX) / 2, (tree.minY + tree.maxY) / 2, left, right, fitTop, fitBottom);
            return true;
        }
        if (anchor != null) {
            center(anchor.x + TreeLayout.NODE_WIDTH / 2.0, anchor.y + tree.cardHeight / 2.0, left, right, top, bottom);
            return false;
        }
        TreeLayout.Node first = tree.nodes.get(0);
        for (TreeLayout.Node node : tree.nodes) {
            if (node.y < first.y || (node.y == first.y && node.x < first.x)) first = node;
        }
        panX = left + padding - first.x * zoom;
        panY = top + padding - first.y * zoom;
        return false;
    }

    private static double wholeZoom(TreeLayout.Result tree, int left, int right, int top, int bottom) {
        double availableWidth = Math.max(1, right - left);
        double availableHeight = Math.max(1, bottom - top);
        return Math.min(availableWidth / Math.max(1, tree.maxX - tree.minX),
                availableHeight / Math.max(1, tree.maxY - tree.minY));
    }

    void center(double worldX, double worldY, int left, int right, int top, int bottom) {
        panX = (left + right) / 2.0 - worldX * zoom;
        panY = (top + bottom) / 2.0 - worldY * zoom;
    }

    void zoomAt(double x, double y, double amount) {
        double previousZoom = zoom;
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom * Math.pow(1.1, amount)));
        double scale = zoom / previousZoom;
        panX = x - (x - panX) * scale;
        panY = y - (y - panY) * scale;
    }

    /** Moves the view so a card that moved in a new layout stays where it was on screen. */
    void follow(TreeLayout.Node before, TreeLayout.Node after) {
        panX += (before.x - after.x) * zoom;
        panY += (before.y - after.y) * zoom;
    }

    static int nodeWidth(double zoom) {
        return Math.max(1, (int) Math.round(TreeLayout.NODE_WIDTH * zoom));
    }

    static int nodeHeight(double zoom) {
        return Math.max(1, (int) Math.round(TreeLayout.NODE_HEIGHT * zoom));
    }
}

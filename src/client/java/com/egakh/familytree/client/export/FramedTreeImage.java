package com.egakh.familytree.client.export;

import com.egakh.familytree.client.screen.TreeLayout;
import com.egakh.familytree.frame.FrameGrid;
import com.egakh.familytree.frame.MapPalette;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * Draws an exported picture for a wall of maps. A map shows 128 pixels a block, so cards shrink to a portrait
 * over a name and one line of detail. The picture takes the fewest whole maps that hold the tree at that size,
 * then the tree grows to fill them.
 */
public final class FramedTreeImage {
    private static final double SCALE_X = 0.4, SCALE_Y = 0.5;
    private static final int CARD_WIDTH = (int) (TreeLayout.NODE_WIDTH * SCALE_X);
    private static final int CARD_HEIGHT = (int) (TreeLayout.NODE_HEIGHT * SCALE_Y);
    private static final int FRAME = 6, PADDING = 10, INSET = FRAME + PADDING, TITLE = 20, MARKER = 12, PORTRAIT = 28;
    private static final double MAX_ZOOM = 2;
    private static final Color BACKGROUND = new Color(0x101820), TITLE_COLOR = new Color(0xF3E9D8);
    private static final Color FRAME_DARK = new Color(0x4C3223), FRAME_LIGHT = new Color(0xBA8524);
    private static final Color LINE = new Color(0x758D96), GOLD = new Color(0xD8B671);
    private static final Color CARD_ALIVE = new Color(0x284351), CARD_DECEASED = new Color(0x282828);
    private static final Color BORDER_DECEASED = new Color(0x9F8F87);
    private static final Color DETAIL_ALIVE = new Color(0xCBD6D9), DETAIL_DECEASED = new Color(0xD8B6AC);
    private static final Color STAR = new Color(0xFFC94A);
    private static final BasicStroke SOLID_STROKE = new BasicStroke(1);
    private static final BasicStroke DASHED_STROKE = new BasicStroke(1, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[]{2, 2}, 0);

    /** The map colors of each tile, left to right and top row first. */
    public record Tiles(int columns, int rows, byte[][] tiles) {}

    private record Bounds(double left, double top, int width, int height, boolean markers) {}

    /** Where a layout position lands on the picture. Whole pixels keep card borders one pixel wide at any zoom. */
    private record Place(Bounds bounds, double zoom, int left, int top) {
        int x(double layout) {
            return left + (int) Math.round((layout - bounds.left()) * SCALE_X * zoom);
        }

        int y(double layout) {
            return top + (int) Math.round((layout - bounds.top()) * SCALE_Y * zoom);
        }
    }

    private FramedTreeImage() {}

    /** Columns and rows of maps the picture needs, which may be more than a wall of maps allows. */
    public static int[] size(TreeImageExporter.Picture picture) {
        return size(bounds(picture));
    }

    private static int[] size(Bounds bounds) {
        return new int[]{tiles(bounds.width() + 2 * INSET), tiles(bounds.height() + TITLE + 2 * INSET)};
    }

    public static boolean fits(TreeImageExporter.Picture picture) {
        int[] size = size(picture);
        return FrameGrid.valid(size[0], size[1]);
    }

    public static Tiles tiles(TreeImageExporter.Picture picture) {
        BufferedImage image = draw(picture);
        int columns = image.getWidth() / FrameGrid.TILE, rows = image.getHeight() / FrameGrid.TILE;
        byte[] colors = MapPalette.quantize(image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()));
        return new Tiles(columns, rows, FrameGrid.split(colors, columns, rows));
    }

    public static BufferedImage draw(TreeImageExporter.Picture picture) {
        Bounds bounds = bounds(picture);
        int[] size = size(bounds);
        if (!FrameGrid.valid(size[0], size[1])) throw new IllegalArgumentException("Tree is too large to frame");
        int width = size[0] * FrameGrid.TILE, height = size[1] * FrameGrid.TILE;
        int roomWidth = width - 2 * INSET, roomHeight = height - 2 * INSET - TITLE;
        double zoom = Math.min(MAX_ZOOM, Math.min(roomWidth / (double) bounds.width(), roomHeight / (double) bounds.height()));
        Place place = new Place(bounds, zoom, (int) Math.round((width - bounds.width() * zoom) / 2),
                INSET + TITLE + (int) Math.round((roomHeight - bounds.height() * zoom) / 2 + (bounds.markers() ? MARKER * zoom : 0)));
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(BACKGROUND);
            g.fillRect(0, 0, width, height);
            drawFrame(g, width, height);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
            g.setColor(TITLE_COLOR);
            String title = fit(g, picture.title(), roomWidth);
            g.drawString(title, (width - g.getFontMetrics().stringWidth(title)) / 2, INSET + 11);
            g.setColor(LINE);
            for (TreeImageExporter.Line line : picture.lines()) {
                double[] points = line.points();
                for (int i = 2; i + 1 < points.length; i += 2)
                    g.drawLine(place.x(points[i - 2]), place.y(points[i - 1]), place.x(points[i]), place.y(points[i + 1]));
            }
            for (TreeImageExporter.Card card : picture.cards()) drawCard(g, card, place.x(card.x()), place.y(card.y()), zoom);
            for (TreeImageExporter.Marker marker : picture.markers())
                drawMarker(g, marker, place.x(marker.x()), place.y(marker.y()), zoom);
        } finally {
            g.dispose();
        }
        return image;
    }

    private static Bounds bounds(TreeImageExporter.Picture picture) {
        if (picture.cards().isEmpty()) throw new IllegalArgumentException("No cards to frame");
        double left = Double.MAX_VALUE, top = Double.MAX_VALUE, right = -Double.MAX_VALUE, bottom = -Double.MAX_VALUE;
        for (TreeImageExporter.Card card : picture.cards()) {
            left = Math.min(left, card.x());
            top = Math.min(top, card.y());
            right = Math.max(right, card.x() + TreeLayout.NODE_WIDTH);
            bottom = Math.max(bottom, card.y() + TreeLayout.NODE_HEIGHT);
        }
        for (TreeImageExporter.Line line : picture.lines()) {
            double[] points = line.points();
            for (int i = 0; i + 1 < points.length; i += 2) {
                left = Math.min(left, points[i]);
                right = Math.max(right, points[i]);
                top = Math.min(top, points[i + 1]);
                bottom = Math.max(bottom, points[i + 1]);
            }
        }
        boolean markers = !picture.markers().isEmpty();
        return new Bounds(left, top, (int) Math.ceil((right - left) * SCALE_X),
                (int) Math.ceil((bottom - top) * SCALE_Y) + (markers ? 2 * MARKER : 0), markers);
    }

    private static int tiles(int pixels) {
        return (pixels + FrameGrid.TILE - 1) / FrameGrid.TILE;
    }

    private static int zoomed(double pixels, double zoom) {
        return (int) Math.round(pixels * zoom);
    }

    private static Font font(int style, int size, double zoom) {
        return new Font(Font.SANS_SERIF, style, size).deriveFont((float) (size * zoom));
    }

    private static void drawFrame(Graphics2D g, int width, int height) {
        g.setColor(FRAME_DARK);
        g.fillRect(0, 0, width, FRAME);
        g.fillRect(0, height - FRAME, width, FRAME);
        g.fillRect(0, 0, FRAME, height);
        g.fillRect(width - FRAME, 0, FRAME, height);
        g.setColor(FRAME_LIGHT);
        g.drawRect(2, 2, width - 5, height - 5);
        g.drawRect(3, 3, width - 7, height - 7);
    }

    private static void drawCard(Graphics2D g, TreeImageExporter.Card card, int x, int y, double zoom) {
        int width = zoomed(CARD_WIDTH, zoom), height = zoomed(CARD_HEIGHT, zoom);
        if (card.missingParent()) {
            int stub = x + width * 3 / 4;
            g.setColor(LINE);
            g.setStroke(DASHED_STROKE);
            g.drawLine(stub, y - zoomed(9, zoom), stub, y);
            g.setStroke(SOLID_STROKE);
        }
        g.setColor(card.deceased() ? CARD_DECEASED : CARD_ALIVE);
        g.fillRect(x, y, width, height);
        g.setColor(card.deceased() ? BORDER_DECEASED : GOLD);
        g.drawRect(x, y, width - 1, height - 1);
        boolean portrait = card.portrait() != null;
        if (portrait) {
            int side = zoomed(PORTRAIT, zoom);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, card.portrait().getWidth() > side
                    ? RenderingHints.VALUE_INTERPOLATION_BILINEAR : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(card.portrait(), x + (width - side) / 2, y + zoomed(3, zoom), side, side, null);
        }
        if (card.rare()) drawStar(g, x + width - zoomed(9, zoom), y + zoomed(9, zoom), zoom);
        g.setFont(font(Font.BOLD, 10, zoom));
        g.setColor(TITLE_COLOR);
        centered(g, card.name(), x, width, y + zoomed(portrait ? 41 : 25, zoom));
        g.setFont(font(Font.PLAIN, 9, zoom));
        g.setColor(card.deceased() ? DETAIL_DECEASED : DETAIL_ALIVE);
        centered(g, card.deceased() ? card.status() : card.detail(), x, width, y + zoomed(portrait ? 51 : 39, zoom));
    }

    private static void centered(Graphics2D g, String text, int cardLeft, int cardWidth, int baseline) {
        String shown = fit(g, text, cardWidth - 6);
        g.drawString(shown, cardLeft + (cardWidth - g.getFontMetrics().stringWidth(shown)) / 2, baseline);
    }

    private static void drawMarker(Graphics2D g, TreeImageExporter.Marker marker, int centre, int edge, double zoom) {
        g.setFont(font(Font.BOLD, 9, zoom));
        String text = "+" + marker.generations();
        int width = g.getFontMetrics().stringWidth(text);
        g.setColor(GOLD);
        g.drawString(text, centre - width / 2, marker.older() ? edge - zoomed(3, zoom) : edge + zoomed(10, zoom));
    }

    private static void drawStar(Graphics2D g, int centreX, int centreY, double zoom) {
        int[] xs = new int[10], ys = new int[10];
        for (int i = 0; i < 10; i++) {
            double angle = -Math.PI / 2 + i * Math.PI / 5, radius = (i % 2 == 0 ? 5 : 2.25) * zoom;
            xs[i] = (int) Math.round(centreX + Math.cos(angle) * radius);
            ys[i] = (int) Math.round(centreY + Math.sin(angle) * radius);
        }
        g.setColor(STAR);
        g.fillPolygon(xs, ys, 10);
    }

    private static String fit(Graphics2D g, String text, int width) {
        if (g.getFontMetrics().stringWidth(text) <= width) return text;
        int end = text.length();
        while (end > 0 && g.getFontMetrics().stringWidth(text.substring(0, end) + "...") > width)
            end = text.offsetByCodePoints(end, -1);
        return text.substring(0, end) + "...";
    }
}

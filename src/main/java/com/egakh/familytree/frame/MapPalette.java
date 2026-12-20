package com.egakh.familytree.frame;

import java.util.HashMap;
import java.util.Map;

/**
 * Minecraft's map colors. A map stores one byte per pixel: a base color times four, plus a shade. The 62 base colors
 * here have been in the game since 1.17, so every supported version draws them the same way.
 */
public final class MapPalette {
    private static final int[] BASE = {
            0x000000, 0x7FB238, 0xF7E9A3, 0xC7C7C7, 0xFF0000, 0xA0A0FF, 0xA7A7A7, 0x007C00, 0xFFFFFF, 0xA4A8B8,
            0x976D4D, 0x707070, 0x4040FF, 0x8F7748, 0xFFFCF5, 0xD87F33, 0xB24CD8, 0x6699D8, 0xE5E533, 0x7FCC19,
            0xF27FA5, 0x4C4C4C, 0x999999, 0x4C7F99, 0x7F3FB2, 0x334CB2, 0x664C33, 0x667F33, 0x993333, 0x191919,
            0xFAEE4D, 0x5CDBD5, 0x4A80FF, 0x00D93A, 0x815631, 0x700200, 0xD1B1A1, 0x9F5224, 0x95576C, 0x706C8A,
            0xBA8524, 0x677535, 0xA04D4E, 0x392923, 0x876B62, 0x575C5C, 0x7A4958, 0x4C3E5C, 0x4C3223, 0x4C522A,
            0x8E3C2E, 0x251610, 0xBD3031, 0x943F61, 0x5C191D, 0x167E86, 0x3A8E8C, 0x562C3E, 0x14B485, 0x646464,
            0xD8AF93, 0x7FA796};
    private static final int[] SHADES = {180, 220, 255, 135};
    private static final int FIRST_OPAQUE = 4;
    private static final int[] RGB = new int[BASE.length * SHADES.length];

    static {
        for (int color = 0; color < RGB.length; color++) {
            int base = BASE[color / 4], shade = SHADES[color % 4];
            RGB[color] = (base >> 16 & 0xFF) * shade / 255 << 16 | (base >> 8 & 0xFF) * shade / 255 << 8
                    | (base & 0xFF) * shade / 255;
        }
    }

    public static final int BASE_COLORS = BASE.length;
    public static final int COLORS = RGB.length;

    private MapPalette() {}

    public static int base(int id) {
        return BASE[id];
    }

    /** The color a map byte shows, as 0xRRGGBB. The first four are transparent and show the map's paper. */
    public static int rgb(byte color) {
        return RGB[color & 0xFF];
    }

    public static boolean valid(byte[] colors) {
        for (byte color : colors) if ((color & 0xFF) >= COLORS) return false;
        return true;
    }

    /** The closest opaque map color. Green differences count most and red least, as the eye sees them. */
    public static byte nearest(int rgb) {
        int red = rgb >> 16 & 0xFF, green = rgb >> 8 & 0xFF, blue = rgb & 0xFF;
        int best = FIRST_OPAQUE;
        long bestDistance = Long.MAX_VALUE;
        for (int color = FIRST_OPAQUE; color < RGB.length; color++) {
            int dr = red - (RGB[color] >> 16 & 0xFF), dg = green - (RGB[color] >> 8 & 0xFF), db = blue - (RGB[color] & 0xFF);
            long distance = 2L * dr * dr + 4L * dg * dg + 3L * db * db;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = color;
            }
        }
        return (byte) best;
    }

    public static byte[] quantize(int[] pixels) {
        Map<Integer, Byte> seen = new HashMap<>();
        byte[] colors = new byte[pixels.length];
        for (int i = 0; i < pixels.length; i++) colors[i] = seen.computeIfAbsent(pixels[i] & 0xFFFFFF, MapPalette::nearest);
        return colors;
    }
}

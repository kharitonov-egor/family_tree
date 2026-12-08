package com.egakh.familytree.api;

/**
 * A foal stat rule. {@code min} and {@code max} use Minecraft's attribute units, the units {@code horse_stats} saves.
 * A usable rule has {@code 0 <= min < max}, and both bounds small enough that their sum stays finite.
 */
public record StatRule(Type type, double min, double max) {
    public enum Type {
        /** Minecraft's horse rule: the parents' average plus a random spread, folded back inside min and max. */
        INHERIT,
        /** Any value from min to max is equally likely, whatever the parents have. */
        UNIFORM
    }

    public static StatRule inherit(double min, double max) {
        return new StatRule(Type.INHERIT, min, max);
    }

    public static StatRule uniform(double min, double max) {
        return new StatRule(Type.UNIFORM, min, max);
    }

    public boolean valid() {
        return type != null && Double.isFinite(min) && Double.isFinite(max) && min >= 0 && min < max
                && Double.isFinite(min + max) && Double.isFinite(2 * max);
    }
}

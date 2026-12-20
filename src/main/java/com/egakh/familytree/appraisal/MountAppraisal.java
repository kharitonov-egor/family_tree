package com.egakh.familytree.appraisal;

import com.egakh.familytree.breeding.BreedingPair;
import com.egakh.familytree.breeding.OffspringStats;
import com.egakh.familytree.data.HorseStats;
import com.egakh.familytree.util.HorseStatUnits;
import com.egakh.familytree.util.HorseStatUnits.Stat;
import com.egakh.familytree.util.HorseStatUnits.Trend;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * A mount's stats in player units, placed between the lowest and highest values its species can have and compared
 * with both parents. Bred horses, donkeys, mules, and llamas share Minecraft's foal ranges, so a donkey's speed can
 * reach a horse's top speed. Camels have fixed stats, so they get no range.
 */
public record MountAppraisal(String species, List<Row> rows) {
    public static final int BEATS_COLOR = 0xFF6FD26F;
    public static final int TRAILS_COLOR = 0xFFE86B6B;
    public static final String BEATS_MARKER = "▲";
    public static final String TRAILS_MARKER = "▼";
    /** Light enough to read over sunlit grass and pale coats, where Minecraft's gray fades into the ground. */
    public static final int NOTE_COLOR = 0xFFD8D8D8;
    public static final int TOP_RANGE_COLOR = 0xFFFFC94A;
    public static final int TOP_RANGE = 80;
    public static final int MIN_STRENGTH = 1;
    public static final int MAX_STRENGTH = 5;

    private static final Set<String> MOUNTS = Set.of(BreedingPair.HORSE, BreedingPair.DONKEY, BreedingPair.MULE,
            BreedingPair.LLAMA, BreedingPair.TRADER_LLAMA, BreedingPair.CAMEL);

    /** {@code min} and {@code max} are null when every animal of the species has the same value. */
    public record Row(Stat stat, double value, Double min, Double max, Trend trend) {
        /** How far the value sits from the species minimum to its maximum, from 0 to 100, or null without a range. */
        public Integer percentOfRange() {
            if (min == null || max == null || max <= min) return null;
            double share = (stat.rounded(value) - stat.rounded(min)) / (stat.rounded(max) - stat.rounded(min));
            return (int) Math.round(Math.max(0, Math.min(1, share)) * 100);
        }

        public String shownValue() {
            return stat == Stat.STRENGTH ? Integer.toString((int) Math.round(value)) : stat.format(value);
        }
    }

    public static boolean appraisable(String species) {
        return species != null && MOUNTS.contains(species);
    }

    public boolean fixedStats() {
        return BreedingPair.CAMEL.equals(species);
    }

    public boolean isEmpty() {
        return rows.isEmpty();
    }

    /** Null parents are unknown, and a stat gets a trend only when both parents' values are known. */
    public static MountAppraisal of(String species, HorseStats stats, HorseStats parentA, HorseStats parentB) {
        List<Row> rows = new ArrayList<>();
        if (!appraisable(species) || stats == null) return new MountAppraisal(species, rows);
        boolean ranged = BreedingPair.inheritsStats(species);
        if (BreedingPair.llamaLike(species) && stats.strength() != null) {
            Trend trend = HorseStatUnits.compare(Stat.STRENGTH, stats, parentA, parentB);
            rows.add(new Row(Stat.STRENGTH, HorseStatUnits.chestSlots(stats.strength()),
                    (double) HorseStatUnits.chestSlots(MIN_STRENGTH), (double) HorseStatUnits.chestSlots(MAX_STRENGTH), trend));
        }
        add(rows, Stat.SPEED, OffspringStats.Attribute.SPEED, ranged, stats, parentA, parentB);
        add(rows, Stat.JUMP, OffspringStats.Attribute.JUMP, ranged, stats, parentA, parentB);
        add(rows, Stat.HEALTH, OffspringStats.Attribute.HEALTH, ranged, stats, parentA, parentB);
        return new MountAppraisal(species, List.copyOf(rows));
    }

    private static void add(List<Row> rows, Stat stat, OffspringStats.Attribute attribute, boolean ranged,
                            HorseStats stats, HorseStats parentA, HorseStats parentB) {
        Double value = stat.value(stats);
        if (value == null) return;
        Double min = ranged ? stat.toPlayerUnits(attribute.min) : null;
        Double max = ranged ? stat.toPlayerUnits(attribute.max) : null;
        rows.add(new Row(stat, value, min, max, HorseStatUnits.compare(stat, stats, parentA, parentB)));
    }

    public static String marker(Trend trend) {
        return switch (trend) {
            case BEATS_BOTH -> BEATS_MARKER;
            case TRAILS_BOTH -> TRAILS_MARKER;
            default -> "";
        };
    }

    public static int markerColor(Trend trend) {
        return trend == Trend.BEATS_BOTH ? BEATS_COLOR : TRAILS_COLOR;
    }

    public static int rangeColor(int percent) {
        return percent >= TOP_RANGE ? TOP_RANGE_COLOR : NOTE_COLOR;
    }
}

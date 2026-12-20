package com.egakh.familytree.plugin.text;

import com.egakh.familytree.appraisal.MountAppraisal;
import com.egakh.familytree.data.HorseStats;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AppraisalLineTest {
    private static final HorseStats SIRE = new HorseStats(0.20, 0.60, 22.0, null);
    private static final HorseStats DAM = new HorseStats(0.22, 0.65, 24.0, null);

    private static List<Text> parts(Text text, List<Text> into) {
        into.add(text);
        for (Text child : text.children()) parts(child, into);
        for (Text arg : text.args()) parts(arg, into);
        return into;
    }

    private static boolean green(Text line) {
        return parts(line, new ArrayList<>()).stream().anyMatch(part -> part.literal() != null
                && part.literal().contains(MountAppraisal.BEATS_MARKER) && Integer.valueOf(MountAppraisal.BEATS_COLOR & 0xFFFFFF).equals(part.rgb()));
    }

    @Test void aFoalThatBeatsBothParentsShowsGreen() {
        Text line = AppraisalLine.line("en_us", MountAppraisal.of("minecraft:horse", new HorseStats(0.25, 0.70, 26.0, null), SIRE, DAM));
        assertTrue(green(line));
        String plain = line.plain(key -> key);
        assertTrue(plain.startsWith("Speed 10.8 b/s ▲ (61%)"), plain);
    }

    @Test void aFoalThatDidNotBeatBothParentsShowsNoGreen() {
        Text line = AppraisalLine.line("en_us", MountAppraisal.of("minecraft:horse", new HorseStats(0.21, 0.62, 23.0, null), SIRE, DAM));
        assertFalse(green(line));
        assertFalse(line.plain(key -> key).contains(MountAppraisal.BEATS_MARKER));
    }

    @Test void percentilesMatchTheModsColors() {
        Text best = AppraisalLine.line("en_us", MountAppraisal.of("minecraft:horse", new HorseStats(0.3375, 1.0, 30.0, null), null, null));
        assertTrue(parts(best, new ArrayList<>()).stream().anyMatch(part -> Integer.valueOf(MountAppraisal.TOP_RANGE_COLOR & 0xFFFFFF).equals(part.rgb())));
        Text middling = AppraisalLine.line("en_us", MountAppraisal.of("minecraft:horse", new HorseStats(0.2, 0.6, 22.0, null), null, null));
        List<Text> parts = parts(middling, new ArrayList<>());
        assertTrue(parts.stream().anyMatch(part -> Integer.valueOf(MountAppraisal.NOTE_COLOR & 0xFFFFFF).equals(part.rgb())));
        assertFalse(parts.stream().anyMatch(part -> Integer.valueOf(MountAppraisal.TOP_RANGE_COLOR & 0xFFFFFF).equals(part.rgb())));
    }

    @Test void camelsSayTheirStatsAreFixed() {
        Text line = AppraisalLine.line("en_us", MountAppraisal.of("minecraft:camel", new HorseStats(0.09, 0.42, 32.0, null), null, null));
        String plain = line.plain(key -> key);
        assertTrue(plain.endsWith("(same for every camel)"), plain);
        assertFalse(plain.contains("%"), plain);
    }
}

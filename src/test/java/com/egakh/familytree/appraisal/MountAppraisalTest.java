package com.egakh.familytree.appraisal;

import com.egakh.familytree.data.HorseStats;
import com.egakh.familytree.util.HorseStatUnits.Stat;
import com.egakh.familytree.util.HorseStatUnits.Trend;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MountAppraisalTest {
    private static final HorseStats SIRE = new HorseStats(0.20, 0.60, 22.0, null);
    private static final HorseStats DAM = new HorseStats(0.22, 0.65, 24.0, null);

    private static Component flatten(Component component, List<Component> into) {
        into.add(component);
        for (Component sibling : component.getSiblings()) flatten(sibling, into);
        return component;
    }

    private static List<Component> parts(MountAppraisal appraisal) {
        List<Component> parts = new ArrayList<>();
        flatten(AppraisalText.line(appraisal), parts);
        return parts;
    }

    private static boolean shows(List<Component> parts, String marker, int rgb) {
        TextColor color = TextColor.fromRgb(rgb & 0xFFFFFF);
        return parts.stream().anyMatch(part -> part.getContents().toString().contains(marker)
                && color.equals(part.getStyle().getColor()));
    }

    private static boolean anyGreen(List<Component> parts) {
        TextColor green = TextColor.fromRgb(MountAppraisal.BEATS_COLOR & 0xFFFFFF);
        return parts.stream().anyMatch(part -> green.equals(part.getStyle().getColor()));
    }

    @Test void aFoalThatBeatsBothParentsShowsGreen() {
        MountAppraisal foal = MountAppraisal.of("minecraft:horse", new HorseStats(0.25, 0.70, 26.0, null), SIRE, DAM);
        for (MountAppraisal.Row row : foal.rows()) assertEquals(Trend.BEATS_BOTH, row.trend(), row.stat().name());
        List<Component> parts = parts(foal);
        assertTrue(shows(parts, MountAppraisal.BEATS_MARKER, MountAppraisal.BEATS_COLOR));
        assertFalse(parts.stream().anyMatch(part -> part.getContents().toString().contains(MountAppraisal.TRAILS_MARKER)));
    }

    @Test void aFoalBetweenItsParentsShowsNoGreen() {
        MountAppraisal foal = MountAppraisal.of("minecraft:horse", new HorseStats(0.21, 0.62, 23.0, null), SIRE, DAM);
        for (MountAppraisal.Row row : foal.rows()) assertEquals(Trend.BETWEEN, row.trend(), row.stat().name());
        List<Component> parts = parts(foal);
        assertFalse(anyGreen(parts));
        assertFalse(parts.stream().anyMatch(part -> part.getContents().toString().contains(MountAppraisal.BEATS_MARKER)));
    }

    @Test void aFoalBelowBothParentsShowsRedNotGreen() {
        MountAppraisal foal = MountAppraisal.of("minecraft:horse", new HorseStats(0.15, 0.50, 18.0, null), SIRE, DAM);
        List<Component> parts = parts(foal);
        assertTrue(shows(parts, MountAppraisal.TRAILS_MARKER, MountAppraisal.TRAILS_COLOR));
        assertFalse(anyGreen(parts));
    }

    @Test void equalLookingValuesGetNoMarker() {
        MountAppraisal foal = MountAppraisal.of("minecraft:horse", new HorseStats(0.22001, 0.65, 24.0, null), SIRE, DAM);
        assertEquals(Trend.BETWEEN, foal.rows().get(0).trend());
    }

    @Test void unknownParentsGetNoMarkers() {
        MountAppraisal foal = MountAppraisal.of("minecraft:horse", new HorseStats(0.30, 0.9, 30.0, null), SIRE, null);
        for (MountAppraisal.Row row : foal.rows()) assertEquals(Trend.UNKNOWN, row.trend());
        assertFalse(anyGreen(parts(foal)));
    }

    @Test void placesStatsInTheSpeciesRange() {
        MountAppraisal best = MountAppraisal.of("minecraft:horse", new HorseStats(0.3375, 1.0, 30.0, null), null, null);
        MountAppraisal worst = MountAppraisal.of("minecraft:horse", new HorseStats(0.1125, 0.4, 15.0, null), null, null);
        for (MountAppraisal.Row row : best.rows()) assertEquals(100, row.percentOfRange(), row.stat().name());
        for (MountAppraisal.Row row : worst.rows()) assertEquals(0, row.percentOfRange(), row.stat().name());
        MountAppraisal.Row speed = best.rows().get(0);
        assertEquals(Stat.SPEED, speed.stat());
        assertEquals("14.6", speed.shownValue());
        assertEquals(4.86, speed.min(), 0.01);
    }

    @Test void topPercentilesShowGoldAndTheRestLightGray() {
        MountAppraisal best = MountAppraisal.of("minecraft:horse", new HorseStats(0.3375, 1.0, 30.0, null), null, null);
        List<Component> parts = parts(best);
        assertTrue(parts.stream().anyMatch(part -> TextColor.fromRgb(MountAppraisal.TOP_RANGE_COLOR & 0xFFFFFF).equals(part.getStyle().getColor())));
        MountAppraisal middling = MountAppraisal.of("minecraft:horse", new HorseStats(0.2, 0.6, 22.0, null), null, null);
        List<Component> middle = parts(middling);
        assertFalse(middle.stream().anyMatch(part -> TextColor.fromRgb(MountAppraisal.TOP_RANGE_COLOR & 0xFFFFFF).equals(part.getStyle().getColor())));
        assertTrue(middle.stream().anyMatch(part -> TextColor.fromRgb(MountAppraisal.NOTE_COLOR & 0xFFFFFF).equals(part.getStyle().getColor())));
        assertEquals(MountAppraisal.NOTE_COLOR, MountAppraisal.rangeColor(MountAppraisal.TOP_RANGE - 1));
        assertEquals(MountAppraisal.TOP_RANGE_COLOR, MountAppraisal.rangeColor(MountAppraisal.TOP_RANGE));
    }

    @Test void bredDonkeysAndMulesShareTheHorseRange() {
        MountAppraisal donkey = MountAppraisal.of("minecraft:donkey", new HorseStats(0.175, 0.5, 20.0, null), null, null);
        assertEquals(List.of(Stat.SPEED, Stat.JUMP, Stat.HEALTH), donkey.rows().stream().map(MountAppraisal.Row::stat).toList());
        assertEquals(28, donkey.rows().get(0).percentOfRange());
        assertFalse(MountAppraisal.of("minecraft:mule", new HorseStats(0.175, 0.5, 20.0, null), null, null).isEmpty());
    }

    @Test void llamasLeadWithChestSlots() {
        MountAppraisal llama = MountAppraisal.of("minecraft:llama", new HorseStats(0.175, 0.5, 22.0, 4),
                new HorseStats(0.175, 0.5, 20.0, 2), new HorseStats(0.175, 0.5, 21.0, 3));
        MountAppraisal.Row storage = llama.rows().get(0);
        assertEquals(Stat.STRENGTH, storage.stat());
        assertEquals("12", storage.shownValue());
        assertEquals(75, storage.percentOfRange());
        assertEquals(Trend.BEATS_BOTH, storage.trend());
        assertTrue(shows(parts(llama), MountAppraisal.BEATS_MARKER, MountAppraisal.BEATS_COLOR));
    }

    @Test void camelsHaveNoRange() {
        MountAppraisal camel = MountAppraisal.of("minecraft:camel", new HorseStats(0.09, 0.42, 32.0, null), null, null);
        assertTrue(camel.fixedStats());
        for (MountAppraisal.Row row : camel.rows()) assertNull(row.percentOfRange());
    }

    @Test void otherAnimalsAndMissingStatsAppraiseNothing() {
        assertTrue(MountAppraisal.of("minecraft:wolf", SIRE, null, null).isEmpty());
        assertTrue(MountAppraisal.of("minecraft:skeleton_horse", SIRE, null, null).isEmpty());
        assertTrue(MountAppraisal.of("minecraft:horse", null, null, null).isEmpty());
        assertEquals(1, MountAppraisal.of("minecraft:horse", new HorseStats(0.2, null, null, null), null, null).rows().size());
    }

    @Test void ridingShowsTheLineOnceTheDismountHintFades() {
        assertFalse(MountAppraisals.showRide(0));
        assertFalse(MountAppraisals.showRide(MountAppraisals.RIDE_DELAY - 1));
        assertTrue(MountAppraisals.showRide(MountAppraisals.RIDE_DELAY));
        assertFalse(MountAppraisals.showRide(MountAppraisals.RIDE_DELAY + MountAppraisals.RIDE_SHOWN));
    }
}

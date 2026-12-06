package com.egakh.familytree.util;

import com.egakh.familytree.data.AnimalRecord;

import java.util.function.Predicate;

/**
 * A history is near-empty while none of its animals has a recorded parent. That covers an empty history and one that
 * holds only pets found by discovery, whose parents Minecraft never kept. The browser then shows an example family and
 * both the browser and the chest menu point to Add parents. The plugin shares this class, so it uses no Minecraft classes.
 */
public final class Onboarding {
    private Onboarding() {}

    public static boolean nearEmpty(Iterable<AnimalRecord> records) {
        for (AnimalRecord record : records) if (hasParent(record)) return false;
        return true;
    }

    /** The example family stays out of search results, so a search lists only the player's own animals. */
    public static boolean showExample(Iterable<AnimalRecord> records, String query) {
        return (query == null || query.isBlank()) && nearEmpty(records);
    }

    /** True for a near-empty history that holds at least one animal the player may give parents to. */
    public static boolean suggestAddParents(Iterable<AnimalRecord> records, Predicate<AnimalRecord> editable) {
        boolean editableFound = false;
        for (AnimalRecord record : records) {
            if (hasParent(record)) return false;
            if (!editableFound && editable.test(record)) editableFound = true;
        }
        return editableFound;
    }

    private static boolean hasParent(AnimalRecord record) {
        return record.parentA() != null || record.parentB() != null;
    }
}

package com.egakh.familytree.naming;

import com.egakh.familytree.data.AnimalRecord;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The names a history shows, dead animals included, with how many animals share each one. Upper and lower case count as the same. */
public final class UsedNames {
    private final Map<String, Integer> counts = new ConcurrentHashMap<>();

    public UsedNames(Collection<AnimalRecord> records) {
        for (AnimalRecord record : records) add(record.name());
    }

    public boolean contains(String name) {
        return counts.containsKey(key(name));
    }

    public void add(String name) {
        counts.merge(key(name), 1, Integer::sum);
    }

    public void replace(String before, String after) {
        if (before.equals(after)) return;
        counts.computeIfPresent(key(before), (name, count) -> count == 1 ? null : count - 1);
        add(after);
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}

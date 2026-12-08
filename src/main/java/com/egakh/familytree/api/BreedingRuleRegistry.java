package com.egakh.familytree.api;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Where mods register breeding rules. Call {@link #register} from your mod's setup on both the client and the server,
 * since the planner screen runs on the client. Data pack rules come before every registered provider. Providers are
 * asked in order of priority, highest first, and providers with equal priority in order of their IDs.
 */
public final class BreedingRuleRegistry {
    public record Registration(String id, int priority, BreedingRuleProvider provider) {}

    private static final Map<String, Registration> BY_ID = new HashMap<>();
    private static volatile List<Registration> ordered = List.of();

    private BreedingRuleRegistry() {}

    /** Adds a provider, or replaces the one registered under the same ID, such as {@code examplemod:moths}. */
    public static synchronized void register(String id, int priority, BreedingRuleProvider provider) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("A breeding rule provider needs an ID");
        Objects.requireNonNull(provider, "provider");
        BY_ID.put(id, new Registration(id, priority, provider));
        reorder();
    }

    public static synchronized boolean unregister(String id) {
        boolean removed = BY_ID.remove(id) != null;
        if (removed) reorder();
        return removed;
    }

    public static List<Registration> registrations() {
        return ordered;
    }

    private static void reorder() {
        List<Registration> list = new ArrayList<>(BY_ID.values());
        list.sort(Comparator.comparingInt(Registration::priority).reversed().thenComparing(Registration::id));
        ordered = List.copyOf(list);
    }
}

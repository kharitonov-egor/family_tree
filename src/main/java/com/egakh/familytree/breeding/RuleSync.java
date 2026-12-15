package com.egakh.familytree.breeding;

import java.util.function.Predicate;

/**
 * Decides what a server sends a client so the client's planner screens use the server's rules. When the rules are too
 * large to send, a client gets an empty set once, so it never keeps rules the server has dropped. That includes a
 * client the server knows nothing about, which can hold rules from before Bukkit's /reload.
 */
public final class RuleSync {
    /**
     * {@code json} is what to send, or null to send nothing, as after a reload that changed no rule. {@code sent} is
     * what the client holds afterwards, and {@code tooLarge} says the server's current rules didn't fit.
     */
    public record Step(String json, DataRules sent, boolean tooLarge) {}

    private RuleSync() {}

    /** {@code knownTooLarge} is the last rule set found too large, which skips encoding it again. */
    public static Step next(DataRules sent, DataRules current, DataRules knownTooLarge, Predicate<String> fits) {
        if (sent == current) return new Step(null, sent, false);
        if (current != knownTooLarge) {
            String json = current.toSyncJson();
            if (sent != null && json.equals(sent.toSyncJson())) return new Step(null, current, false);
            if (fits.test(json)) return new Step(json, current, false);
        }
        if (sent != null && sent.isEmpty()) return new Step(null, sent, true);
        return new Step(DataRules.EMPTY.toSyncJson(), DataRules.EMPTY, true);
    }
}

package com.egakh.familytree.api;

/**
 * Gives the breeding planner odds for a species. Register one with {@link BreedingRuleRegistry#register}.
 *
 * <p>Family Tree asks on the server thread for commands, chest menus, and books, and on the client thread for the
 * planner screen, so answer quickly, change nothing, and expect calls from either thread. Return null to leave the
 * question to the next rule. Family Tree catches exceptions and rejects unusable answers, logs each problem once per
 * provider, and falls back to the next rule.
 */
public interface BreedingRuleProvider {
    /**
     * Odds for a baby's variant. Species and variants are the strings Family Tree saves, such as {@code minecraft:sheep}
     * and {@code red}. Family Tree only asks about two parents of the same species. A parent's variant is null when
     * Family Tree hasn't read it.
     */
    default OffspringVariants variants(String species, String parentA, String parentB) {
        return null;
    }

    /** A rule for one of a foal's stats, named {@code speed}, {@code jump}, or {@code health}. */
    default StatRule stat(String species, String stat) {
        return null;
    }
}

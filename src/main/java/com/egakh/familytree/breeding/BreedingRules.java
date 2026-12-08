package com.egakh.familytree.breeding;

import com.egakh.familytree.FamilyTreeMod;
import com.egakh.familytree.api.BreedingRuleRegistry;
import com.egakh.familytree.api.BreedingRuleRegistry.Registration;
import com.egakh.familytree.api.OffspringVariants;
import com.egakh.familytree.api.StatRule;
import com.egakh.familytree.util.HorseStatUnits.Stat;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The rules the planner asks before its built-in ones: data pack rules first, then registered providers in the
 * registry's order. The first usable answer wins. A provider that throws or answers with unusable numbers is skipped
 * for that question and logged once.
 */
public final class BreedingRules {
    public static final BreedingRules NONE = new BreedingRules(List.of());
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private final List<Registration> sources;

    private BreedingRules(List<Registration> sources) {
        this.sources = sources;
    }

    /** For commands and menus: the rules this server loaded. */
    public static BreedingRules server() {
        return of(DataRules.server(), BreedingRuleRegistry.registrations());
    }

    /**
     * For the client's screens: the rules the connected server sent, or none. In singleplayer the integrated server
     * sends them too, so a {@code /reload} reaches the screens the same way it reaches a remote player.
     */
    public static BreedingRules client() {
        return of(DataRules.synced(), BreedingRuleRegistry.registrations());
    }

    static BreedingRules of(DataRules data, List<Registration> registered) {
        if (data.isEmpty() && registered.isEmpty()) return NONE;
        List<Registration> all = new ArrayList<>(registered.size() + 1);
        if (!data.isEmpty()) all.add(new Registration(DataRules.SOURCE, Integer.MAX_VALUE, data));
        all.addAll(registered);
        return new BreedingRules(List.copyOf(all));
    }

    public boolean isEmpty() {
        return sources.isEmpty();
    }

    /** Odds from the first rule that answers for two parents of this species, or null to use the built-in odds. */
    public VariantOdds.Result variants(String species, String parentA, String parentB) {
        for (Registration source : sources) {
            VariantOdds.Result result;
            try {
                OffspringVariants answer = source.provider().variants(species, parentA, parentB);
                if (answer == null) continue;
                result = VariantOdds.fromRule(species, answer);
            } catch (RuntimeException | Error failure) {
                rethrowFatal(failure);
                warn(source, species, "variant odds", failure);
                continue;
            }
            if (result != null) return result;
            warn(source, species, "variant odds", null);
        }
        return null;
    }

    /** Stat rules for a foal species, by stat. Stats without a rule are missing from the map. */
    public Map<Stat, StatRule> stats(String species) {
        if (sources.isEmpty() || species == null) return Map.of();
        Map<Stat, StatRule> found = new EnumMap<>(Stat.class);
        for (Stat stat : DataRules.STATS) {
            StatRule rule = stat(species, stat);
            if (rule != null) found.put(stat, rule);
        }
        return found.isEmpty() ? Map.of() : found;
    }

    /**
     * Stat rules for a pair whose foal may be any of these species, such as a llama and a trader llama. A stat keeps
     * its rule only when every species gets an equal one, so the forecast holds whichever species the foal turns out to be.
     */
    public Map<Stat, StatRule> stats(List<String> foalSpecies) {
        if (foalSpecies.isEmpty()) return Map.of();
        if (foalSpecies.size() == 1) return stats(foalSpecies.get(0));
        Map<Stat, StatRule> shared = new EnumMap<>(Stat.class);
        shared.putAll(stats(foalSpecies.get(0)));
        for (String species : foalSpecies.subList(1, foalSpecies.size())) {
            if (shared.isEmpty()) break;
            Map<Stat, StatRule> other = stats(species);
            shared.entrySet().removeIf(entry -> !entry.getValue().equals(other.get(entry.getKey())));
        }
        return shared.isEmpty() ? Map.of() : shared;
    }

    private StatRule stat(String species, Stat stat) {
        String name = DataRules.statName(stat);
        for (Registration source : sources) {
            StatRule rule;
            try {
                rule = source.provider().stat(species, name);
            } catch (RuntimeException | Error failure) {
                rethrowFatal(failure);
                warn(source, species, name + " rule", failure);
                continue;
            }
            if (rule == null) continue;
            if (rule.valid()) return rule;
            warn(source, species, name + " rule", null);
        }
        return null;
    }

    private static void rethrowFatal(Throwable failure) {
        if (failure instanceof VirtualMachineError && !(failure instanceof StackOverflowError)) throw (VirtualMachineError) failure;
    }

    private static void warn(Registration source, String species, String what, Throwable failure) {
        if (!WARNED.add(source.id() + "|" + what)) return;
        String reason = failure == null ? "gave unusable" : "failed while giving";
        if (failure == null) FamilyTreeMod.LOGGER.warn("Breeding rule provider {} {} {} for {}; the planner used the next rule. "
                + "Later problems of this kind from it are not logged.", source.id(), reason, what, species);
        else FamilyTreeMod.LOGGER.warn("Breeding rule provider {} {} {} for {}; the planner used the next rule. "
                + "Later problems of this kind from it are not logged.", source.id(), reason, what, species, failure);
    }
}

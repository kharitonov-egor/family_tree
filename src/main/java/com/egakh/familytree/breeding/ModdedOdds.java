package com.egakh.familytree.breeding;

import com.egakh.familytree.breeding.VariantOdds.Chance;
import com.egakh.familytree.breeding.VariantOdds.Group;
import com.egakh.familytree.breeding.VariantOdds.Kind;
import com.egakh.familytree.breeding.VariantOdds.Result;
import com.egakh.familytree.util.VariantRules;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Variant odds for animals from other mods, read from each mod's breeding code and checked against the running mod
 * by the demo runners in {@code docs/testing.md}. A data pack rule or a Java provider for the same species answers
 * before these do.
 */
final class ModdedOdds {
    private static final String WILDER_WILD_MOOBLOOM = "wilderwild:moobloom";
    /** The dye each Wilder Wild moobloom flower crafts into, the same in 4.2.1 on 1.21.1 and 4.3.3 on 26.3. */
    private static final Map<String, String> MOOBLOOM_DYES = Map.ofEntries(
            Map.entry("wilderwild:allium", "magenta"), Map.entry("wilderwild:azure_bluet", "light_gray"),
            Map.entry("wilderwild:blue_orchid", "light_blue"), Map.entry("wilderwild:carnation", "magenta"),
            Map.entry("wilderwild:cornflower", "blue"), Map.entry("wilderwild:dandelion", "yellow"),
            Map.entry("wilderwild:lily_of_the_valley", "white"), Map.entry("wilderwild:marigold", "orange"),
            Map.entry("wilderwild:orange_tulip", "orange"), Map.entry("wilderwild:oxeye_daisy", "light_gray"),
            Map.entry("wilderwild:pasqueflower", "purple"), Map.entry("wilderwild:pink_tulip", "pink"),
            Map.entry("wilderwild:poppy", "red"), Map.entry("wilderwild:red_tulip", "red"),
            Map.entry("wilderwild:white_tulip", "light_gray"));
    /**
     * Species whose baby takes one parent's variant on a coin flip. The sweep runner bred 2,000 babies per pair of
     * variants for each one except the Friends&Foes moobloom. That mod ships one flower and takes the others from
     * data packs, so its rule comes from reading {@code MoobloomEntity.getBreedOffspring}. Naturalist's birds,
     * lizards, snakes, and scorpions have variants but never breed, its butterflies breed caterpillars, and its
     * tortoises lay an egg that hatches with the look of the tortoise that laid it, so they stay out.
     */
    private static final Set<String> EITHER_PARENT = Set.of(
            "naturalist:crab", "naturalist:giant_isopod", "naturalist:hedgehog", "naturalist:rat", "naturalist:tiger",
            "crittersandcompanions:ferret", "crittersandcompanions:jumping_spider", "crittersandcompanions:leaf_insect",
            "crittersandcompanions:roly_poly", "crittersandcompanions:sea_bunny", "crittersandcompanions:snail",
            "crittersandcompanions:stag_beetle", "crittersandcompanions:stick_bug",
            "friendsandfoes:moobloom");

    /**
     * Alex's Mobs babies whose variant ignores the parents: a mantis shrimp rolls one of three, and hummingbirds and
     * seals always get the first. Its other numbered species copy whichever parent's breeding goal fires first,
     * which isn't a chance, so the planner predicts nothing for them.
     */
    private static final Map<String, List<String>> ANY_PARENTS = Map.of(
            "alexsmobs:mantis_shrimp", List.of("0", "1", "2"),
            "alexsmobs:hummingbird", List.of("0"),
            "alexsmobs:seal", List.of("0"));

    private ModdedOdds() {}

    /** Null for a species Family Tree knows no rule for. */
    static Result forPair(String species, String variantA, String variantB) {
        List<String> fixed = ANY_PARENTS.get(species);
        if (fixed != null) return uniform(fixed);
        boolean moobloom = WILDER_WILD_MOOBLOOM.equals(species);
        if (!moobloom && !EITHER_PARENT.contains(species)) return null;
        if (!VariantRules.labeled(species, variantA) && !VariantRules.labeled(species, variantB)) return Result.NOTHING;
        if (variantA == null || variantB == null) return new Result(List.of(), VariantOdds.Note.UNKNOWN_PARENT);
        List<String> mixed = moobloom ? mixedFlowers(variantA, variantB) : List.of();
        return mixed.isEmpty() ? VariantOdds.eitherParent(Kind.VARIANT, variantA, variantB) : uniform(mixed);
    }

    private static Result uniform(List<String> variants) {
        List<Chance> chances = new ArrayList<>();
        for (String variant : variants) chances.add(new Chance(variant, 1.0 / variants.size()));
        return Result.of(new Group(Kind.VARIANT, VariantOdds.sorted(chances), 0), VariantOdds.Note.NONE);
    }

    /** {@code FlowerCow.getOffspringVariant}: when the two flowers' dyes mix, the calf gets a random flower of the mixed dye. */
    private static List<String> mixedFlowers(String a, String b) {
        String dyeA = MOOBLOOM_DYES.get(a), dyeB = MOOBLOOM_DYES.get(b);
        if (dyeA == null || dyeB == null || dyeA.equals(dyeB)) return List.of();
        String mixed = VariantOdds.mixedWool(dyeA, dyeB);
        if (mixed == null) return List.of();
        return MOOBLOOM_DYES.keySet().stream().filter(flower -> MOOBLOOM_DYES.get(flower).equals(mixed)).sorted().toList();
    }
}

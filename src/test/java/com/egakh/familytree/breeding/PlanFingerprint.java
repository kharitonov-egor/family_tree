package com.egakh.familytree.breeding;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.HorseStats;
import com.egakh.familytree.util.Kinship;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Every number the planner shows for a fixed set of vanilla pairs, written with exact doubles. */
final class PlanFingerprint {
    private final Map<UUID, AnimalRecord> records = new HashMap<>();
    private final List<AnimalRecord[]> pairs = new ArrayList<>();
    private int next = 1;

    private PlanFingerprint() {}

    private AnimalRecord animal(String species, String variant, HorseStats stats, AnimalRecord mother, AnimalRecord father) {
        UUID id = new UUID(0x5EED, next++);
        AnimalRecord record = new AnimalRecord(id, species, species.substring(species.indexOf(':') + 1) + next, false,
                mother == null ? null : mother.id(), father == null ? null : father.id(), 0, 0, false, null, null,
                new UUID(1, 1), "Owner", variant, null, null);
        if (stats != null) record.setHorseStats(stats);
        records.put(id, record);
        return record;
    }

    private void pair(AnimalRecord a, AnimalRecord b) {
        pairs.add(new AnimalRecord[]{a, b});
    }

    private void pair(String species, String a, String b) {
        pair(animal(species, a, null, null, null), animal(species, b, null, null, null));
    }

    static PlanFingerprint vanilla() {
        PlanFingerprint f = new PlanFingerprint();
        AnimalRecord mare = f.animal("minecraft:horse", "chestnut/white_dots", new HorseStats(0.2251, 0.712, 24.0, null), null, null);
        AnimalRecord stallion = f.animal("minecraft:horse", "black/none", new HorseStats(0.3011, 0.95, 29.0, null), null, null);
        AnimalRecord foal = f.animal("minecraft:horse", "black/white", new HorseStats(0.2602, 0.81, 26.5, null), mare, stallion);
        AnimalRecord slow = f.animal("minecraft:horse", "white/none", new HorseStats(0.1125, 0.4, 15.0, null), null, null);
        AnimalRecord unknown = f.animal("minecraft:horse", null, null, null, null);
        AnimalRecord donkey = f.animal("minecraft:donkey", null, new HorseStats(0.175, 0.5, 21.0, null), null, null);
        AnimalRecord llama = f.animal("minecraft:llama", "brown", new HorseStats(0.175, 0.5, 22.0, 4), null, null);
        AnimalRecord weak = f.animal("minecraft:llama", "gray", new HorseStats(0.175, 0.5, 18.0, 1), null, null);
        AnimalRecord trader = f.animal("minecraft:trader_llama", "creamy", new HorseStats(0.175, 0.5, 26.0, 5), null, null);
        AnimalRecord camel = f.animal("minecraft:camel", null, new HorseStats(0.09, 0.42, 32.0, null), null, null);
        AnimalRecord camel2 = f.animal("minecraft:camel", null, new HorseStats(0.09, 0.42, 32.0, null), null, null);
        f.pair(mare, stallion);
        f.pair(foal, mare);
        f.pair(slow, stallion);
        f.pair(mare, unknown);
        f.pair(mare, donkey);
        f.pair(llama, weak);
        f.pair(llama, trader);
        f.pair(camel, camel2);
        f.pair(mare, llama);
        f.pair("minecraft:sheep", "red", "white");
        f.pair("minecraft:sheep", "blue", "blue");
        f.pair("minecraft:sheep", "red", "black");
        f.pair("minecraft:axolotl", "lucy", "wild");
        f.pair("minecraft:axolotl", "blue", "blue");
        f.pair("minecraft:panda", "normal/brown", "brown/weak");
        f.pair("minecraft:panda", "brown/brown", "lazy/playful");
        f.pair("minecraft:mooshroom", "red", "red");
        f.pair("minecraft:mooshroom", "red", "brown");
        f.pair("minecraft:rabbit", "brown", "white");
        f.pair("minecraft:frog", "minecraft:warm", "minecraft:cold");
        f.pair("minecraft:cat", "minecraft:tabby", "minecraft:black");
        f.pair("minecraft:wolf", "minecraft:pale", "minecraft:woods");
        f.pair("minecraft:wolf", null, null);
        f.pair("minecraft:fox", "red", "snow");
        f.pair("minecraft:cow", "minecraft:warm", "minecraft:temperate");
        f.pair("minecraft:pig", null, null);
        f.pair("minecraft:chicken", "minecraft:cold", null);
        f.pair("minecraft:goat", null, null);
        f.pair("examplemod:moth", "red", "white");
        f.pair("minecraft:parrot", "red", "blue");
        return f;
    }

    String plans() {
        Kinship kinship = new Kinship(records);
        StringBuilder out = new StringBuilder();
        for (AnimalRecord[] pair : pairs) {
            BreedingPlan plan = new BreedingPlan(pair[0], pair[1], kinship, BreedingRules.server());
            out.append("plan ").append(pair[0].speciesId()).append(' ').append(pair[0].variantId())
                    .append(" x ").append(pair[1].speciesId()).append(' ').append(pair[1].variantId()).append('\n');
            out.append("  breed=").append(plan.canBreed).append(" foal=").append(plan.foalSpecies)
                    .append(" relation=").append(plan.relation).append(" inbreeding=").append(d(plan.inbreeding))
                    .append(" fixed=").append(plan.fixedStats).append(" missing=")
                    .append(plan.missingStats.stream().map(AnimalRecord::name).toList()).append('\n');
            for (BreedingPlan.StatForecast s : plan.stats)
                out.append("  stat ").append(s.stat()).append(' ').append(d(s.lowest())).append(' ').append(d(s.likelyLow()))
                        .append(' ').append(d(s.likelyHigh())).append(' ').append(d(s.highest())).append(' ').append(d(s.mean()))
                        .append(' ').append(d(s.chanceAboveBoth())).append(' ').append(d(s.betterParentAt())).append(' ')
                        .append(d(s.parentA())).append(' ').append(d(s.parentB())).append(' ').append(d(s.bars())).append('\n');
            for (VariantOdds.Group g : plan.variants.groups()) {
                out.append("  group ").append(g.kind()).append(" other=").append(d(g.unpredictable()));
                List<String> chances = new ArrayList<>();
                for (VariantOdds.Chance c : g.chances()) chances.add(variant(g.kind(), c.variant()) + '=' + d(c.probability()));
                if (g.kind() == VariantOdds.Kind.LOOK) chances.sort(null);
                for (String chance : chances) out.append(' ').append(chance);
                out.append('\n');
            }
            out.append("  note ").append(plan.variants.note()).append('\n');
        }
        return out.toString();
    }

    /**
     * A panda look is shown under whichever genotype was added first, which follows {@code Map.of} iteration order and
     * changes between runs, so looks are compared by the look itself, in a fixed order.
     */
    private static String variant(VariantOdds.Kind kind, String variant) {
        return kind == VariantOdds.Kind.LOOK ? VariantOdds.pandaLook(variant) : variant;
    }

    /** Hex keeps every bit and reads the same on every JDK, unlike {@code Double.toString} before JDK 19. */
    private static String d(double value) {
        return Double.toHexString(value);
    }

    private static String d(double[] values) {
        StringBuilder out = new StringBuilder("[");
        for (double value : values) out.append(out.length() > 1 ? "," : "").append(d(value));
        return out.append(']').toString();
    }

    String bestPairs() {
        Kinship kinship = new Kinship(records);
        List<AnimalRecord> all = new ArrayList<>(records.values());
        all.sort(java.util.Comparator.comparing(AnimalRecord::id));
        StringBuilder out = new StringBuilder();
        for (BestPairs.Herd herd : BestPairs.Herd.values()) {
            for (BestPairs.Rank rank : herd.ranks()) {
                BestPairs.Options options = new BestPairs.Options(herd, rank, BestPairs.Relatives.ALLOW, BestPairs.Owners.ANY, null);
                BestPairs.Outcome outcome = BestPairs.rank(all, options, kinship, 20, BreedingRules.server());
                out.append("best ").append(herd).append(' ').append(rank).append(" candidates=").append(outcome.candidates())
                        .append(" considered=").append(outcome.pairsConsidered()).append('\n');
                for (BestPairs.Ranked ranked : outcome.pairs())
                    out.append("  ").append(ranked.first().name()).append('+').append(ranked.second().name()).append(' ')
                            .append(d(ranked.score())).append(' ').append(d(ranked.inbreeding())).append('\n');
            }
        }
        return out.toString();
    }
}

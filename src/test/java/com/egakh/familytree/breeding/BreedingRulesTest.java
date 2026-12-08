package com.egakh.familytree.breeding;

import com.egakh.familytree.api.BreedingRuleProvider;
import com.egakh.familytree.api.BreedingRuleRegistry;
import com.egakh.familytree.api.OffspringVariants;
import com.egakh.familytree.api.StatRule;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.HorseStats;
import com.egakh.familytree.util.HorseStatUnits.Stat;
import com.egakh.familytree.util.Kinship;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class BreedingRulesTest {
    private final Map<UUID, AnimalRecord> records = new HashMap<>();
    private final List<String> registered = new ArrayList<>();

    @AfterEach
    void clearRules() {
        registered.forEach(BreedingRuleRegistry::unregister);
        DataRules.setServer(DataRules.EMPTY);
        DataRules.clearSynced();
    }

    private AnimalRecord animal(String species, String variant, HorseStats stats) {
        AnimalRecord record = new AnimalRecord(UUID.randomUUID(), species, "Pet" + records.size(), false, null, null, 0, 0,
                false, null, null, null, null, variant, null, null);
        if (stats != null) record.setHorseStats(stats);
        records.put(record.id(), record);
        return record;
    }

    private BreedingPlan plan(String species, String a, String b) {
        return plan(animal(species, a, null), animal(species, b, null));
    }

    private BreedingPlan plan(AnimalRecord a, AnimalRecord b) {
        return new BreedingPlan(a, b, new Kinship(records), BreedingRules.server());
    }

    private void register(String id, int priority, BreedingRuleProvider provider) {
        registered.add(id);
        BreedingRuleRegistry.register(id, priority, provider);
    }

    private static BreedingRuleProvider variants(String species, Supplier<OffspringVariants> answer) {
        return new BreedingRuleProvider() {
            @Override public OffspringVariants variants(String asked, String a, String b) {
                return asked.equals(species) ? answer.get() : null;
            }
        };
    }

    private static BreedingRuleProvider stats(String species, StatRule rule) {
        return new BreedingRuleProvider() {
            @Override public StatRule stat(String asked, String stat) {
                return asked.equals(species) && stat.equals("speed") ? rule : null;
            }
        };
    }

    private static Map<String, Double> odds(BreedingPlan plan) {
        Map<String, Double> odds = new LinkedHashMap<>();
        for (VariantOdds.Chance chance : plan.variants.groups().get(0).chances()) odds.put(chance.variant(), chance.probability());
        return odds;
    }

    private static Map<String, Double> weights(Object... pairs) {
        Map<String, Double> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], (Double) pairs[i + 1]);
        return map;
    }

    @Test
    void providerOddsReplaceTheBuiltInOddsAndAreNormalized() {
        register("test:moths", 0, variants("examplemod:moth", () -> new OffspringVariants(weights("pink", 6.0, "red", 2.0), 2.0)));
        BreedingPlan plan = plan("examplemod:moth", "red", "white");
        assertEquals(VariantOdds.Note.RULE, plan.variants.note());
        VariantOdds.Group group = plan.variants.groups().get(0);
        assertEquals(VariantOdds.Kind.VARIANT, group.kind());
        assertFalse(group.biome());
        assertEquals(Map.of("pink", 0.6, "red", 0.2), odds(plan));
        assertEquals(List.of("pink", "red"), new ArrayList<>(odds(plan).keySet()));
        assertEquals(0.2, group.unpredictable(), 1e-15);
        assertEquals(1, group.unpredictable() + odds(plan).values().stream().mapToDouble(Double::doubleValue).sum(), 1e-12);
    }

    @Test
    void sheepRulesKeepWoolLabels() {
        register("test:sheep", 0, variants("minecraft:sheep", () -> OffspringVariants.of(Map.of("pink", 1.0))));
        BreedingPlan plan = plan("minecraft:sheep", "red", "blue");
        assertEquals(VariantOdds.Kind.WOOL, plan.variants.groups().get(0).kind());
        assertEquals(Map.of("pink", 1.0), odds(plan));
    }

    @Test
    void frogsStayUnpredictedWithoutARule() {
        register("test:moths", 0, variants("examplemod:moth", () -> OffspringVariants.of(Map.of("red", 1.0))));
        BreedingPlan plan = plan("minecraft:frog", "minecraft:warm", "minecraft:cold");
        assertEquals(VariantOdds.Note.FROG_BIOME, plan.variants.note());
        assertTrue(plan.variants.groups().isEmpty());
    }

    @Test
    void aFrogRuleFromAProviderIsShown() {
        register("test:frogs", 0, new BreedingRuleProvider() {
            @Override public OffspringVariants variants(String species, String a, String b) {
                if (!species.equals("minecraft:frog")) return null;
                return new OffspringVariants(weights(a, 1.0, b, 1.0), 2.0);
            }
        });
        BreedingPlan plan = plan("minecraft:frog", "minecraft:warm", "minecraft:cold");
        assertEquals(VariantOdds.Note.RULE, plan.variants.note());
        assertEquals(Map.of("minecraft:cold", 0.25, "minecraft:warm", 0.25), odds(plan));
        assertEquals(0.5, plan.variants.groups().get(0).unpredictable());
    }

    @Test
    void higherPriorityWinsAndEqualPrioritiesFollowTheirIds() {
        register("test:b-low", 1, variants("minecraft:axolotl", () -> OffspringVariants.of(Map.of("low", 1.0))));
        register("test:z-high", 5, variants("minecraft:axolotl", () -> OffspringVariants.of(Map.of("high", 1.0))));
        assertEquals(Map.of("high", 1.0), odds(plan("minecraft:axolotl", "lucy", "wild")));

        register("test:a-high", 5, variants("minecraft:axolotl", () -> OffspringVariants.of(Map.of("first", 1.0))));
        assertEquals(Map.of("first", 1.0), odds(plan("minecraft:axolotl", "lucy", "wild")));
        assertEquals(List.of("test:a-high", "test:z-high", "test:b-low"),
                BreedingRuleRegistry.registrations().stream().map(BreedingRuleRegistry.Registration::id).filter(registered::contains).toList());

        register("test:z-high", 5, variants("minecraft:axolotl", () -> OffspringVariants.of(Map.of("replaced", 1.0))));
        assertEquals(1, BreedingRuleRegistry.registrations().stream().filter(r -> r.id().equals("test:z-high")).count());
    }

    @Test
    void dataPackRulesComeBeforeProviders() {
        register("test:top", Integer.MAX_VALUE, variants("minecraft:axolotl", () -> OffspringVariants.of(Map.of("provider", 1.0))));
        DataRules.setServer(DataRules.of(List.of(DataRules.parse("pack:axolotls", JsonParser.parseString(
                "{\"species\":\"axolotl\",\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"pack\":1}}]}")))));
        assertEquals(Map.of("pack", 1.0), odds(plan("minecraft:axolotl", "lucy", "wild")));
    }

    @Test
    void aProviderThatThrowsIsSkipped() {
        register("test:a-throws", 10, variants("minecraft:axolotl", () -> { throw new IllegalStateException("broken"); }));
        register("test:b-linkage", 9, variants("minecraft:axolotl", () -> { throw new NoClassDefFoundError("missing/Dependency"); }));
        register("test:c-assert", 8, variants("minecraft:axolotl", () -> { throw new AssertionError("bug"); }));
        register("test:d-overflow", 7, new BreedingRuleProvider() {
            @Override public OffspringVariants variants(String species, String a, String b) {
                return variants(species, a, b);
            }
        });
        register("test:e-works", 1, variants("minecraft:axolotl", () -> OffspringVariants.of(Map.of("gold", 1.0))));
        assertEquals(Map.of("gold", 1.0), assertDoesNotThrow(() -> odds(plan("minecraft:axolotl", "lucy", "wild"))));
    }

    @Test
    void aProviderThatThrowsFallsBackToTheBuiltInOdds() {
        register("test:throws", 0, new BreedingRuleProvider() {
            @Override public OffspringVariants variants(String species, String a, String b) { throw new RuntimeException("broken"); }
            @Override public StatRule stat(String species, String stat) { throw new RuntimeException("broken"); }
        });
        BreedingPlan ruled = plan("minecraft:axolotl", "lucy", "wild");
        assertEquals(VariantOdds.forPair("minecraft:axolotl", "minecraft:axolotl", "lucy", "wild"), ruled.variants);
        HorseStats stats = new HorseStats(0.2, 0.7, 25.0, null);
        BreedingPlan horses = plan(animal("minecraft:horse", "black/none", stats), animal("minecraft:horse", "white/none", stats));
        assertFalse(horses.ruledStats);
        assertEquals(3, horses.stats.size());
    }

    @Test
    void unusableProbabilitiesAreRejected() {
        Map<String, Double> withNullKey = new HashMap<>();
        withNullKey.put(null, 1.0);
        Map<String, Double> withNullWeight = new HashMap<>();
        withNullWeight.put("red", null);
        Map<String, Double> tooMany = new LinkedHashMap<>();
        for (int i = 0; i <= DataRules.MAX_OUTCOMES; i++) tooMany.put("v" + i, 1.0);
        List<OffspringVariants> bad = List.of(
                OffspringVariants.of(Map.of("red", Double.NaN)),
                OffspringVariants.of(Map.of("red", -0.5, "blue", 1.5)),
                OffspringVariants.of(Map.of("red", Double.POSITIVE_INFINITY)),
                OffspringVariants.of(Map.of("red", 0.0)),
                OffspringVariants.of(Map.of()),
                OffspringVariants.of(Map.of(" ", 1.0)),
                OffspringVariants.of(Map.of("red", Double.MAX_VALUE, "blue", Double.MAX_VALUE)),
                OffspringVariants.of(null),
                OffspringVariants.of(withNullKey),
                OffspringVariants.of(withNullWeight),
                OffspringVariants.of(tooMany),
                new OffspringVariants(Map.of("red", 1.0), Double.NaN),
                new OffspringVariants(Map.of("red", 1.0), -1));
        VariantOdds.Result builtIn = VariantOdds.forPair("minecraft:axolotl", "minecraft:axolotl", "lucy", "wild");
        for (OffspringVariants answer : bad) {
            register("test:bad", 0, variants("minecraft:axolotl", () -> answer));
            assertEquals(builtIn, plan("minecraft:axolotl", "lucy", "wild").variants, String.valueOf(answer));
        }
    }

    @Test
    void unusableStatRulesAreRejected() {
        HorseStats stats = new HorseStats(0.2, 0.7, 25.0, null);
        AnimalRecord a = animal("minecraft:horse", "black/none", stats), b = animal("minecraft:horse", "white/none", stats);
        BreedingPlan vanilla = plan(a, b);
        for (StatRule rule : List.of(StatRule.uniform(0.3, 0.3), StatRule.inherit(0.4, 0.1), StatRule.uniform(Double.NaN, 1),
                StatRule.inherit(0, Double.POSITIVE_INFINITY), new StatRule(null, 0, 1), StatRule.uniform(-Double.MAX_VALUE, Double.MAX_VALUE))) {
            register("test:bad-stats", 0, stats("minecraft:horse", rule));
            BreedingPlan plan = plan(a, b);
            assertFalse(plan.ruledStats, rule.toString());
            assertArrayEquals(vanilla.stats.get(0).bars(), plan.stats.get(0).bars(), rule.toString());
            assertEquals(vanilla.stats.get(0).mean(), plan.stats.get(0).mean(), rule.toString());
        }
    }

    @Test
    void anInheritRuleWithMinecraftsBoundsMatchesTheBuiltInForecast() {
        HorseStats first = new HorseStats(0.2251, 0.712, 24.0, null), second = new HorseStats(0.3011, 0.95, 29.0, null);
        AnimalRecord a = animal("minecraft:horse", "black/none", first), b = animal("minecraft:horse", "white/none", second);
        BreedingPlan vanilla = plan(a, b);
        register("test:same", 0, stats("minecraft:horse", StatRule.inherit(OffspringStats.Attribute.SPEED.min, OffspringStats.Attribute.SPEED.max)));
        BreedingPlan ruled = plan(a, b);
        assertTrue(ruled.ruledStats);
        BreedingPlan.StatForecast expected = vanilla.stats.get(0), actual = ruled.stats.get(0);
        assertEquals(Stat.SPEED, actual.stat());
        assertEquals(expected.lowest(), actual.lowest());
        assertEquals(expected.likelyLow(), actual.likelyLow());
        assertEquals(expected.highest(), actual.highest());
        assertEquals(expected.mean(), actual.mean());
        assertEquals(expected.chanceAboveBoth(), actual.chanceAboveBoth());
        assertArrayEquals(expected.bars(), actual.bars());
    }

    @Test
    void aModdedHorseGetsForecastsOnlyForStatsWithARule() {
        register("test:unicorn", 0, stats("examplemod:unicorn", StatRule.uniform(0.2, 0.4)));
        AnimalRecord a = animal("examplemod:unicorn", null, new HorseStats(0.25, 0.8, 30.0, null));
        AnimalRecord b = animal("examplemod:unicorn", null, new HorseStats(0.35, 0.9, 30.0, null));
        BreedingPlan plan = plan(a, b);
        assertTrue(plan.ruledStats);
        assertEquals(1, plan.stats.size());
        BreedingPlan.StatForecast speed = plan.stats.get(0);
        assertEquals(Stat.SPEED, speed.stat());
        assertEquals(Stat.SPEED.toPlayerUnits(0.2), speed.lowest(), 1e-12);
        assertEquals(Stat.SPEED.toPlayerUnits(0.4), speed.highest(), 1e-12);
        assertEquals(speed.lowest(), speed.likelyLow());
        assertEquals(speed.highest(), speed.likelyHigh());
        assertEquals(0.25, speed.chanceAboveBoth(), 1e-12);
        assertEquals(1, java.util.Arrays.stream(speed.bars()).sum(), 1e-12);
        assertEquals(VariantOdds.Note.MODDED, plan.variants.note());
    }

    @Test
    void aModdedAnimalWithoutRecordedStatsGetsNoStatMessages() {
        register("test:moth-stats", 0, stats("examplemod:moth", StatRule.uniform(0.2, 0.4)));
        BreedingPlan plan = plan("examplemod:moth", "red", "white");
        assertTrue(plan.stats.isEmpty());
        assertTrue(plan.missingStats.isEmpty());
        assertFalse(plan.ruledStats);
    }

    @Test
    void bestPairsRankByTheRulesExpectedValue() {
        HorseStats slow = new HorseStats(0.12, 0.5, 20.0, null), fast = new HorseStats(0.33, 0.9, 29.0, null);
        List<AnimalRecord> herd = List.of(animal("minecraft:horse", null, slow), animal("minecraft:horse", null, slow),
                animal("minecraft:horse", null, fast));
        BestPairs.Options options = new BestPairs.Options(BestPairs.Herd.HORSE, BestPairs.Rank.SPEED,
                BestPairs.Relatives.ALLOW, BestPairs.Owners.ANY, null);
        BestPairs.Outcome vanilla = BestPairs.rank(herd, options, new Kinship(records), 10, BreedingRules.server());
        assertTrue(vanilla.pairs().get(0).score() > vanilla.pairs().get(2).score());

        register("test:flat", 0, stats("minecraft:horse", StatRule.uniform(0.1, 0.3)));
        BestPairs.Outcome ruled = BestPairs.rank(herd, options, new Kinship(records), 10, BreedingRules.server());
        for (BestPairs.Ranked pair : ruled.pairs()) assertEquals(0.2, pair.score(), 1e-12);
    }

    @Test
    void rulesAreAskedOnlyForParentsOfTheSameSpecies() {
        List<String> asked = new ArrayList<>();
        register("test:spy", 0, new BreedingRuleProvider() {
            @Override public OffspringVariants variants(String species, String a, String b) {
                asked.add(species);
                return null;
            }
        });
        plan(animal("minecraft:llama", "brown", null), animal("minecraft:trader_llama", "gray", null));
        plan(animal("minecraft:horse", "black/none", null), animal("minecraft:donkey", null, null));
        assertTrue(asked.isEmpty());
        plan("minecraft:llama", "brown", "gray");
        assertEquals(List.of("minecraft:llama"), asked);
    }

    private static final String SHEEP_RULE = "{\"species\":\"sheep\",\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"%s\":1}}]}";

    private static DataRules sheepRule(String wool) {
        return DataRules.of(List.of(DataRules.parse("pack:sheep", JsonParser.parseString(String.format(SHEEP_RULE, wool)))));
    }

    private static Map<String, Double> sheepOdds(BreedingRules rules) {
        return weightsOf(rules.variants("minecraft:sheep", "red", "white"));
    }

    private static Map<String, Double> weightsOf(VariantOdds.Result result) {
        if (result == null) return null;
        Map<String, Double> odds = new LinkedHashMap<>();
        for (VariantOdds.Chance chance : result.groups().get(0).chances()) odds.put(chance.variant(), chance.probability());
        return odds;
    }

    @Test
    void serverCallersUseTheServersRulesAndScreensUseTheSyncedCopy() {
        DataRules.setServer(sheepRule("reloaded"));
        assertEquals(Map.of("reloaded", 1.0), sheepOdds(BreedingRules.server()));
        assertNull(sheepOdds(BreedingRules.client()), "a client without a synced copy has no data pack rules");

        DataRules.setSynced(sheepRule("synced"));
        assertEquals(Map.of("reloaded", 1.0), sheepOdds(BreedingRules.server()), "a stale synced copy never reaches commands");
        assertEquals(Map.of("synced", 1.0), sheepOdds(BreedingRules.client()));

        DataRules.clearSynced();
        assertNull(sheepOdds(BreedingRules.client()));

        register("test:sheep", 0, variants("minecraft:sheep", () -> OffspringVariants.of(Map.of("provider", 1.0))));
        assertEquals(Map.of("provider", 1.0), sheepOdds(BreedingRules.client()));
        assertEquals(Map.of("reloaded", 1.0), sheepOdds(BreedingRules.server()));
    }

    private static BreedingRuleProvider speedFor(Map<String, StatRule> bySpecies) {
        return new BreedingRuleProvider() {
            @Override public StatRule stat(String species, String stat) {
                return stat.equals("speed") ? bySpecies.get(species) : null;
            }
        };
    }

    @Test
    void aLlamaAndTraderLlamaUseAStatRuleOnlyWhenBothSpeciesShareIt() {
        HorseStats stats = new HorseStats(0.2, 0.5, 20.0, 3);
        AnimalRecord llama = animal("minecraft:llama", "brown", stats), trader = animal("minecraft:trader_llama", "gray", stats);
        AnimalRecord otherLlama = animal("minecraft:llama", "white", stats);
        StatRule fast = StatRule.uniform(0.3, 0.5);

        register("test:llamas", 0, speedFor(Map.of("minecraft:llama", fast)));
        assertFalse(plan(llama, trader).ruledStats, "the foal may be a trader llama, which has no rule");
        assertTrue(plan(llama, otherLlama).ruledStats);
        assertEquals(Map.of(), BestPairs.statRules(llama, trader, BreedingRules.server()));
        assertEquals(Map.of(Stat.SPEED, fast), BestPairs.statRules(llama, otherLlama, BreedingRules.server()));

        register("test:llamas", 0, speedFor(Map.of("minecraft:llama", fast, "minecraft:trader_llama", StatRule.uniform(0.3, 0.6))));
        assertFalse(plan(llama, trader).ruledStats, "different rules for the two species");

        register("test:llamas", 0, speedFor(Map.of("minecraft:llama", fast, "minecraft:trader_llama", StatRule.uniform(0.3, 0.5))));
        BreedingPlan mixed = plan(llama, trader);
        assertTrue(mixed.ruledStats);
        assertEquals(Map.of(Stat.SPEED, fast), BestPairs.statRules(llama, trader, BreedingRules.server()));
        assertEquals(Stat.SPEED.toPlayerUnits(0.4), mixed.stats.stream().filter(s -> s.stat() == Stat.SPEED).findFirst().orElseThrow().mean(), 1e-12);
    }

    @Test
    void bestPairsScoreEachLlamaPairWithTheRuleItsFoalGets() {
        HorseStats stats = new HorseStats(0.2, 0.5, 20.0, 3);
        AnimalRecord llama = animal("minecraft:llama", "brown", stats), otherLlama = animal("minecraft:llama", "white", stats);
        AnimalRecord trader = animal("minecraft:trader_llama", "gray", stats);
        register("test:llamas", 0, new BreedingRuleProvider() {
            @Override public StatRule stat(String species, String stat) {
                return species.equals("minecraft:llama") && stat.equals("health") ? StatRule.uniform(40, 50) : null;
            }
        });
        BestPairs.Options options = new BestPairs.Options(BestPairs.Herd.LLAMA, BestPairs.Rank.HEALTH,
                BestPairs.Relatives.ALLOW, BestPairs.Owners.ANY, null);
        BestPairs.Outcome outcome = BestPairs.rank(List.of(llama, otherLlama, trader), options, new Kinship(records), 10,
                BreedingRules.server());
        double vanilla = BestPairs.score(stats, stats, BestPairs.Rank.HEALTH, BestPairs.Herd.LLAMA, Map.of());
        for (BestPairs.Ranked pair : outcome.pairs()) {
            boolean bothLlamas = pair.first().speciesId().equals("minecraft:llama") && pair.second().speciesId().equals("minecraft:llama");
            assertEquals(bothLlamas ? 45 : vanilla, pair.score(), 1e-12, pair.first().name() + " + " + pair.second().name());
            assertEquals(plan(pair.first(), pair.second()).ruledStats, bothLlamas);
        }
        assertEquals(3, outcome.pairs().size());
    }

    @Test
    void statRulesNeedNonNegativeBoundsThatAddUpFinitely() {
        assertTrue(StatRule.uniform(0, 1).valid());
        assertTrue(StatRule.inherit(0.1, 0.4).valid());
        assertFalse(StatRule.uniform(-0.1, 1).valid());
        assertFalse(StatRule.uniform(-1, -0.5).valid());
        assertFalse(StatRule.inherit(0, Double.MAX_VALUE).valid());
        assertFalse(StatRule.inherit(Double.MAX_VALUE * 0.6, Double.MAX_VALUE * 0.9).valid());
        assertTrue(StatRule.uniform(0, Double.MAX_VALUE / 4).valid());
        assertFalse(StatRule.uniform(1, 1).valid());
        assertFalse(new StatRule(null, 0, 1).valid());
    }

    @Test
    void aUniformRuleKeepsTheBetterParentsPlaceOutsideItsRange() {
        AnimalRecord a = animal("minecraft:horse", "black/none", new HorseStats(0.3, 0.7, 25.0, null));
        AnimalRecord b = animal("minecraft:horse", "white/none", new HorseStats(0.32, 0.7, 25.0, null));
        register("test:slow", 0, stats("minecraft:horse", StatRule.uniform(0.1, 0.2)));
        BreedingPlan.StatForecast speed = plan(a, b).stats.get(0);
        assertEquals(Stat.SPEED, speed.stat());
        assertEquals(2.2, speed.betterParentAt(), 1e-9);
        assertEquals(0, speed.chanceAboveBoth());
        assertEquals(Stat.SPEED.toPlayerUnits(0.15), speed.mean(), 1e-12);
    }
}

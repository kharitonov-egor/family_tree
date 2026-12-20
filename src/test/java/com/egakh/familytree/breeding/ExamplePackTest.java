package com.egakh.familytree.breeding;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.util.Kinship;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Checks the data pack in {@code examples/} against the breeding code of the mod it describes. */
class ExamplePackTest {
    private static final String MOOBLOOM = "wilderwild:moobloom";
    private static final String PACK = "wilder-wild-breeding-rules/";
    private static final String RULE_FILE = "data/familytree_wilder_wild/familytree/breeding_rules/mooblooms.json";
    /** Every moobloom variant in Wilder Wild 4.3.3 and the dye its flower crafts into. */
    private static final Map<String, String> FLOWER_DYES = new TreeMap<>(Map.ofEntries(
            Map.entry("allium", "magenta"), Map.entry("azure_bluet", "light_gray"), Map.entry("blue_orchid", "light_blue"),
            Map.entry("carnation", "magenta"), Map.entry("cornflower", "blue"), Map.entry("dandelion", "yellow"),
            Map.entry("lily_of_the_valley", "white"), Map.entry("marigold", "orange"), Map.entry("orange_tulip", "orange"),
            Map.entry("oxeye_daisy", "light_gray"), Map.entry("pasqueflower", "purple"), Map.entry("pink_tulip", "pink"),
            Map.entry("poppy", "red"), Map.entry("red_tulip", "red"), Map.entry("white_tulip", "light_gray")));

    @Test
    void moobloomOddsMatchWilderWildForEveryPair() throws Exception {
        DataRules.Rule rule = moobloomRule();
        assertEquals(List.of(MOOBLOOM), rule.species());
        BreedingRules rules = BreedingRules.of(DataRules.of(List.of(rule)), List.of());
        for (String a : FLOWER_DYES.keySet())
            for (String b : FLOWER_DYES.keySet()) {
                VariantOdds.Result planned = plan(a, b, rules);
                assertEquals(VariantOdds.Note.RULE, planned.note(), a + " and " + b);
                assertEquals(1, planned.groups().size(), a + " and " + b);
                assertEquals(0, planned.groups().get(0).unpredictable(), a + " and " + b);
                Map<String, Double> odds = new TreeMap<>();
                for (VariantOdds.Chance chance : planned.groups().get(0).chances()) odds.put(chance.variant(), chance.probability());
                assertEquals(wilderWildCalves(a, b), odds, a + " and " + b);
            }
    }

    @Test
    void withoutThePackTheModGivesTheSameOddsForEveryPair() throws Exception {
        BreedingRules pack = BreedingRules.of(DataRules.of(List.of(moobloomRule())), List.of());
        for (String a : FLOWER_DYES.keySet())
            for (String b : FLOWER_DYES.keySet()) {
                VariantOdds.Result builtIn = plan(a, b, BreedingRules.NONE);
                assertEquals(VariantOdds.Note.NONE, builtIn.note(), a + " and " + b);
                assertEquals(1, builtIn.groups().size(), a + " and " + b);
                assertEquals(0, builtIn.groups().get(0).unpredictable(), a + " and " + b);
                assertEquals(plan(a, b, pack).groups().get(0).chances(), builtIn.groups().get(0).chances(), a + " and " + b);
            }
    }

    @Test
    void aFlowerFromAnotherPackGetsOneParentsFlower() {
        VariantOdds.Result planned = VariantOdds.forPair(MOOBLOOM, MOOBLOOM, "wilderwild:poppy", "morepack:sunflower");
        assertEquals(VariantOdds.Note.NONE, planned.note());
        assertEquals(List.of(new VariantOdds.Chance("morepack:sunflower", 0.5), new VariantOdds.Chance("wilderwild:poppy", 0.5)),
                planned.groups().get(0).chances());
    }

    @Test
    void theModDoesNotBundleThePack() throws Exception {
        assertNull(ExamplePackTest.class.getResource("/" + RULE_FILE));
        for (String file : List.of("pack.mcmeta", RULE_FILE))
            assertEquals(1, Collections.list(ExamplePackTest.class.getClassLoader().getResources(PACK + file)).size(),
                    file + " should be in the test resources only");
    }

    @Test
    void thePackLoadsFrom26_1To26_3() throws Exception {
        var pack = json("pack.mcmeta").getAsJsonObject("pack");
        assertFalse(pack.get("description").getAsString().isEmpty());
        assertEquals(101, pack.get("min_format").getAsInt());
        assertEquals(121, pack.get("max_format").getAsInt());
    }

    /**
     * {@code FlowerCow.getOffspringVariant}: two flowers whose dyes mix give a random one of the variants whose flower
     * crafts into the mixed dye. Any other pair gives either parent's variant.
     */
    private static Map<String, Double> wilderWildCalves(String a, String b) {
        String dyeA = FLOWER_DYES.get(a), dyeB = FLOWER_DYES.get(b);
        String mixed = dyeA.equals(dyeB) ? null : VariantOdds.mixedWool(dyeA, dyeB);
        List<String> calves = FLOWER_DYES.keySet().stream().filter(flower -> FLOWER_DYES.get(flower).equals(mixed)).toList();
        if (calves.isEmpty()) calves = List.of(a, b);
        Map<String, Double> odds = new TreeMap<>();
        for (String calf : calves) odds.merge("wilderwild:" + calf, 1.0 / calves.size(), Double::sum);
        return odds;
    }

    private static VariantOdds.Result plan(String a, String b, BreedingRules rules) {
        Map<UUID, AnimalRecord> records = new HashMap<>();
        AnimalRecord first = moobloom(a, records), second = moobloom(b, records);
        return new BreedingPlan(first, second, new Kinship(records), rules).variants;
    }

    private static AnimalRecord moobloom(String flower, Map<UUID, AnimalRecord> records) {
        AnimalRecord record = new AnimalRecord(UUID.randomUUID(), MOOBLOOM, flower, false, null, null, 0, 0,
                false, null, null, null, null, "wilderwild:" + flower, null, null);
        records.put(record.id(), record);
        return record;
    }

    private static DataRules.Rule moobloomRule() throws Exception {
        return DataRules.parse("familytree_wilder_wild:mooblooms", json(RULE_FILE));
    }

    private static JsonObject json(String name) throws Exception {
        try (var file = ExamplePackTest.class.getClassLoader().getResourceAsStream(PACK + name)) {
            assertNotNull(file, "The examples folder is not on the test classpath");
            return JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}

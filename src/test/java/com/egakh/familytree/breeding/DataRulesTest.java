package com.egakh.familytree.breeding;

import com.egakh.familytree.api.OffspringVariants;
import com.egakh.familytree.api.StatRule;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DataRulesTest {
    private static final String MOTHS = """
            {
              "species": ["examplemod:moth", "examplemod:luna_moth"],
              "description": "Moth wing colors",
              "variants": [
                {"parents": ["red", "white"], "offspring": {"pink": 1}},
                {"parents": ["red", "*"], "offspring": {"$parents": 3, "red": 1}},
                {"parents": ["*", "*"], "offspring": {"$parents": 19, "$other": 1}}
              ],
              "stats": {
                "speed": {"type": "inherit", "min": 0.1, "max": 0.4},
                "health": {"type": "uniform", "min": 8, "max": 12}
              }
            }
            """;

    private static DataRules.Rule parse(String id, String json) {
        return DataRules.parse(id, JsonParser.parseString(json));
    }

    private static String problem(String json) {
        return assertThrows(IllegalArgumentException.class, () -> parse("test:bad", json)).getMessage();
    }

    @Test
    void theMostSpecificCaseWinsInEitherParentOrder() {
        DataRules rules = DataRules.of(List.of(parse("examplemod:moths", MOTHS)));
        assertEquals(Map.of("pink", 1.0), rules.variants("examplemod:moth", "white", "red").weights());
        assertEquals(Map.of("red", 2.5, "blue", 1.5), rules.variants("examplemod:luna_moth", "blue", "red").weights());
        OffspringVariants any = rules.variants("examplemod:moth", "blue", "green");
        assertEquals(Map.of("blue", 9.5, "green", 9.5), any.weights());
        assertEquals(1.0, any.unpredictable());
        assertEquals(Map.of("blue", 19.0), rules.variants("examplemod:moth", "blue", "blue").weights());
        assertNull(rules.variants("examplemod:moth", null, "red"));
        assertNull(rules.variants("examplemod:beetle", "red", "white"));
    }

    @Test
    void statsAreReadInMinecraftUnits() {
        DataRules rules = DataRules.of(List.of(parse("examplemod:moths", MOTHS)));
        assertEquals(StatRule.inherit(0.1, 0.4), rules.stat("examplemod:moth", "speed"));
        assertEquals(StatRule.uniform(8, 12), rules.stat("examplemod:moth", "health"));
        assertNull(rules.stat("examplemod:moth", "jump"));
        assertNull(rules.stat("examplemod:moth", "strength"));
    }

    @Test
    void higherPriorityFilesWinAndTiesFollowTheFileId() {
        String low = "{\"species\":\"axolotl\",\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"low\":1}}]}";
        String high = "{\"species\":\"minecraft:axolotl\",\"priority\":3,\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"high\":1}}]}";
        String alsoLow = "{\"species\":\"axolotl\",\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"also\":1}}]}";
        DataRules rules = DataRules.of(List.of(parse("b:low", low), parse("a:high", high)));
        assertEquals(Map.of("high", 1.0), rules.variants("minecraft:axolotl", "lucy", "wild").weights());
        DataRules tied = DataRules.of(List.of(parse("b:low", low), parse("a:also", alsoLow)));
        assertEquals(Map.of("also", 1.0), tied.variants("minecraft:axolotl", "lucy", "wild").weights());
    }

    @Test
    void aLaterFileFillsInStatsTheFirstLeavesOut() {
        String speed = "{\"species\":\"examplemod:unicorn\",\"priority\":1,\"stats\":{\"speed\":{\"type\":\"uniform\",\"min\":0.2,\"max\":0.3}}}";
        String both = "{\"species\":\"examplemod:unicorn\",\"stats\":{\"speed\":{\"type\":\"uniform\",\"min\":0,\"max\":1},"
                + "\"jump\":{\"type\":\"inherit\",\"min\":0.4,\"max\":1.2}}}";
        DataRules rules = DataRules.of(List.of(parse("a:both", both), parse("b:speed", speed)));
        assertEquals(StatRule.uniform(0.2, 0.3), rules.stat("examplemod:unicorn", "speed"));
        assertEquals(StatRule.inherit(0.4, 1.2), rules.stat("examplemod:unicorn", "jump"));
    }

    @Test
    void theClientCopyGivesTheSameAnswers() {
        DataRules rules = DataRules.of(List.of(parse("examplemod:moths", MOTHS),
                parse("pack:sheep", "{\"species\":\"sheep\",\"variants\":[{\"parents\":[\"red\",\"blue\"],\"offspring\":{\"magenta\":1}}]}")));
        DataRules copy = DataRules.fromSyncJson(rules.toSyncJson());
        assertEquals(rules.toSyncJson(), copy.toSyncJson());
        assertEquals(rules.variants("examplemod:moth", "red", "blue"), copy.variants("examplemod:moth", "red", "blue"));
        assertEquals(rules.variants("minecraft:sheep", "blue", "red"), copy.variants("minecraft:sheep", "blue", "red"));
        assertEquals(rules.stat("examplemod:moth", "speed"), copy.stat("examplemod:moth", "speed"));
        assertEquals("{\"rules\":[]}", DataRules.EMPTY.toSyncJson());
    }

    @Test
    void anUnreadableClientCopyMeansNoRules() {
        for (String text : List.of("", "[]", "{\"rules\":5}", "{\"rules\":[{\"rule\":{}}]}", "{not json"))
            assertTrue(DataRules.fromSyncJson(text).isEmpty(), text);
        String oneBad = "{\"rules\":[{\"id\":\"a:bad\",\"rule\":{\"species\":\"sheep\"}},"
                + "{\"id\":\"a:good\",\"rule\":{\"species\":\"sheep\",\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"red\":1}}]}}]}";
        assertEquals(1, DataRules.fromSyncJson(oneBad).size());
    }

    @Test
    void badFilesNameTheProblem() {
        String variants = ",\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"red\":1}}]";
        assertTrue(problem("[]").contains("one JSON object"));
        assertTrue(problem("{\"variants\":[]}").contains("species is missing"));
        assertTrue(problem("{\"species\":\"Bad Name\"" + variants + "}").contains("not an entity ID"));
        assertTrue(problem("{\"species\":[]" + variants + "}").contains("species must be"));
        assertTrue(problem("{\"species\":\"sheep\",\"stat\":{}" + variants + "}").contains("unknown field \"stat\""));
        assertTrue(problem("{\"species\":\"sheep\"}").contains("no variants or stats"));
        assertTrue(problem("{\"species\":\"sheep\",\"priority\":1.5" + variants + "}").contains("whole number"));
        assertTrue(problem("{\"species\":\"sheep\",\"variants\":{}}").contains("variants must be a list"));
        assertTrue(problem("{\"species\":\"sheep\",\"variants\":[{\"parents\":[\"red\"],\"offspring\":{\"red\":1}}]}").contains("two variants"));
        assertTrue(problem("{\"species\":\"sheep\",\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"red\":-1}}]}").contains("0 or more"));
        assertTrue(problem("{\"species\":\"sheep\",\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"red\":0}}]}").contains("above 0"));
        assertTrue(problem("{\"species\":\"sheep\",\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"red\":\"lots\"}}]}").contains("must be a number"));
        assertTrue(problem("{\"species\":\"sheep\",\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"red\":NaN}}]}").contains("number"));
        assertTrue(problem("{\"species\":\"sheep\",\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"$biome\":1}}]}").contains("$parents and $other"));
        assertTrue(problem("{\"species\":\"sheep\",\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"*\":1}}]}").contains("can't use *"));
        assertTrue(problem("{\"species\":\"sheep\",\"variants\":[{\"parents\":[\"*\",\"*\"],\"odds\":{}}]}").contains("unknown field \"odds\""));
        assertTrue(problem("{\"species\":\"horse\",\"stats\":{\"strength\":{\"type\":\"uniform\",\"min\":1,\"max\":5}}}").contains("speed, jump, or health"));
        assertTrue(problem("{\"species\":\"horse\",\"stats\":{\"speed\":{\"type\":\"normal\",\"min\":0,\"max\":1}}}").contains("inherit or uniform"));
        assertTrue(problem("{\"species\":\"horse\",\"stats\":{\"speed\":{\"type\":\"uniform\",\"min\":1,\"max\":1}}}").contains("must be 0 or more and below"));
        assertTrue(problem("{\"species\":\"horse\",\"stats\":{\"speed\":{\"type\":\"uniform\",\"min\":0}}}").contains("stats.speed.max must be a number"));
    }

    private static String offspring(int named, String... special) {
        StringBuilder weights = new StringBuilder();
        for (int i = 0; i < named; i++) weights.append(weights.length() == 0 ? "" : ",").append("\"v").append(i).append("\":1");
        for (String key : special) weights.append(weights.length() == 0 ? "" : ",").append("\"").append(key).append("\":1");
        return "{\"species\":\"axolotl\",\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{" + weights + "}}]}";
    }

    @Test
    void parentsCountAsTwoOutcomesAndOtherAsNone() {
        assertDoesNotThrow(() -> parse("test:full", offspring(DataRules.MAX_OUTCOMES)));
        assertTrue(problem(offspring(DataRules.MAX_OUTCOMES + 1)).contains("at most " + DataRules.MAX_OUTCOMES));
        assertTrue(problem(offspring(DataRules.MAX_OUTCOMES - 1, "$parents")).contains("counting $parents as two"));
        DataRules rules = DataRules.of(List.of(parse("test:parents", offspring(DataRules.MAX_OUTCOMES - 2, "$parents"))));
        assertEquals(DataRules.MAX_OUTCOMES, rules.variants("minecraft:axolotl", "lucy", "wild").weights().size());
        DataRules other = DataRules.of(List.of(parse("test:other", offspring(DataRules.MAX_OUTCOMES, "$other"))));
        assertEquals(DataRules.MAX_OUTCOMES, other.variants("minecraft:axolotl", "lucy", "wild").weights().size());
        assertTrue(problem(offspring(DataRules.MAX_OUTCOMES - 1, "$parents", "$other")).contains("at most"));
        assertNotNull(VariantOdds.fromRule("minecraft:axolotl", rules.variants("minecraft:axolotl", "lucy", "wild")));
    }

    @Test
    void blankParentVariantsGetNoAnswer() {
        DataRules rules = DataRules.of(List.of(parse("examplemod:moths", MOTHS)));
        assertNull(rules.variants("examplemod:moth", "", "red"));
        assertNull(rules.variants("examplemod:moth", "blue", " "));
        assertNotNull(rules.variants("examplemod:moth", "blue", "red"));
    }

    @Test
    void statBoundsMustBeNonNegativeAndSmallEnoughToAdd() {
        assertTrue(problem("{\"species\":\"horse\",\"stats\":{\"speed\":{\"type\":\"uniform\",\"min\":-0.1,\"max\":1}}}")
                .contains("stats.speed.min must be 0 or more"));
        assertTrue(problem("{\"species\":\"horse\",\"stats\":{\"speed\":{\"type\":\"inherit\",\"min\":0,\"max\":1e308}}}")
                .contains("stats.speed.min"));
        assertDoesNotThrow(() -> parse("test:zero", "{\"species\":\"horse\",\"stats\":{\"speed\":{\"type\":\"uniform\",\"min\":0,\"max\":1}}}"));
    }

    @Test
    void aReloadSendsOnlyRulesThatChanged() {
        DataRules before = DataRules.of(List.of(parse("examplemod:moths", MOTHS)));
        DataRules unchanged = DataRules.of(List.of(parse("examplemod:moths", MOTHS)));
        DataRules changed = DataRules.of(List.of(parse("examplemod:moths", MOTHS), parse("test:small", offspring(1))));

        RuleSync.Step same = RuleSync.next(before, unchanged, null, json -> true);
        assertNull(same.json());
        assertSame(unchanged, same.sent());
        assertFalse(same.tooLarge());

        assertEquals(changed.toSyncJson(), RuleSync.next(before, changed, null, json -> true).json());
        assertEquals("{\"rules\":[]}", RuleSync.next(before, DataRules.of(List.of()), null, json -> true).json());
        assertEquals("{\"rules\":[]}", RuleSync.next(null, DataRules.of(List.of()), null, json -> true).json());
    }

    @Test
    void ruleSyncSendsTheRulesOnceAndClearsRulesThatNoLongerFit() {
        DataRules small = DataRules.of(List.of(parse("examplemod:moths", MOTHS)));
        DataRules large = DataRules.of(List.of(parse("examplemod:moths", MOTHS), parse("test:full", offspring(DataRules.MAX_OUTCOMES))));
        int limit = small.toSyncJson().length();

        RuleSync.Step first = RuleSync.next(null, small, null, json -> json.length() <= limit);
        assertEquals(small.toSyncJson(), first.json());
        assertSame(small, first.sent());
        assertFalse(first.tooLarge());
        assertNull(RuleSync.next(small, small, null, json -> true).json());

        RuleSync.Step cleared = RuleSync.next(small, large, null, json -> json.length() <= limit);
        assertEquals("{\"rules\":[]}", cleared.json());
        assertSame(DataRules.EMPTY, cleared.sent());
        assertTrue(cleared.tooLarge());

        RuleSync.Step again = RuleSync.next(cleared.sent(), large, large, json -> fail("a rule set known to be too large is encoded again"));
        assertNull(again.json());
        assertSame(DataRules.EMPTY, again.sent());
        assertTrue(again.tooLarge());

        RuleSync.Step neverSent = RuleSync.next(null, large, null, json -> json.length() <= limit);
        assertEquals("{\"rules\":[]}", neverSent.json(), "the client may hold rules from before Bukkit's /reload");
        assertSame(DataRules.EMPTY, neverSent.sent());

        RuleSync.Step back = RuleSync.next(DataRules.EMPTY, small, large, json -> json.length() <= limit);
        assertEquals(small.toSyncJson(), back.json());
        assertSame(small, back.sent());
    }
}

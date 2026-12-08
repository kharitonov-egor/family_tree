package com.egakh.familytree.breeding;

import com.egakh.familytree.api.BreedingRuleProvider;
import com.egakh.familytree.api.BreedingRuleRegistry;
import com.egakh.familytree.api.OffspringVariants;
import com.egakh.familytree.api.StatRule;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pins every number the planner gave for vanilla pairs before breeding rules existed. The hashes cover exact doubles,
 * so any change to a vanilla result fails here. On a mismatch the full text is written to the temp directory.
 */
class VanillaPlanGoldenTest {
    private static final String PLANS = "24de8dc8c7101a4ea18aa8d0743b8f1571aad06f4d55e520f8cff11d15808342";
    private static final String BEST_PAIRS = "3304e6e69637189a03a58661c3a782e288406936f7acafd8dfb290a468a117ed";

    @AfterEach
    void clearRules() {
        BreedingRuleRegistry.unregister("test:silent");
        BreedingRuleRegistry.unregister("test:elsewhere");
        DataRules.setServer(DataRules.EMPTY);
        DataRules.clearSynced();
    }

    @Test
    void vanillaPlansMatchTheResultsFromBeforeBreedingRules() throws Exception {
        assertPinned("no rules");
    }

    @Test
    void rulesForOtherSpeciesAndProvidersThatDeclineChangeNothing() throws Exception {
        BreedingRuleRegistry.register("test:silent", 100, new BreedingRuleProvider() {});
        BreedingRuleRegistry.register("test:elsewhere", -5, new BreedingRuleProvider() {
            @Override public OffspringVariants variants(String species, String a, String b) {
                return species.equals("othermod:beetle") ? OffspringVariants.of(Map.of("green", 1.0)) : null;
            }

            @Override public StatRule stat(String species, String stat) {
                return species.equals("othermod:beetle") ? StatRule.uniform(1, 2) : null;
            }
        });
        DataRules.setServer(DataRules.of(List.of(DataRules.parse("test:beetles", JsonParser.parseString(
                "{\"species\":\"othermod:beetle\",\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"$parents\":1}}],"
                        + "\"stats\":{\"speed\":{\"type\":\"uniform\",\"min\":0.1,\"max\":0.2}}}")))));
        assertPinned("unrelated rules");
    }

    private static void assertPinned(String label) throws Exception {
        PlanFingerprint fingerprint = PlanFingerprint.vanilla();
        String plans = fingerprint.plans(), best = fingerprint.bestPairs();
        if (!PLANS.equals(sha256(plans)) || !BEST_PAIRS.equals(sha256(best))) {
            Path dump = Path.of(System.getProperty("java.io.tmpdir"), "familytree-vanilla-plans.txt");
            Files.writeString(dump, plans + best);
            assertEquals(PLANS + " " + BEST_PAIRS, sha256(plans) + " " + sha256(best), label + ": vanilla planner output changed, see " + dump);
        }
    }

    private static String sha256(String text) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
    }
}

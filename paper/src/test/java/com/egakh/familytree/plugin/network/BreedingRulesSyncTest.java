package com.egakh.familytree.plugin.network;

import com.egakh.familytree.breeding.DataRules;
import com.egakh.familytree.breeding.RuleSync;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BreedingRulesSyncTest {
    private static final int SPIGOT_1_20_1 = 32766;

    private static DataRules rules(String description) {
        String json = "{\"species\":\"sheep\",\"description\":\"" + description + "\","
                + "\"variants\":[{\"parents\":[\"*\",\"*\"],\"offspring\":{\"pink\":1}}]}";
        return DataRules.of(List.of(DataRules.parse("plugin:sheep", JsonParser.parseString(json))));
    }

    @Test void rulesUnderTheCharacterLimitCanStillBeTooManyBytes() {
        String twoByteText = "é".repeat(20000);
        String json = rules(twoByteText).toSyncJson();
        assertTrue(json.length() < Payloads.BREEDING_RULES_CHARS);
        assertFalse(ClientBridge.fitsOneMessage(json, SPIGOT_1_20_1));
        assertTrue(ClientBridge.fitsOneMessage(json, 1 << 20));
        assertFalse(ClientBridge.fitsOneMessage("x".repeat(Payloads.BREEDING_RULES_CHARS + 1), Integer.MAX_VALUE));
    }

    @Test void oversizedRulesClearAClientsRulesOnce() {
        DataRules small = rules("small"), large = rules("é".repeat(20000));

        RuleSync.Step first = ClientBridge.breedingRulesStep(null, small, null, SPIGOT_1_20_1);
        assertEquals(small.toSyncJson(), first.json());
        assertTrue(first.json().getBytes(java.nio.charset.StandardCharsets.UTF_8).length < SPIGOT_1_20_1);

        RuleSync.Step cleared = ClientBridge.breedingRulesStep(first.sent(), large, null, SPIGOT_1_20_1);
        assertTrue(cleared.tooLarge());
        assertEquals("{\"rules\":[]}", cleared.json());
        assertEquals("{\"rules\":[]}", Payloads.decodeBreedingRules(Payloads.encodeBreedingRules(cleared.json())));
        assertSame(DataRules.EMPTY, cleared.sent());

        RuleSync.Step after = ClientBridge.breedingRulesStep(cleared.sent(), large, large, SPIGOT_1_20_1);
        assertNull(after.json());
        assertTrue(after.tooLarge());

        RuleSync.Step newPlayer = ClientBridge.breedingRulesStep(null, large, large, SPIGOT_1_20_1);
        assertEquals("{\"rules\":[]}", newPlayer.json(), "after Bukkit's /reload the plugin doesn't know what a client holds");
        assertSame(DataRules.EMPTY, newPlayer.sent());

        RuleSync.Step paper = ClientBridge.breedingRulesStep(first.sent(), large, null, 1 << 20);
        assertEquals(large.toSyncJson(), paper.json());
        assertSame(large, paper.sent());
    }
}

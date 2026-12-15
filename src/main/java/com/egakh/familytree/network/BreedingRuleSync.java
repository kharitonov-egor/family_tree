package com.egakh.familytree.network;

import com.egakh.familytree.FamilyTreeMod;
import com.egakh.familytree.breeding.DataRules;
import com.egakh.familytree.breeding.RuleSync;
import com.egakh.familytree.network.payloads.BreedingRulesPayload;
import com.egakh.familytree.platform.ServerTransport;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sends the server's data pack breeding rules to a client before its first snapshot. The planner screen opens only
 * from the browser, which always asks for a snapshot first. A reload sends changed rules to everyone online, so a
 * planner that is already open follows them.
 */
final class BreedingRuleSync {
    private static final Map<UUID, DataRules> SENT = new ConcurrentHashMap<>();
    private static volatile DataRules tooLarge;

    private BreedingRuleSync() {}

    static void update(ServerPlayer player) {
        if (!ServerTransport.canSend(player, BreedingRulesPayload.TYPE)) return;
        DataRules rules = DataRules.server();
        RuleSync.Step step = RuleSync.next(SENT.get(player.getUUID()), rules, tooLarge,
                json -> json.length() <= BreedingRulesPayload.MAX_CHARS);
        if (step.tooLarge() && tooLarge != rules) {
            FamilyTreeMod.LOGGER.warn("The data pack breeding rules take more than the {} characters a client accepts, "
                    + "so clients' planner screens use their built-in odds. Commands and chest menus still use the rules.",
                    BreedingRulesPayload.MAX_CHARS);
            tooLarge = rules;
        }
        if (step.json() != null) ServerTransport.send(player, new BreedingRulesPayload(step.json()));
        if (step.sent() != null) SENT.put(player.getUUID(), step.sent());
    }

    static void forget(UUID player) {
        SENT.remove(player);
    }

    static void clear() {
        SENT.clear();
        tooLarge = null;
    }
}

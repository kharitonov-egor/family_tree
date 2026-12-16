package com.egakh.familytree.breeding;

import com.egakh.familytree.FamilyTreeMod;
import com.egakh.familytree.network.FamilyTreePackets;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reads {@code data/<namespace>/familytree/breeding_rules/*.json} from the server's data packs at start and on
 * /reload, then sends the rules to clients that are already online.
 */
public final class BreedingRuleLoader {
    public static final String FOLDER = "familytree/breeding_rules";

    private BreedingRuleLoader() {}

    public static void load(MinecraftServer server) {
        Map<String, Resource> files = new TreeMap<>();
        for (Map.Entry<Identifier, Resource> entry : server.getResourceManager()
                .listResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet())
            files.put(ruleId(entry.getKey()), entry.getValue());
        List<DataRules.Rule> rules = new ArrayList<>();
        int skipped = 0;
        for (Map.Entry<String, Resource> file : files.entrySet()) {
            try (Reader reader = file.getValue().openAsReader()) {
                rules.add(DataRules.parse(file.getKey(), JsonParser.parseReader(reader)));
            } catch (IOException | JsonParseException | IllegalArgumentException | IllegalStateException problem) {
                skipped++;
                FamilyTreeMod.LOGGER.warn("Skipped breeding rule {} from data pack {}: {}", file.getKey(),
                        file.getValue().sourcePackId(), problem.getMessage());
            }
        }
        DataRules loaded = DataRules.of(rules);
        DataRules.setServer(loaded);
        if (!files.isEmpty()) FamilyTreeMod.LOGGER.info("Loaded {} breeding rules from data packs; skipped {}", loaded.size(), skipped);
        FamilyTreePackets.breedingRulesLoaded(server);
    }

    public static void stop() {
        DataRules.setServer(DataRules.EMPTY);
    }

    /** {@code examplemod:familytree/breeding_rules/moths.json} becomes {@code examplemod:moths}. */
    static String ruleId(Identifier file) {
        String path = file.getPath().substring(FOLDER.length() + 1);
        return file.getNamespace() + ":" + path.substring(0, path.length() - ".json".length());
    }
}

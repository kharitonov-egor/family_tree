package com.egakh.familytree.plugin;

import com.egakh.familytree.breeding.DataRules;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Plugin servers have no data packs, so breeding rules live in {@code plugins/FamilyTree/breeding_rules/*.json}, in
 * the same format. {@code moths.json} gets the rule ID {@code plugin:moths}.
 */
public final class BreedingRuleFolder {
    public static final String FOLDER = "breeding_rules";

    private BreedingRuleFolder() {}

    public static DataRules load(Path dataFolder, Logger logger) {
        Path folder = dataFolder.resolve(FOLDER);
        if (!Files.isDirectory(folder)) return DataRules.EMPTY;
        List<Path> files;
        try (Stream<Path> listed = Files.list(folder)) {
            files = listed.filter(file -> file.getFileName().toString().endsWith(".json") && Files.isRegularFile(file)).sorted().toList();
        } catch (IOException failure) {
            logger.warning("Could not list " + folder + ": " + failure.getMessage() + ". Family Tree uses no breeding rules.");
            return DataRules.EMPTY;
        }
        List<DataRules.Rule> rules = new ArrayList<>();
        for (Path file : files) {
            String name = file.getFileName().toString();
            String id = "plugin:" + name.substring(0, name.length() - ".json".length());
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                rules.add(DataRules.parse(id, JsonParser.parseReader(reader)));
            } catch (IOException | JsonParseException | IllegalArgumentException | IllegalStateException problem) {
                logger.warning("Skipped breeding rule " + FOLDER + "/" + name + ": " + problem.getMessage());
            }
        }
        if (!files.isEmpty()) logger.info("Loaded " + rules.size() + " breeding rules from " + FOLDER + "; skipped " + (files.size() - rules.size()));
        return DataRules.of(rules);
    }
}

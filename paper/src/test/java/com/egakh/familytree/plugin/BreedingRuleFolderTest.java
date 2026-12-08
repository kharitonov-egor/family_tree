package com.egakh.familytree.plugin;

import com.egakh.familytree.breeding.BreedingPlan;
import com.egakh.familytree.breeding.BreedingRules;
import com.egakh.familytree.breeding.DataRules;
import com.egakh.familytree.breeding.VariantOdds;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.plugin.text.PlanLines;
import com.egakh.familytree.plugin.text.Text;
import com.egakh.familytree.plugin.text.VanillaLang;
import com.egakh.familytree.util.Kinship;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class BreedingRuleFolderTest {
    @TempDir Path data;

    @AfterEach
    void clearRules() {
        DataRules.setServer(DataRules.EMPTY);
    }

    private static AnimalRecord sheep(long id, String wool) {
        return new AnimalRecord(new UUID(0, id), "minecraft:sheep", "Sheep" + id, false, null, null, 1, 2, false, null, null,
                null, null, wool, null, null);
    }

    @Test void rulesInTheFolderReachTheBookAndBadFilesOnlyLog() throws Exception {
        Path folder = Files.createDirectories(data.resolve(BreedingRuleFolder.FOLDER));
        Files.writeString(folder.resolve("sheep.json"), """
                {"species": "sheep", "variants": [{"parents": ["red", "white"], "offspring": {"pink": 3, "$other": 1}}]}
                """);
        Files.writeString(folder.resolve("broken.json"), "{\"species\": \"sheep\", \"variants\": [");
        Files.writeString(folder.resolve("typo.json"), "{\"species\": \"sheep\", \"variant\": []}");
        Files.writeString(folder.resolve("notes.txt"), "not a rule");
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        List<String> warnings = new java.util.ArrayList<>();
        logger.addHandler(new Handler() {
            @Override public void publish(LogRecord record) { warnings.add(record.getMessage()); }
            @Override public void flush() {}
            @Override public void close() {}
        });

        DataRules.setServer(BreedingRuleFolder.load(data, logger));
        assertEquals(1, DataRules.server().size());
        assertTrue(warnings.stream().anyMatch(line -> line.contains("broken.json")), warnings.toString());
        assertTrue(warnings.stream().anyMatch(line -> line.contains("typo.json") && line.contains("\"variant\"")), warnings.toString());

        AnimalRecord ewe = sheep(1, "red"), ram = sheep(2, "white");
        BreedingPlan plan = new BreedingPlan(ewe, ram, new Kinship(Map.of(ewe.id(), ewe, ram.id(), ram)), BreedingRules.server());
        assertEquals(VariantOdds.Note.RULE, plan.variants.note());
        List<String> plain = PlanLines.chat("en_us", plan).stream().map((Text line) -> line.plain(VanillaLang::english)).toList();
        assertTrue(plain.stream().anyMatch(line -> line.contains("75%") && line.contains("decided another way 25%")), plain.toString());
        assertTrue(plain.stream().anyMatch(line -> line.contains("breeding rule")), plain.toString());
    }

    @Test void aMissingFolderMeansNoRules() {
        assertTrue(BreedingRuleFolder.load(data, Logger.getAnonymousLogger()).isEmpty());
    }
}

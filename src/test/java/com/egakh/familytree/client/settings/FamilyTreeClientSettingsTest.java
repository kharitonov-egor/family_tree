package com.egakh.familytree.client.settings;

import com.egakh.familytree.platform.FamilyTreePaths;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class FamilyTreeClientSettingsTest {
    @TempDir Path config;
    private Path earlier;

    @BeforeEach void useATemporaryFolder() {
        earlier = FamilyTreePaths.config();
        FamilyTreePaths.configure(config);
        FamilyTreeClientSettings.load();
    }

    @AfterEach void restore() throws IOException {
        Files.deleteIfExists(file());
        FamilyTreeClientSettings.load();
        FamilyTreePaths.configure(earlier);
    }

    private Path file() {
        return config.resolve("familytree-client.properties");
    }

    @Test void theExampleFamilyShowsUntilThePlayerTurnsItOff() {
        assertTrue(FamilyTreeClientSettings.showExample());
        FamilyTreeClientSettings.setShowExample(false);
        FamilyTreeClientSettings.load();
        assertFalse(FamilyTreeClientSettings.showExample());
        FamilyTreeClientSettings.setShowExample(true);
        FamilyTreeClientSettings.load();
        assertTrue(FamilyTreeClientSettings.showExample());
    }

    @Test void a141FileKeepsItsValuesAndShowsTheExample() throws IOException {
        Files.writeString(file(), "showAge=true\nmountAppraisal=false\nwelcomeShown=true\n");
        FamilyTreeClientSettings.load();
        assertTrue(FamilyTreeClientSettings.showExample());
        FamilyTreeClientSettings.setShowExample(false);
        FamilyTreeClientSettings.load();
        assertFalse(FamilyTreeClientSettings.showExample());
        assertTrue(FamilyTreeClientSettings.showAge());
        assertFalse(FamilyTreeClientSettings.mountAppraisal());
        assertTrue(FamilyTreeClientSettings.welcomeShown());
        assertTrue(FamilyTreeClientSettings.showGeneration());
    }
}

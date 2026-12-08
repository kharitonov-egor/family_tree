package com.egakh.familytree.client.settings;

import com.egakh.familytree.platform.FamilyTreePaths;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class FamilyTreeClientSettings {

    private static final String SHOW_AGE_KEY = "showAge";
    private static final String SHOW_BIRTH_DAY_KEY = "showBirthDay";
    private static final String SHOW_GENERATION_KEY = "showGeneration";
    private static final String SHOW_HORSE_STATS_KEY = "showHorseStats";
    private static final String SHOW_RELATIVES_KEY = "showRelatives";
    private static final String RELATIVE_LINES_KEY = "relativeLines";
    private static final String MOUNT_APPRAISAL_KEY = "mountAppraisal";
    private static final Path CONFIG_PATH = FamilyTreePaths.config()
            .resolve("familytree-client.properties");

    private static boolean showAge = false;
    private static boolean showBirthDay = false;
    private static boolean showGeneration = true;
    private static boolean showHorseStats = true;
    private static boolean showRelatives = true;
    private static boolean relativeLines = true;
    private static boolean mountAppraisal = true;
    private static boolean welcomeShown = false;

    private FamilyTreeClientSettings() {}

    public static void load() {
        Properties properties = new Properties();
        if (Files.exists(CONFIG_PATH)) {
            try (InputStream in = Files.newInputStream(CONFIG_PATH)) {
                properties.load(in);
            } catch (IOException ignored) {
            }
        }
        showAge = Boolean.parseBoolean(properties.getProperty(SHOW_AGE_KEY, "false"));
        showBirthDay = Boolean.parseBoolean(properties.getProperty(SHOW_BIRTH_DAY_KEY, "false"));
        showGeneration = Boolean.parseBoolean(properties.getProperty(SHOW_GENERATION_KEY, "true"));
        showHorseStats = Boolean.parseBoolean(properties.getProperty(SHOW_HORSE_STATS_KEY, "true"));
        showRelatives = Boolean.parseBoolean(properties.getProperty(SHOW_RELATIVES_KEY, "true"));
        relativeLines = Boolean.parseBoolean(properties.getProperty(RELATIVE_LINES_KEY, "true"));
        mountAppraisal = Boolean.parseBoolean(properties.getProperty(MOUNT_APPRAISAL_KEY, "true"));
        welcomeShown = Boolean.parseBoolean(properties.getProperty("welcomeShown", "false"));
    }

    public static void save() {
        Properties properties = new Properties();
        properties.setProperty(SHOW_AGE_KEY, Boolean.toString(showAge));
        properties.setProperty(SHOW_BIRTH_DAY_KEY, Boolean.toString(showBirthDay));
        properties.setProperty(SHOW_GENERATION_KEY, Boolean.toString(showGeneration));
        properties.setProperty(SHOW_HORSE_STATS_KEY, Boolean.toString(showHorseStats));
        properties.setProperty(SHOW_RELATIVES_KEY, Boolean.toString(showRelatives));
        properties.setProperty(RELATIVE_LINES_KEY, Boolean.toString(relativeLines));
        properties.setProperty(MOUNT_APPRAISAL_KEY, Boolean.toString(mountAppraisal));
        properties.setProperty("welcomeShown", Boolean.toString(welcomeShown));
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (OutputStream out = Files.newOutputStream(CONFIG_PATH)) {
                properties.store(out, "Family Tree client settings");
            }
        } catch (IOException ignored) {
        }
    }

    public static boolean showAge() {
        return showAge;
    }

    public static boolean welcomeShown() { return welcomeShown; }

    public static void markWelcomeShown() {
        welcomeShown = true;
        save();
    }

    public static void setShowAge(boolean value) {
        showAge = value;
        save();
    }

    public static boolean showBirthDay() {
        return showBirthDay;
    }

    public static void setShowBirthDay(boolean value) {
        showBirthDay = value;
        save();
    }

    public static boolean showGeneration() {
        return showGeneration;
    }

    public static void setShowGeneration(boolean value) {
        showGeneration = value;
        save();
    }

    public static boolean showHorseStats() {
        return showHorseStats;
    }

    public static void setShowHorseStats(boolean value) {
        showHorseStats = value;
        save();
    }

    public static boolean showRelatives() {
        return showRelatives;
    }

    public static void setShowRelatives(boolean value) {
        showRelatives = value;
        save();
    }

    public static boolean relativeLines() {
        return relativeLines;
    }

    public static void setRelativeLines(boolean value) {
        relativeLines = value;
        save();
    }

    public static boolean mountAppraisal() {
        return mountAppraisal;
    }

    public static void setMountAppraisal(boolean value) {
        mountAppraisal = value;
        save();
    }
}

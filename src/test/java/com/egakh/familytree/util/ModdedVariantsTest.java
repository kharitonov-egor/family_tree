package com.egakh.familytree.util;

import com.egakh.familytree.util.fakes.Behaviours;
import com.egakh.familytree.util.fakes.VariantBehaviour;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ModdedVariantsTest {
    @Test void naturalistStyleAnimalsUseTheirVariantLocation() {
        Located tiger = new Located();
        assertEquals("naturalist:tiger", ModdedVariants.read(tiger));
        assertTrue(ModdedVariants.apply(tiger, "naturalist:white_tiger", null));
        assertEquals("naturalist:white_tiger", ModdedVariants.read(tiger));
        assertFalse(ModdedVariants.apply(tiger, "Not An ID", null));
        assertEquals("naturalist:white_tiger", ModdedVariants.read(tiger));
    }

    @Test void crittersStyleAnimalsUseTheirVariantBehaviour() {
        Critter ferret = new Critter(new VariantBehaviour(2));
        assertEquals("0", ModdedVariants.read(ferret));
        assertTrue(ModdedVariants.apply(ferret, "1", null));
        assertEquals("1", ModdedVariants.read(ferret));
        assertFalse(ModdedVariants.apply(ferret, "2", null), "The mod clamps a variant it doesn't have");
        assertEquals("1", ModdedVariants.read(ferret));
        assertFalse(ModdedVariants.apply(ferret, "naturalist:tiger", null));
    }

    @Test void anAnimalWithoutAVariantBehaviourHasNoVariant() {
        Critter otter = new Critter(new Object());
        assertNull(ModdedVariants.read(otter));
        assertFalse(ModdedVariants.apply(otter, "1", null));
    }

    @Test void numberedVariantsReadAsTheirNumber() {
        Numbered toucan = new Numbered();
        assertEquals("0", ModdedVariants.read(toucan));
        assertTrue(ModdedVariants.apply(toucan, "3", null));
        assertEquals("3", ModdedVariants.read(toucan));
        assertFalse(ModdedVariants.apply(toucan, "gold", null));
        toucan.variant = -1;
        assertNull(ModdedVariants.read(toucan));
    }

    @Test void aVariantObjectWithANameIsReadButNotApplied() {
        Flowered moobloom = new Flowered();
        assertEquals("buttercup", ModdedVariants.read(moobloom));
        assertFalse(ModdedVariants.apply(moobloom, "sunflower", null));
        assertEquals("buttercup", ModdedVariants.read(moobloom));
    }

    @Test void enumVariantsUseTheirLowercaseName() {
        Coated pet = new Coated();
        assertEquals("plain", ModdedVariants.read(pet));
        assertTrue(ModdedVariants.apply(pet, "spotted", null));
        assertEquals("spotted", ModdedVariants.read(pet));
        assertFalse(ModdedVariants.apply(pet, "striped", null));
    }

    @Test void animalsWithoutVariantMethodsAndBrokenOnesHaveNoVariant() {
        assertNull(ModdedVariants.read(new Object()));
        assertFalse(ModdedVariants.apply(new Object(), "1", null));
        assertNull(ModdedVariants.read(new Broken()));
        assertNull(ModdedVariants.read(new Wordy()));
    }

    public static class Located {
        private String variant = "naturalist:tiger";

        public Location getVariantLocation() {
            return new Location(variant);
        }

        public void setVariantString(String variant) {
            this.variant = variant;
        }
    }

    /** Stands in for the game's ID class, which has another name before 1.21.11, and these tests compile unprocessed on NeoForge and Forge. */
    public record Location(String id) {
        @Override
        public String toString() {
            return id;
        }
    }

    public static class Critter {
        private final Behaviours behaviours;

        Critter(Object behaviour) {
            behaviours = new Behaviours(behaviour);
        }

        public Behaviours getBehaviours() {
            return behaviours;
        }
    }

    public static class Numbered {
        int variant;

        public int getVariant() {
            return variant;
        }

        public void setVariant(int variant) {
            this.variant = variant;
        }
    }

    public record Flower(String name) {
        public String getName() {
            return name;
        }
    }

    public static class Flowered {
        private Flower flower = new Flower("buttercup");

        public Flower getVariant() {
            return flower;
        }

        private void setVariant(Flower flower) {
            this.flower = flower;
        }
    }

    public enum Coat { PLAIN, SPOTTED }

    public static class Coated {
        private Coat coat = Coat.PLAIN;

        public Coat getVariant() {
            return coat;
        }

        public void setVariant(Coat coat) {
            this.coat = coat;
        }
    }

    public static class Broken {
        public int getVariant() {
            throw new IllegalStateException("not loaded yet");
        }
    }

    public static class Wordy {
        public String getVariant() {
            return "x".repeat(ModdedVariants.MAX_LENGTH + 1);
        }
    }
}

package com.egakh.familytree.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PetRelationsTest {
    @Test void parentsShareTheChildsSpeciesExceptForMules() {
        assertTrue(PetRelations.speciesMatch("minecraft:wolf", "minecraft:wolf", "minecraft:wolf"));
        assertFalse(PetRelations.speciesMatch("minecraft:wolf", "minecraft:cat", "minecraft:wolf"));
        assertTrue(PetRelations.speciesMatch("minecraft:horse", "minecraft:donkey", "minecraft:mule"));
        assertFalse(PetRelations.speciesMatch("minecraft:horse", "minecraft:horse", "minecraft:mule"));
        assertTrue(PetRelations.mayBeParent("minecraft:donkey", "minecraft:mule"));
        assertFalse(PetRelations.mayBeParent("minecraft:donkey", "minecraft:horse"));
    }

    @Test void swemHorsesFromBeforeAndAfterTheRenameAreOneSpecies() {
        assertTrue(PetRelations.speciesMatch("swem:swem_horse", "swem:horse", "swem:horse"));
        assertTrue(PetRelations.speciesMatch("swem:swem_horse", "swem:swem_horse", "swem:horse"));
        assertTrue(PetRelations.mayBeParent("swem:swem_horse", "swem:horse"));
        assertTrue(PetRelations.mayBeParent("swem:horse", "swem:swem_horse"));
        assertFalse(PetRelations.speciesMatch("swem:horse", "minecraft:horse", "swem:horse"));
        assertFalse(PetRelations.mayBeParent("minecraft:horse", "swem:horse"));
    }
}

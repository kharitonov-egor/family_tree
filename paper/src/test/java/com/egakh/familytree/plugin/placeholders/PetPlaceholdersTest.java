package com.egakh.familytree.plugin.placeholders;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.map.PetMarkers;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PetPlaceholdersTest {
    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final PetPlaceholders.Viewer ALICE_PLAYER = new PetPlaceholders.Viewer(ALICE, true, true, false, false);

    private final AnimalRecord biscuit = pet("Biscuit", ALICE, true);
    private final AnimalRecord oldRex = pet("Old Rex", ALICE, true);
    private final AnimalRecord bobsDog = pet("Rover", BOB, true);
    private final List<AnimalRecord> records = List.of(biscuit, oldRex, bobsDog, pet("Twin", ALICE, true), pet("Twin", ALICE, true),
            pet("Ghost", ALICE, false));

    PetPlaceholdersTest() {
        oldRex.markDeceased(5, 0, null);
    }

    @Test void petsCountsTheViewersOwnRecordsLikeTheirList() {
        assertEquals("5", resolve("pets", ALICE_PLAYER));
        assertEquals("4", resolve("pets_living", ALICE_PLAYER));
        assertEquals("1", resolve("pets", new PetPlaceholders.Viewer(BOB, true, true, true, true)),
                "an operator who may browse everyone still counts only their own pets");
    }

    @Test void theOwnerGetsTheLastKnownPosition() {
        assertEquals("10, 64, -21", resolve("location_Biscuit", ALICE_PLAYER));
        assertEquals("minecraft:overworld", resolve("dimension_Biscuit", ALICE_PLAYER));
        assertEquals("10, 64, -21", resolve("location_biscuit", ALICE_PLAYER), "names match without case, as in Locate");
        assertEquals("10, 64, -21", resolve("location_" + biscuit.id(), ALICE_PLAYER));
    }

    @Test void deniedNodesGiveNothing() {
        assertEquals("", resolve("location_Biscuit", new PetPlaceholders.Viewer(ALICE, true, false, false, false)));
        assertEquals("", resolve("location_Biscuit", new PetPlaceholders.Viewer(ALICE, false, true, false, false)));
        assertEquals("", resolve("pets", new PetPlaceholders.Viewer(ALICE, false, true, false, false)));
    }

    @Test void anotherPlayersPetLooksExactlyLikeAPetThatDoesNotExist() {
        String browsing = resolve("location_Rover", new PetPlaceholders.Viewer(ALICE, true, true, true, false));
        String unknown = resolve("location_Nobody", ALICE_PLAYER);
        assertEquals("", browsing);
        assertEquals(unknown, browsing);
        assertEquals("", resolve("dimension_Rover", ALICE_PLAYER));
    }

    @Test void managingEveryonesPetsAllowsTheirPositions() {
        assertEquals("10, 64, -21", resolve("location_Rover", new PetPlaceholders.Viewer(ALICE, true, true, true, true)));
    }

    @Test void anAmbiguousNameGivesNothingButTheIdStillWorks() {
        assertEquals("", resolve("location_Twin", ALICE_PLAYER));
        UUID twin = records.get(3).id();
        assertEquals("10, 64, -21", resolve("location_" + twin, ALICE_PLAYER));
    }

    @Test void noPositionUnknownPlaceholdersAndAnUnreadableHistoryGiveNothing() {
        assertEquals("", resolve("location_Ghost", ALICE_PLAYER));
        assertEquals("", resolve("location_", ALICE_PLAYER));
        assertEquals("", resolve("owner_Biscuit", ALICE_PLAYER));
        assertEquals("", PetPlaceholders.resolve("pets", records, false, ALICE_PLAYER, PetMarkers::lastSeen));
        assertEquals("", PetPlaceholders.resolve("pets", records, true, null, PetMarkers::lastSeen));
    }

    @Test void aDeceasedPetGivesWhereItDiedAsLocateDoes() {
        assertEquals("10, 64, -21", resolve("location_Old Rex", ALICE_PLAYER));
    }

    private String resolve(String params, PetPlaceholders.Viewer viewer) {
        return PetPlaceholders.resolve(params, records, true, viewer, PetMarkers::lastSeen);
    }

    private static AnimalRecord pet(String name, UUID owner, boolean seen) {
        return new AnimalRecord(UUID.randomUUID(), "minecraft:wolf", name, false, null, null, 0, 0, false, null, null,
                owner, null, null, seen ? new AnimalRecord.LastSeen(10.4, 64, -20.6, "minecraft:overworld", 3) : null, null);
    }
}

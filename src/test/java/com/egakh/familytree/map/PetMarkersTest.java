package com.egakh.familytree.map;

import com.egakh.familytree.data.AnimalRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PetMarkersTest {
    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    @TempDir Path temp;

    @Test void onlyOwnersWhoOptedInShowTheirPets() throws IOException {
        MapOptIns optIns = optIns(ALICE);
        AnimalRecord alices = pet("Biscuit", ALICE, true);
        AnimalRecord bobs = pet("Rex", BOB, true);
        AnimalRecord wild = pet("Stray", null, true);
        List<PetMarkers.Marker> markers = PetMarkers.select(List.of(alices, bobs, wild), optIns, owner -> true, PetMarkers::lastSeen);
        assertEquals(List.of(alices.id()), markers.stream().map(PetMarkers.Marker::id).toList());
        assertEquals("Alice", markers.get(0).ownerName());
    }

    @Test void nobodyShowsWithoutAnOptIn() {
        MapOptIns nobody = MapOptIns.empty(temp.resolve(MapOptIns.FILE_NAME));
        assertTrue(PetMarkers.select(List.of(pet("Biscuit", ALICE, true)), nobody, owner -> true, PetMarkers::lastSeen).isEmpty());
    }

    @Test void deadPetsAndPetsWithoutAPositionStayOff() throws IOException {
        MapOptIns optIns = optIns(ALICE);
        AnimalRecord dead = pet("Old Rex", ALICE, true);
        dead.markDeceased(10, 1_000, null);
        AnimalRecord unseen = pet("Ghost", ALICE, false);
        AnimalRecord alive = pet("Biscuit", ALICE, true);
        List<PetMarkers.Marker> markers = PetMarkers.select(List.of(dead, unseen, alive), optIns, owner -> true, PetMarkers::lastSeen);
        assertEquals(List.of(alive.id()), markers.stream().map(PetMarkers.Marker::id).toList());
    }

    @Test void aLivePositionWinsOverTheSavedOne() throws IOException {
        AnimalRecord pet = pet("Biscuit", ALICE, true);
        List<PetMarkers.Marker> markers = PetMarkers.select(List.of(pet), optIns(ALICE), owner -> true,
                record -> new PetMarkers.Position(1, 2, 3, "minecraft:the_nether"));
        assertEquals(new PetMarkers.Position(1, 2, 3, "minecraft:the_nether"), markers.get(0).position());
    }

    @Test void anOwnerWhoLostTheNodesIsHiddenWithoutLosingTheirChoice() throws IOException {
        MapOptIns optIns = optIns(ALICE);
        assertTrue(PetMarkers.select(List.of(pet("Biscuit", ALICE, true)), optIns, owner -> false, PetMarkers::lastSeen).isEmpty());
        assertTrue(optIns.contains(ALICE));
    }

    @Test void unnamedFarmAnimalsStayOffButNamedOnesShow() throws IOException {
        MapOptIns optIns = optIns(ALICE);
        AnimalRecord unnamedCow = record("Cow 1a2b", "minecraft:cow", true, ALICE, true);
        AnimalRecord namedCow = record("Daisy", "minecraft:cow", false, ALICE, true);
        AnimalRecord renamedCow = record("Cow 3c4d", "minecraft:cow", true, ALICE, true);
        renamedCow.setTreeName("Bessie");
        List<UUID> shown = PetMarkers.select(List.of(unnamedCow, namedCow, renamedCow), optIns, owner -> true, PetMarkers::lastSeen)
                .stream().map(PetMarkers.Marker::id).toList();
        assertFalse(shown.contains(unnamedCow.id()));
        assertTrue(shown.contains(namedCow.id()));
        assertTrue(shown.contains(renamedCow.id()));
    }

    @Test void theMarkerCountHasACap() throws IOException {
        List<AnimalRecord> many = new ArrayList<>();
        for (int i = 0; i < PetMarkers.MAX_MARKERS + 5; i++) many.add(pet("Pet " + i, ALICE, true));
        assertEquals(PetMarkers.MAX_MARKERS, PetMarkers.select(many, optIns(ALICE), owner -> true, PetMarkers::lastSeen).size());
    }

    @Test void namesCannotInjectHtml() {
        PetMarkers.Marker marker = new PetMarkers.Marker(UUID.randomUUID(), "<img src=x onerror=alert(1)>", "minecraft:wolf",
                "Bob & \"Co\"", new PetMarkers.Position(0, 0, 0, "minecraft:overworld"));
        String detail = PetMarkers.detail("%1$s, %2$s, owned by %3$s", marker, "Wolf");
        assertEquals("&lt;img src=x onerror=alert(1)&gt;, Wolf, owned by Bob &amp; &quot;Co&quot;", detail);
        assertFalse(PetMarkers.label(marker).contains("<"));
    }

    private MapOptIns optIns(UUID... owners) throws IOException {
        MapOptIns optIns = MapOptIns.empty(temp.resolve(MapOptIns.FILE_NAME));
        for (UUID owner : owners) optIns.set(owner, true);
        return optIns;
    }

    private static AnimalRecord pet(String name, UUID owner, boolean seen) {
        return record(name, "minecraft:wolf", false, owner, seen);
    }

    private static AnimalRecord record(String name, String species, boolean autoNamed, UUID owner, boolean seen) {
        return new AnimalRecord(UUID.randomUUID(), species, name, autoNamed, null, null, 0, 0, false, null, null,
                owner, owner == null ? null : owner.equals(ALICE) ? "Alice" : "Bob", null,
                seen ? new AnimalRecord.LastSeen(10.4, 64, -20.6, "minecraft:overworld", 3) : null, null);
    }
}

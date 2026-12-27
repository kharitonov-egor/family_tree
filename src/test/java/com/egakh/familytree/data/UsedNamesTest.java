package com.egakh.familytree.data;

import com.egakh.familytree.naming.NameGenerator;
import com.egakh.familytree.naming.PetRenaming;
import com.egakh.familytree.naming.UsedNames;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** The plugin's copy of this test is in {@code paper/src/test}, since the plugin has its own store. */
class UsedNamesTest {
    private static final UUID OWNER = new UUID(7, 7);
    private static final List<String> BASE_NAMES = baseNames();

    private final FamilyTreeState state = new FamilyTreeState();

    @Test void aNewAnimalTakesItsNameStraightAway() {
        assertFalse(state.usedNames().contains("Mochi"));
        add("Mochi");
        assertTrue(state.usedNames().contains("mochi"));
    }

    @Test void aRenamedAnimalFreesItsOldNameAndTakesTheNewOne() {
        AnimalRecord pet = add("Mochi");
        assertTrue(state.usedNames().contains("Mochi"));
        state.update(pet.id(), record -> record.rename("Waffle", false));
        assertFalse(state.usedNames().contains("Mochi"));
        assertTrue(state.usedNames().contains("Waffle"));
        state.update(pet.id(), record -> record.setTreeName("Olive"));
        assertFalse(state.usedNames().contains("Waffle"), "Only the name players see counts");
        assertTrue(state.usedNames().contains("Olive"));
    }

    @Test void aRenameFromTheScreenCounts() {
        AnimalRecord pet = add("Mochi");
        assertTrue(state.usedNames().contains("Mochi"));
        assertEquals(PetRenaming.Result.SUCCESS, PetRenaming.rename(pet, OWNER, false, "Olive"));
        state.recordEdited();
        assertFalse(state.usedNames().contains("Mochi"));
        assertTrue(state.usedNames().contains("Olive"));
    }

    @Test void aNameInUseTwiceStaysTakenUntilBothAnimalsLoseIt() {
        AnimalRecord first = add("Mochi"), second = add("MOCHI");
        assertTrue(state.usedNames().contains("Mochi"));
        state.update(first.id(), record -> record.rename("Waffle", false));
        assertTrue(state.usedNames().contains("Mochi"));
        state.update(second.id(), record -> record.rename("Olive", false));
        assertFalse(state.usedNames().contains("Mochi"));
    }

    @Test void aDeadAnimalKeepsItsName() {
        AnimalRecord pet = add("Mochi");
        assertTrue(state.usedNames().contains("Mochi"));
        state.update(pet.id(), record -> record.markDeceased(3, 4, null));
        assertTrue(state.usedNames().contains("Mochi"));
    }

    @Test void aRemovedAnimalFreesItsName() {
        AnimalRecord pruned = add("Mochi"), cleaned = add("Waffle");
        assertTrue(state.usedNames().contains("Mochi"));
        state.removeMatching(record -> record == pruned);
        assertFalse(state.usedNames().contains("Mochi"));
        assertTrue(state.usedNames().contains("Waffle"));
        state.removeAll(List.of(cleaned.id()));
        assertFalse(state.usedNames().contains("Waffle"));
    }

    @Test void aReplacedRecordFreesItsName() {
        AnimalRecord pet = add("Mochi");
        assertTrue(state.usedNames().contains("Mochi"));
        state.put(record(pet.id(), "Waffle"));
        assertFalse(state.usedNames().contains("Mochi"));
        assertTrue(state.usedNames().contains("Waffle"));
    }

    @Test void animalsFromAnImportedSaveKeepTheirNames() {
        add("Mochi");
        add("Waffle").setTreeName("Olive");
        var saved = FamilyTreeState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow();
        FamilyTreeState imported = FamilyTreeState.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        assertTrue(imported.usedNames().contains("Mochi"));
        assertTrue(imported.usedNames().contains("Olive"));
        assertFalse(imported.usedNames().contains("Waffle"));
    }

    @Test void anEditThatRenamesBeforeTheFirstLookupCounts() {
        AnimalRecord pet = add("Mochi");
        add("Mochi");
        state.update(pet.id(), record -> {
            record.rename("Waffle", false);
            assertTrue(state.usedNames().contains("Waffle"));
        });
        assertTrue(state.usedNames().contains("Mochi"), "The other animal still has it");
        state.update(pet.id(), record -> record.rename("Olive", false));
        assertFalse(state.usedNames().contains("Waffle"));
    }

    /** How names were picked before the index, by reading every record. */
    private static String scannedName(UUID uuid, Collection<AnimalRecord> records) {
        Set<String> used = scan(records);
        long mixed = uuid.getMostSignificantBits() ^ Long.rotateLeft(uuid.getLeastSignificantBits(), 1);
        int start = Math.floorMod((int) (mixed ^ (mixed >>> 32)), BASE_NAMES.size());
        for (int offset = 0; offset < BASE_NAMES.size(); offset++) {
            String candidate = BASE_NAMES.get((start + offset) % BASE_NAMES.size());
            if (!used.contains(candidate.toLowerCase(Locale.ROOT))) return candidate;
        }
        int suffix = 2;
        while (used.contains((BASE_NAMES.get(start) + suffix).toLowerCase(Locale.ROOT))) suffix++;
        return BASE_NAMES.get(start) + suffix;
    }

    private static Set<String> scan(Collection<AnimalRecord> records) {
        Set<String> used = new HashSet<>();
        for (AnimalRecord record : records) used.add(record.name().toLowerCase(Locale.ROOT));
        return used;
    }

    /** The UUID whose mixed bits are {@code i} starts at base name {@code i}, so an empty history lists them in order. */
    private static List<String> baseNames() {
        List<String> names = new ArrayList<>();
        UsedNames none = new UsedNames(List.of());
        for (int i = 0; ; i++) {
            String name = NameGenerator.generate(new UUID(i, 0), none);
            if (names.contains(name)) return names;
            names.add(name);
        }
    }

    @Test void randomEditsNeverLeaveTheIndexBehindAFullScan() {
        Random random = new Random(11);
        for (int herd = 0; herd < 1_000; herd++) {
            FamilyTreeState edited = new FamilyTreeState();
            List<UUID> ids = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (int edit = 0; edit < 150; edit++) {
                UUID id = ids.isEmpty() || random.nextInt(3) > 0 ? new UUID(random.nextLong(), random.nextLong())
                        : ids.get(random.nextInt(ids.size()));
                String indexed = NameGenerator.generate(id, edited.usedNames());
                assertEquals(scannedName(id, edited.all()), indexed);
                Set<String> used = scan(edited.all());
                for (String name : seen) assertEquals(used.contains(name), edited.usedNames().contains(name), name);
                if (!edited.contains(id)) {
                    edited.put(record(id, random.nextInt(5) == 0 ? "Pet " + random.nextInt(9) : indexed));
                    ids.add(id);
                    seen.addAll(scan(edited.all()));
                    continue;
                }
                switch (random.nextInt(6)) {
                    case 0 -> edited.update(id, record -> record.rename(indexed, true));
                    case 1 -> edited.update(id, record -> record.setTreeName(random.nextBoolean() ? null : "PET " + random.nextInt(9)));
                    case 2 -> edited.update(id, record -> record.markDeceased(1, 1, null));
                    case 3 -> edited.removeAll(List.of(id));
                    case 4 -> edited.put(record(id, indexed));
                    default -> {
                        edited.get(id).setTreeName("Tree " + random.nextInt(9));
                        edited.recordEdited();
                    }
                }
                seen.addAll(scan(edited.all()));
            }
        }
    }

    private AnimalRecord add(String name) {
        AnimalRecord record = record(UUID.randomUUID(), name);
        state.put(record);
        return record;
    }

    private static AnimalRecord record(UUID id, String name) {
        return new AnimalRecord(id, "minecraft:wolf", name, true, null, null, 0, 0, false, null, null, OWNER, "Alex", null, null, null);
    }
}

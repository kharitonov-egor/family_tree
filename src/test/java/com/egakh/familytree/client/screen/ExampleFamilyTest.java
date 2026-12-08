package com.egakh.familytree.client.screen;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.network.payloads.FamilyTreeSnapshotPayload;
import com.egakh.familytree.permissions.PetAccess;
import com.egakh.familytree.util.Genealogy;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ExampleFamilyTest {
    @Test
    void holdsSixHorsesOverThreeGenerations() {
        List<AnimalRecord> records = ExampleFamily.records();
        Map<UUID, AnimalRecord> byId = new HashMap<>();
        records.forEach(record -> byId.put(record.id(), record));
        assertEquals(6, byId.size());
        assertTrue(records.stream().allMatch(record -> record.speciesId().equals("minecraft:horse")));
        assertEquals(3, Collections.max(Genealogy.computeGenerations(byId).values()));
        assertTrue(byId.containsKey(ExampleFamily.focus()));
        AnimalRecord focus = byId.get(ExampleFamily.focus());
        assertNotNull(focus.parentA());
        assertTrue(records.stream().anyMatch(record -> focus.id().equals(record.parentA())), "the focus has foals");
    }

    @Test
    void noPlayerMayEditOrLocateTheExample() {
        FamilyTreeSnapshotPayload snapshot = ExampleFamily.snapshot();
        assertFalse(snapshot.mayManageAll());
        assertFalse(snapshot.mayViewAll());
        UUID[] players = {UUID.randomUUID(), new UUID(0, 0), UUID.nameUUIDFromBytes("OfflinePlayer:Alex".getBytes())};
        for (AnimalRecord record : snapshot.records()) {
            assertNull(record.ownerId());
            assertNull(record.ownerName());
            assertNull(record.lastSeen());
            for (UUID player : players) assertFalse(PetAccess.canManage(record, player, snapshot.mayManageAll()));
        }
    }

    @Test
    void everyExampleSnapshotIsReadOnlyAndRealOnesAreNot() {
        assertTrue(ExampleFamily.readOnly(ExampleFamily.snapshot()));
        AnimalRecord real = new AnimalRecord(UUID.randomUUID(), "minecraft:horse", "Comet", false, null, null,
                1, 2, false, null, null, UUID.randomUUID(), "Alex", "chestnut/white", null, null);
        assertFalse(ExampleFamily.isExample(real.id()));
        assertFalse(ExampleFamily.readOnly(snapshot(List.of(real))));
        assertFalse(ExampleFamily.readOnly(snapshot(List.of())));
        List<AnimalRecord> mixed = new ArrayList<>(ExampleFamily.records());
        mixed.add(real);
        assertTrue(ExampleFamily.readOnly(snapshot(mixed)), "one example record makes the snapshot read-only");
        assertFalse(ExampleFamily.isExample(null));
    }

    @Test
    void eachSnapshotGetsItsOwnRecords() {
        AnimalRecord first = ExampleFamily.snapshot().records().get(0);
        first.setTreeName("Renamed");
        AnimalRecord again = ExampleFamily.snapshot().records().get(0);
        assertEquals(first.id(), again.id());
        assertNotEquals("Renamed", again.name());
    }

    private static FamilyTreeSnapshotPayload snapshot(List<AnimalRecord> records) {
        return new FamilyTreeSnapshotPayload(records, 10, 0, true, true, true);
    }
}

package com.egakh.familytree.util;

import com.egakh.familytree.data.AnimalRecord;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link Kinship#coancestry} is the reference: the sweep has to return the same double, not a close one. */
class PairCoancestryTest {
    private final Map<UUID, AnimalRecord> records = new HashMap<>();
    private final Random random = new Random(20261226);

    private UUID id() {
        return new UUID(random.nextLong(), random.nextLong());
    }

    private UUID animal(UUID parentA, UUID parentB) {
        return animal(id(), parentA, parentB);
    }

    private UUID animal(UUID id, UUID parentA, UUID parentB) {
        records.put(id, new AnimalRecord(id, "minecraft:wolf", "Pet", false, parentA, parentB, 0, 0, false,
                null, null, null, null, null, null, null));
        return id;
    }

    private void assertSame(UUID first, UUID second) {
        assertEquals(new Kinship(records).coancestry(first, second),
                PairCoancestry.of(records, first, second).orElseThrow(), 0.0);
    }

    @Test
    void matchesKinshipInRandomHerds() {
        for (int herd = 0; herd < 2_000; herd++) {
            records.clear();
            List<UUID> ids = new ArrayList<>(List.of(id(), id()));
            int size = 2 + random.nextInt(herd % 50 == 0 ? 300 : 40), window = 1 + random.nextInt(20);
            double unknown = random.nextInt(3) * 0.15;
            for (int i = 0; i < size; i++) ids.add(animal(parent(ids, window, unknown), parent(ids, window, unknown)));
            for (int pair = 0; pair < 5; pair++) assertSame(youngest(ids, 5), youngest(ids, pair < 3 ? 5 : ids.size()));
        }
    }

    private UUID parent(List<UUID> ids, int window, double unknown) {
        if (random.nextDouble() < unknown) return null;
        return random.nextInt(10) == 0 ? ids.get(random.nextInt(2)) : youngest(ids, window);
    }

    private UUID youngest(List<UUID> ids, int count) {
        return ids.get(ids.size() - 1 - random.nextInt(Math.min(count, ids.size())));
    }

    /** Two long lines that meet only in parents without a record, where a wrong generation shows in the last digits. */
    @Test
    void matchesKinshipWhenLongLinesMeetInUnrecordedParents() {
        UUID ghost = id(), otherGhost = id(), founder = animal(null, null);
        for (int herd = 0; herd < 5; herd++) {
            List<UUID> first = new ArrayList<>(List.of(animal(ghost, otherGhost), animal(ghost, null)));
            List<UUID> second = new ArrayList<>(List.of(animal(ghost, founder), animal(otherGhost, founder)));
            for (List<UUID> line : List.of(first, second))
                for (int i = 0; i < 600; i++) line.add(animal(youngest(line, 20), youngest(line, 20)));
            for (int pair = 0; pair < 5; pair++) assertSame(youngest(first, 5), youngest(second, 5));
        }
    }

    @Test
    void unrecordedParentsCountTowardInbreeding() {
        UUID ghost = id(), inbred = animal(ghost, ghost), child = animal(inbred, null), sibling = animal(inbred, null);
        assertEquals(0.75, PairCoancestry.of(records, inbred, inbred).orElseThrow());
        assertEquals(0.1875, PairCoancestry.of(records, child, sibling).orElseThrow());
        assertEquals(0.0, PairCoancestry.of(records, child, id()).orElseThrow());
    }

    @Test
    void leavesDamagedLoopsToKinship() {
        UUID a = id(), b = id(), child = animal(a, b);
        animal(a, b, null);
        animal(b, a, null);
        assertTrue(PairCoancestry.of(records, child, a).isEmpty());
        assertEquals(new Kinship(records).coancestry(child, a), new Kinship(records).pairInbreeding(child, a));
        assertEquals(0.0, new Kinship(records).pairInbreeding(null, a));
    }
}

package com.egakh.familytree.appraisal;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.HorseStats;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AppraisalAccessTest {
    private static final UUID ALEX = new UUID(1, 1);
    private static final UUID SAM = new UUID(2, 2);
    private final Map<UUID, AnimalRecord> records = new HashMap<>();
    private long next = 1;

    private AnimalRecord horse(UUID owner, AnimalRecord a, AnimalRecord b, double speed) {
        AnimalRecord record = new AnimalRecord(new UUID(9, next++), "minecraft:horse", "Horse " + next, false,
                a == null ? null : a.id(), b == null ? null : b.id(), 1, 1, false, null, null, owner, "Owner", null,
                new AnimalRecord.LastSeen(10, 64, 10, "minecraft:overworld", 1), null);
        record.setHorseStats(new HorseStats(speed, 0.6, 22.0, null));
        records.put(record.id(), record);
        return record;
    }

    @Test void ownersSeeTheirMountsAndOthersFollowTheViewPolicy() {
        AnimalRecord mine = horse(ALEX, null, null, 0.2);
        assertTrue(AppraisalAccess.visible(ALEX, false, mine, ALEX));
        assertFalse(AppraisalAccess.visible(SAM, false, mine, ALEX), "OWN_ONLY or a denied familytree.others.view hides it");
        assertTrue(AppraisalAccess.visible(SAM, true, mine, ALEX), "EVERYONE_ALL or familytree.others.view shows it");
    }

    @Test void theRecordDecidesEvenWhenTheLiveOwnerDiffers() {
        AnimalRecord mine = horse(ALEX, null, null, 0.2);
        assertFalse(AppraisalAccess.visible(SAM, false, mine, SAM));
    }

    @Test void unrecordedMountsAreOpenUntilSomeoneOwnsThem() {
        assertTrue(AppraisalAccess.visible(SAM, false, null, null));
        assertTrue(AppraisalAccess.visible(SAM, false, null, SAM));
        assertFalse(AppraisalAccess.visible(SAM, false, null, ALEX));
        assertTrue(AppraisalAccess.visible(SAM, true, null, ALEX));
    }

    @Test void hiddenParentsCountAsUnknown() {
        AnimalRecord sire = horse(ALEX, null, null, 0.21);
        AnimalRecord dam = horse(SAM, null, null, 0.23);
        AnimalRecord foal = horse(ALEX, sire, dam, 0.25);
        AppraisalAccess.Parents parents = AppraisalAccess.parents(ALEX, false, foal, records::get);
        assertEquals(0.21, parents.parentA().speed());
        assertNull(parents.parentB(), "Sam's mare stays hidden from Alex");
        AppraisalAccess.Parents all = AppraisalAccess.parents(ALEX, true, foal, records::get);
        assertEquals(0.23, all.parentB().speed());
    }

    @Test void missingRecordsMeanUnknownParents() {
        AnimalRecord foal = horse(ALEX, null, null, 0.25);
        foal.setParents(new UUID(7, 7), null);
        AppraisalAccess.Parents parents = AppraisalAccess.parents(ALEX, true, foal, records::get);
        assertNull(parents.parentA());
        assertNull(parents.parentB());
        assertEquals(new AppraisalAccess.Parents(null, null), AppraisalAccess.parents(ALEX, true, null, records::get));
    }
}

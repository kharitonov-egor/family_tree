package com.egakh.familytree.appraisal;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.HorseStats;
import com.egakh.familytree.permissions.PetAccess;

import java.util.UUID;
import java.util.function.Function;

/**
 * Who may appraise a loaded mount. A recorded animal follows the browser's view rule, so viewPolicy and
 * familytree.others.view decide for animals owned by someone else. An unrecorded mount is open to everyone while
 * it has no owner, and otherwise follows the same rule by its owner. Parents count only when the viewer may see them.
 */
public final class AppraisalAccess {
    public record Parents(HorseStats parentA, HorseStats parentB) {}

    private AppraisalAccess() {}

    public static boolean visible(UUID viewer, boolean viewAll, AnimalRecord record, UUID liveOwner) {
        if (record != null) return PetAccess.canView(record, viewer, viewAll);
        return liveOwner == null || viewAll || liveOwner.equals(viewer);
    }

    /** Assumes {@link #visible} already passed. Hidden and missing parents come back null, as unknown. */
    public static Parents parents(UUID viewer, boolean viewAll, AnimalRecord record, Function<UUID, AnimalRecord> records) {
        if (record == null) return new Parents(null, null);
        return new Parents(parentStats(viewer, viewAll, record.parentA(), records),
                parentStats(viewer, viewAll, record.parentB(), records));
    }

    private static HorseStats parentStats(UUID viewer, boolean viewAll, UUID id, Function<UUID, AnimalRecord> records) {
        AnimalRecord parent = id == null ? null : records.apply(id);
        return PetAccess.canView(parent, viewer, viewAll) ? parent.horseStats() : null;
    }
}

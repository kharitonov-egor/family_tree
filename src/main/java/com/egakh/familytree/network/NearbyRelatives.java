package com.egakh.familytree.network;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.network.payloads.RelativesResult;
import com.egakh.familytree.permissions.PetAccess;
import com.egakh.familytree.util.CloseRelation;
import com.egakh.familytree.util.Kinship;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

/**
 * Answers a relatives request for one viewer. The viewer sees the same records as in the Family Tree screens, and
 * only animals loaded within {@link #RANGE} blocks of them. The reply names relatives by entity UUID and never by position.
 */
public final class NearbyRelatives {
    public static final double RANGE = 64.0;
    public static final int MAX_NAME_LENGTH = 64;

    private NearbyRelatives() {}

    /**
     * {@code nearby} maps each animal loaded within {@link #RANGE} blocks of the viewer to its squared distance.
     * {@code lookup} finds any record by ID. Only the target, the nearby animals, and their parents are read,
     * so the cost follows the number of animals in range rather than the size of the history.
     */
    public static RelativesResult answer(UUID requestId, UUID targetId, UUID viewer, boolean viewAll,
                                         Function<UUID, AnimalRecord> lookup, Map<UUID, Double> nearby) {
        Function<UUID, AnimalRecord> visible = id -> {
            AnimalRecord record = id == null ? null : lookup.apply(id);
            return PetAccess.canView(record, viewer, viewAll) ? record : null;
        };
        AnimalRecord target = visible.apply(targetId);
        Double targetDistance = targetId == null ? null : nearby.get(targetId);
        if (target == null || targetDistance == null || targetDistance > RANGE * RANGE)
            return RelativesResult.empty(requestId, targetId, RelativesResult.Status.NOT_TRACKED);
        Map<UUID, AnimalRecord> candidates = new HashMap<>();
        for (Map.Entry<UUID, Double> loaded : nearby.entrySet()) {
            AnimalRecord record = loaded.getValue() <= RANGE * RANGE ? visible.apply(loaded.getKey()) : null;
            if (record != null && !record.id().equals(targetId)) candidates.put(record.id(), record);
        }
        Kinship kinship = new Kinship(ancestry(target, candidates.values(), lookup, visible));
        record Found(AnimalRecord record, CloseRelation relation, double distanceSq) {}
        List<Found> found = new ArrayList<>();
        for (AnimalRecord record : candidates.values()) {
            CloseRelation relation = CloseRelation.of(siblingHalf(kinship.relation(record.id(), targetId), record, target));
            if (relation != null) found.add(new Found(record, relation, nearby.get(record.id())));
        }
        found.sort(Comparator.comparingInt((Found relative) -> relative.relation().ordinal())
                .thenComparingDouble(Found::distanceSq).thenComparing(relative -> relative.record().id()));
        List<RelativesResult.Relative> shown = found.stream().limit(RelativesResult.MAX_RELATIVES)
                .map(relative -> new RelativesResult.Relative(relative.record().id(), relative.relation().ordinal(),
                        shorten(relative.record().name()))).toList();
        return new RelativesResult(requestId, targetId, RelativesResult.Status.FOUND.ordinal(), shorten(target.name()),
                found.size(), shown);
    }

    /**
     * The target, the candidates, and their parents. A close relative is at most two steps away, so nothing older can
     * add one, and each parent's own links already name the grandparents. A parent
     * the viewer can't see is cut from the copy Kinship gets, so it never links two animals. A parent ID without any
     * record stays, as it does in the Family Tree screens.
     */
    private static Map<UUID, AnimalRecord> ancestry(AnimalRecord target, Collection<AnimalRecord> candidates,
                                                    Function<UUID, AnimalRecord> lookup, Function<UUID, AnimalRecord> visible) {
        Map<UUID, AnimalRecord> lineage = new HashMap<>();
        List<AnimalRecord> level = new ArrayList<>(candidates);
        level.add(target);
        for (int step = 0; step < 2; step++) {
            List<AnimalRecord> parents = new ArrayList<>();
            for (AnimalRecord record : level) {
                if (lineage.containsKey(record.id())) continue;
                UUID parentA = shownParent(record.parentA(), lookup, visible, parents);
                UUID parentB = shownParent(record.parentB(), lookup, visible, parents);
                boolean cut = !Objects.equals(parentA, record.parentA()) || !Objects.equals(parentB, record.parentB());
                lineage.put(record.id(), cut ? withParents(record, parentA, parentB) : record);
            }
            level = parents;
        }
        return lineage;
    }

    /**
     * Siblings linked through a parent the viewer sees are full or half by both animals' own parent IDs, which every
     * snapshot already carries, so cutting a hidden second parent doesn't turn half siblings into plain siblings.
     */
    private static Kinship.Relation siblingHalf(Kinship.Relation relation, AnimalRecord a, AnimalRecord b) {
        if (relation.kind() != Kinship.Kind.SIBLING || relation.half() != Kinship.Half.UNKNOWN) return relation;
        if (a.parentA() == null || a.parentB() == null || b.parentA() == null || b.parentB() == null) return relation;
        int shared = 0;
        for (UUID parent : new UUID[]{a.parentA(), a.parentB()})
            if (parent.equals(b.parentA()) || parent.equals(b.parentB())) shared++;
        Kinship.Half half = shared >= 2 ? Kinship.Half.FULL : Kinship.Half.HALF;
        return new Kinship.Relation(relation.kind(), relation.up(), relation.down(), half, relation.commonAncestors());
    }

    private static UUID shownParent(UUID parent, Function<UUID, AnimalRecord> lookup, Function<UUID, AnimalRecord> visible,
                                    List<AnimalRecord> parents) {
        if (parent == null) return null;
        AnimalRecord found = visible.apply(parent);
        if (found != null) {
            parents.add(found);
            return parent;
        }
        return lookup.apply(parent) == null ? parent : null;
    }

    private static AnimalRecord withParents(AnimalRecord record, UUID parentA, UUID parentB) {
        AnimalRecord copy = new AnimalRecord(record.id(), record.speciesId(), record.originalName(), record.nameAutogenerated(),
                parentA, parentB, record.birthWorldDay(), record.birthEpochMillis(), record.deceased(), record.deathWorldDay(),
                record.deathEpochMillis(), record.ownerId(), record.ownerName(), record.variantId(), null, null);
        copy.setTreeName(record.treeName());
        return copy;
    }

    /** The action bar line after a reply: how many relatives are nearby, or that none are. */
    public static Component summary(RelativesResult result) {
        if (result.total() == 0) return Component.translatable("familytree.relatives.none", result.targetName());
        if (result.total() > result.relatives().size())
            return Component.translatable("familytree.relatives.count_capped", result.targetName(), result.total(), result.relatives().size());
        return Component.translatable("familytree.relatives.count", result.targetName(), result.total());
    }

    private static String shorten(String name) {
        if (name == null) return "";
        return name.length() > MAX_NAME_LENGTH ? name.substring(0, MAX_NAME_LENGTH) : name;
    }
}

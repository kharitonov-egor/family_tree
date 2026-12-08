package com.egakh.familytree.plugin.placeholders;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.map.PetMarkers;
import com.egakh.familytree.permissions.PetAccess;
import com.egakh.familytree.util.PetNames;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The values behind {@code %familytree_...%}. Every answer a viewer may not have comes back as {@link #NOTHING},
 * whether the pet belongs to someone else, doesn't exist, shares its name, or has no known position, so a
 * placeholder never tells a player about another player's pets.
 */
public final class PetPlaceholders {
    public static final String NOTHING = "";
    public static final List<String> NAMES = List.of("pets", "pets_living", "location_<name>", "dimension_<name>");
    private static final String LOCATION = "location_";
    private static final String DIMENSION = "dimension_";

    private PetPlaceholders() {}

    /** What the viewer's permission nodes allow, read once per request. */
    public record Viewer(UUID id, boolean use, boolean locate, boolean viewAll, boolean manageAll) {}

    public static String resolve(String params, Collection<AnimalRecord> records, boolean readable, Viewer viewer,
                                 Function<AnimalRecord, PetMarkers.Position> position) {
        if (params == null || viewer == null || viewer.id() == null || !readable || !viewer.use()) return NOTHING;
        String lower = params.toLowerCase(Locale.ROOT);
        if (lower.equals("pets")) return Long.toString(count(records, viewer, record -> true));
        if (lower.equals("pets_living")) return Long.toString(count(records, viewer, record -> !record.deceased()));
        if (lower.startsWith(LOCATION)) return located(params.substring(LOCATION.length()), records, viewer, position, false);
        if (lower.startsWith(DIMENSION)) return located(params.substring(DIMENSION.length()), records, viewer, position, true);
        return NOTHING;
    }

    /** The records the viewer owns, living and deceased, as {@code /familytree list} shows a player their own pets. */
    private static long count(Collection<AnimalRecord> records, Viewer viewer, Predicate<AnimalRecord> which) {
        return records.stream().filter(record -> viewer.id().equals(record.ownerId())).filter(which).count();
    }

    /** Locate's rules: the familytree.locate node, then a pet the viewer owns or may manage, named without ambiguity. */
    private static String located(String name, Collection<AnimalRecord> records, Viewer viewer,
                                  Function<AnimalRecord, PetMarkers.Position> position, boolean dimension) {
        if (!viewer.locate() || name.isBlank()) return NOTHING;
        PetNames.Lookup lookup = PetNames.find(records, name,
                record -> PetAccess.canView(record, viewer.id(), viewer.viewAll()),
                record -> PetAccess.canManage(record, viewer.id(), viewer.manageAll()));
        AnimalRecord pet = lookup.pet();
        if (pet == null) return NOTHING;
        PetMarkers.Position where = position.apply(pet);
        if (where == null) return NOTHING;
        if (dimension) return where.dimension() == null ? NOTHING : where.dimension();
        return Math.round(where.x()) + ", " + Math.round(where.y()) + ", " + Math.round(where.z());
    }
}

package com.egakh.familytree.map;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.FarmRecords;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Which pets the web map may show. A web map's viewers are anonymous, so a marker needs its owner's opt-in: living
 * pets and named animals of owners in {@link MapOptIns}, whose owner still passes {@code ownerAllowed}, at a known
 * position. Unnamed farm animals stay off the map so a breeder's pens don't bury the pets.
 */
public final class PetMarkers {
    public static final int MAX_MARKERS = 2_000;
    public static final String SET_ID = "familytree-pets";

    private PetMarkers() {}

    public record Position(double x, double y, double z, String dimension) {}

    public record Marker(UUID id, String name, String speciesId, String ownerName, Position position) {
        public String key() {
            return "familytree-" + id;
        }
    }

    public static boolean eligible(AnimalRecord record, MapOptIns optIns, Predicate<UUID> ownerAllowed) {
        UUID owner = record.ownerId();
        return owner != null && !record.deceased() && optIns.contains(owner) && !FarmRecords.unnamedFarm(record)
                && ownerAllowed.test(owner);
    }

    /** {@code position} gives a loaded pet's live position or its last known one, and never loads a chunk. */
    public static List<Marker> select(Collection<AnimalRecord> records, MapOptIns optIns, Predicate<UUID> ownerAllowed,
                                      Function<AnimalRecord, Position> position) {
        List<AnimalRecord> shown = records.stream().filter(record -> eligible(record, optIns, ownerAllowed))
                .sorted(Comparator.comparing(AnimalRecord::id)).toList();
        List<Marker> markers = new ArrayList<>();
        for (AnimalRecord record : shown) {
            if (markers.size() >= MAX_MARKERS) break;
            Position where = position.apply(record);
            if (where == null || where.dimension() == null) continue;
            markers.add(new Marker(record.id(), record.name(), record.speciesId(), record.ownerName(), where));
        }
        return markers;
    }

    public static Position lastSeen(AnimalRecord record) {
        AnimalRecord.LastSeen seen = record.lastSeen();
        return seen == null ? null : new Position(seen.x(), seen.y(), seen.z(), seen.dimension());
    }

    /** BlueMap draws a marker's label as text but its detail as HTML, so names reach the detail escaped. */
    public static String detail(String template, Marker marker, String speciesName) {
        String owner = marker.ownerName() != null ? marker.ownerName() : "?";
        return String.format(Locale.ROOT, template, html(marker.name()), html(speciesName), html(owner));
    }

    public static String label(Marker marker) {
        return marker.name().replace("<", "").replace(">", "");
    }

    static String html(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}

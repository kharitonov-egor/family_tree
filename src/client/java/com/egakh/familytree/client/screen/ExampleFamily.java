package com.egakh.familytree.client.screen;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.HorseStats;
import com.egakh.familytree.network.payloads.FamilyTreeSnapshotPayload;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Six made-up horses over three generations, shown while a history is near-empty. The records exist only on the
 * client. They have no owner and no position, and a tree built from them disables every action that would reach the
 * server or write a file.
 */
public final class ExampleFamily {
    static final long WORLD_DAY = 120;
    private static final Set<UUID> IDS = Stream.of("Comet", "Dusk", "Sable", "Ember", "Nova", "Pip")
            .map(ExampleFamily::id).collect(Collectors.toUnmodifiableSet());

    private ExampleFamily() {}

    /** Ember sits in the middle generation, so its tree shows its parents and its foals. */
    static UUID focus() {
        return id("Ember");
    }

    /** A fresh copy each time, so nothing done to one screen's records carries over to the next. */
    static FamilyTreeSnapshotPayload snapshot() {
        return new FamilyTreeSnapshotPayload(records(), WORLD_DAY, 0L, false, false, false);
    }

    static List<AnimalRecord> records() {
        AnimalRecord comet = horse("Comet", null, null, 2, "chestnut/white", 0.2400, 0.70, 26.0);
        AnimalRecord dusk = horse("Dusk", null, null, 3, "black/none", 0.2100, 0.80, 22.0);
        AnimalRecord sable = horse("Sable", null, null, 10, "gray/white_dots", 0.2300, 0.65, 28.0);
        AnimalRecord ember = horse("Ember", comet, dusk, 40, "chestnut/none", 0.2550, 0.76, 25.0);
        AnimalRecord nova = horse("Nova", ember, sable, 96, "gray/white", 0.2800, 0.78, 27.0);
        AnimalRecord pip = horse("Pip", ember, sable, 98, "chestnut/white_dots", 0.2200, 0.62, 21.0);
        dusk.markDeceased(70, 0L, new AnimalRecord.DeathCause(null, "fall"));
        return List.of(comet, dusk, sable, ember, nova, pip);
    }

    public static boolean isExample(UUID id) {
        return id != null && IDS.contains(id);
    }

    /** Any example record makes the whole snapshot read-only, so a mix can never send an edit. */
    public static boolean readOnly(FamilyTreeSnapshotPayload snapshot) {
        return snapshot != null && snapshot.records().stream().anyMatch(record -> isExample(record.id()));
    }

    private static AnimalRecord horse(String name, AnimalRecord a, AnimalRecord b, long birthDay, String variant,
                                      double speed, double jump, double health) {
        AnimalRecord record = new AnimalRecord(id(name), "minecraft:horse", name, false,
                a == null ? null : a.id(), b == null ? null : b.id(), birthDay, 0L, false, null, null,
                null, null, variant, null, null);
        record.setHorseStats(new HorseStats(speed, jump, health, null));
        return record;
    }

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("familytree:example/" + name).getBytes(StandardCharsets.UTF_8));
    }
}

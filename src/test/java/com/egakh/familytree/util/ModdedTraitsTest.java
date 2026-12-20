package com.egakh.familytree.util;

import com.egakh.familytree.data.AnimalRecord;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** The layouts are the ones SWEM 1.6.6, 1.6.14, 7.0.1, and Realistic Horse Genetics 13.5 wrote on test servers. */
class ModdedTraitsTest {
    private static final UUID SIRE = UUID.fromString("3b25a286-a916-4e33-9848-a986d92fa055");
    private static final UUID DAM = UUID.fromString("50962d7b-cf47-4f5e-b8af-0ac896ead91b");
    private static final String SWEM_6 = "swem:swem_horse", SWEM_7 = "swem:horse";

    @Test void swemBehaviorsNameTheCoatAndBothParents() {
        CompoundTag lineage = new CompoundTag();
        lineage.putIntArray("Sire", UUIDUtil.uuidToIntArray(SIRE));
        lineage.putIntArray("Dam", UUIDUtil.uuidToIntArray(DAM));
        lineage.put("Offsprings", new ListTag());
        CompoundTag lineageBehavior = behavior("swem:lineage");
        lineageBehavior.put("Data", lineage);
        CompoundTag coat = behavior("swem:coat");
        coat.putString("Coat", "swem:foal_black_0_arishant");
        ListTag behaviors = new ListTag();
        behaviors.add(behavior("swem:breeding"));
        behaviors.add(lineageBehavior);
        behaviors.add(coat);
        CompoundTag saved = new CompoundTag();
        saved.put("Behaviors", behaviors);

        ModdedTraits.Traits traits = ModdedTraits.parse(SWEM_6, saved);
        assertEquals("swem:foal_black_0_arishant", traits.variant());
        assertEquals(SIRE, traits.sire());
        assertEquals(DAM, traits.dam());
        assertFalse(traits.coatless());
        assertTrue(traits.hasParent());
    }

    @Test void aSummonedSwemHorseHasACoatAndNoParents() {
        CompoundTag coat = behavior("swem:coat");
        coat.putString("Coat", "swem:chestnut");
        CompoundTag lineage = behavior("swem:lineage");
        lineage.put("Data", new CompoundTag());
        ListTag behaviors = new ListTag();
        behaviors.add(coat);
        behaviors.add(lineage);
        CompoundTag saved = new CompoundTag();
        saved.put("Behaviors", behaviors);

        ModdedTraits.Traits traits = ModdedTraits.parse(SWEM_6, saved);
        assertEquals("swem:chestnut", traits.variant());
        assertFalse(traits.hasParent());
    }

    @Test void starWormCoreNamesTheCoatAndBothParents() {
        CompoundTag components = new CompoundTag();
        components.putString("swcore:coat", "swem:foal_gray_2_arishant");
        components.put("swcore:lineage/sire", optional(SIRE));
        components.put("swcore:lineage/dam", optional(DAM));

        ModdedTraits.Traits traits = ModdedTraits.parse(SWEM_7, attached(components));
        assertEquals("swem:foal_gray_2_arishant", traits.variant());
        assertEquals(SIRE, traits.sire());
        assertEquals(DAM, traits.dam());
        assertFalse(traits.coatless());
    }

    @Test void aHorseColoredFromGenesHasNoCoat() {
        CompoundTag components = new CompoundTag();
        components.putString("swcore:coat", "swcore:none");
        components.putString("swcore:genetics/genes", "E=E/e A=a/a Cr=n/n");
        components.put("swcore:lineage/sire", new ListTag());
        components.put("swcore:lineage/dam", new ListTag());

        ModdedTraits.Traits traits = ModdedTraits.parse(SWEM_7, attached(components));
        assertNull(traits.variant());
        assertTrue(traits.coatless(), "A foal coat saved earlier must not outlive the foal");
        assertFalse(traits.hasParent());
    }

    @Test void savedDataInAnotherLayoutChangesNothing() {
        assertNull(ModdedTraits.parse(SWEM_7, new CompoundTag()));
        CompoundTag renamed = new CompoundTag();
        renamed.put("neoforge:attachments", new CompoundTag());
        assertNull(ModdedTraits.parse(SWEM_7, renamed));
    }

    @Test void realisticHorseGeneticsNamesBothParentsAndNoCoat() {
        CompoundTag saved = new CompoundTag();
        saved.putIntArray("MotherUUID", UUIDUtil.uuidToIntArray(DAM));
        saved.putIntArray("FatherUUID", UUIDUtil.uuidToIntArray(SIRE));
        saved.putString("Genes", "M0000040402");

        ModdedTraits.Traits traits = ModdedTraits.parse("horse_colors:horse_felinoid", saved);
        assertEquals(SIRE, traits.sire());
        assertEquals(DAM, traits.dam());
        assertNull(traits.variant());
        assertFalse(traits.coatless());
        assertFalse(ModdedTraits.parse("horse_colors:mule", new CompoundTag()).hasParent(), "A spawned horse has no parents");
    }

    @Test void brokenValuesAreIgnored() {
        CompoundTag components = new CompoundTag();
        components.putString("swcore:coat", "x".repeat(129));
        components.putIntArray("swcore:lineage/sire", new int[]{1, 2, 3});
        ListTag twoDams = optional(DAM);
        twoDams.add(new IntArrayTag(UUIDUtil.uuidToIntArray(SIRE)));
        components.put("swcore:lineage/dam", twoDams);

        ModdedTraits.Traits traits = ModdedTraits.parse(SWEM_7, attached(components));
        assertNull(traits.variant());
        assertFalse(traits.coatless(), "An unreadable coat is not proof the horse has none");
        assertFalse(traits.hasParent());
    }

    @Test void onlyTheKnownModsAreRead() {
        assertTrue(ModdedTraits.reads("swem:swem_horse"));
        assertTrue(ModdedTraits.reads("swem:horse"), "SWEM 7 renamed its horse");
        assertTrue(ModdedTraits.reads("horse_colors:horse_felinoid"));
        assertTrue(ModdedTraits.reads("horse_colors:donkey"));
        assertFalse(ModdedTraits.reads("minecraft:horse"));
        assertFalse(ModdedTraits.reads("dragnlivestock:o_horse"), "Its foals come from Minecraft's own breeding");
        assertFalse(ModdedTraits.managesStats("minecraft:horse"));
        assertFalse(ModdedTraits.managesStats("horse_colors:horse_felinoid"), "Its stats are plain attributes");
        assertTrue(ModdedTraits.managesStats("swem:horse"));
    }

    @Test void aRecordWithoutParentsTakesTheOnesItsModSaved() {
        AnimalRecord foal = record(UUID.randomUUID(), null, null);
        ModdedTraits.Lineage lineage = ModdedTraits.lineageFor(foal, new ModdedTraits.Traits(null, false, SIRE, DAM), id -> null);
        assertEquals(new ModdedTraits.Lineage(SIRE, DAM), lineage);
        assertEquals(new ModdedTraits.Lineage(null, DAM),
                ModdedTraits.lineageFor(foal, new ModdedTraits.Traits(null, false, null, DAM), id -> null));
    }

    @Test void parentsAPlayerRemovedStayRemoved() {
        ModdedTraits.Traits saved = new ModdedTraits.Traits("swem:black", false, SIRE, DAM);
        AnimalRecord foal = record(UUID.randomUUID(), null, null);
        foal.setParents(SIRE, DAM);
        foal.setParents(null, null);
        assertTrue(foal.parentsCleared());
        assertNull(ModdedTraits.lineageFor(foal, saved, id -> null), "the horse's NBT still names both after unpair");

        foal.setParents(SIRE, null);
        assertFalse(foal.parentsCleared());
        assertNull(ModdedTraits.lineageFor(foal, saved, id -> null), "one parent a player kept is not completed");
    }

    @Test void parentsAPlayerPickedAndBrokenLineagesAreLeftAlone() {
        ModdedTraits.Traits saved = new ModdedTraits.Traits(null, false, SIRE, DAM);
        UUID picked = UUID.randomUUID();
        assertNull(ModdedTraits.lineageFor(record(UUID.randomUUID(), picked, null), saved, id -> null));
        assertNull(ModdedTraits.lineageFor(record(UUID.randomUUID(), null, null), null, id -> null));
        assertNull(ModdedTraits.lineageFor(null, saved, id -> null));
        assertNull(ModdedTraits.lineageFor(record(SIRE, null, null), new ModdedTraits.Traits(null, false, SIRE, null), id -> null),
                "a horse is not its own sire");
        assertEquals(new ModdedTraits.Lineage(SIRE, null),
                ModdedTraits.lineageFor(record(UUID.randomUUID(), null, null), new ModdedTraits.Traits(null, false, SIRE, SIRE), id -> null));

        UUID foal = UUID.randomUUID();
        AnimalRecord sire = record(SIRE, foal, null);
        assertNull(ModdedTraits.lineageFor(record(foal, null, null), saved, id -> SIRE.equals(id) ? sire : null),
                "the saved sire is already this foal's child");
    }

    private static AnimalRecord record(UUID id, UUID parentA, UUID parentB) {
        return new AnimalRecord(id, SWEM_6, "Burger", true, parentA, parentB, 0, 0, false, null, null,
                null, null, null, null, null);
    }

    private static CompoundTag behavior(String id) {
        CompoundTag behavior = new CompoundTag();
        behavior.putString("Id", id);
        return behavior;
    }

    private static ListTag optional(UUID id) {
        ListTag list = new ListTag();
        list.add(new IntArrayTag(UUIDUtil.uuidToIntArray(id)));
        return list;
    }

    private static CompoundTag attached(CompoundTag components) {
        CompoundTag attachments = new CompoundTag();
        attachments.put("swcore:components", components);
        CompoundTag saved = new CompoundTag();
        saved.put("neoforge:attachments", attachments);
        return saved;
    }
}

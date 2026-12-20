package com.egakh.familytree.util;

import com.egakh.familytree.FamilyTreeMod;
import com.egakh.familytree.data.AnimalRecord;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/**
 * Coat and parents of an animal whose mod keeps them in its own saved data. Star Worm Equestrian and Realistic
 * Horse Genetics spawn the foal themselves after a pregnancy, so Minecraft's breeding method never finishes,
 * and SWEM's coats are not Minecraft variants. Their horses carry this data in NBT, read here without the mods'
 * classes.
 */
public final class ModdedTraits {
    private static final int LONGEST_VARIANT = 128;
    private static final String NO_COAT = "swcore:none";
    private static final String HORSE_GENETICS = "horse_colors:";
    private static final AtomicBoolean WARNED = new AtomicBoolean();

    /**
     * A null variant or parent is one the mod did not save. {@code coatless} is true when the mod says the horse
     * has no coat, as SWEM 7 does for a grown horse it colors from genes, so a foal coat saved earlier is stale.
     */
    public record Traits(String variant, boolean coatless, UUID sire, UUID dam) {
        public boolean hasParent() {
            return sire != null || dam != null;
        }
    }

    /** The parents to write into a record. Either may be null. */
    public record Lineage(UUID sire, UUID dam) {}

    private ModdedTraits() {}

    /**
     * The parents a record takes from what its mod saved, or null to leave the record alone. Only a record that
     * never had parents is filled. Parents a player picked stay, and so does a player's choice to remove them,
     * because the horse's own data still names both after {@code /familytree unpair}.
     */
    public static Lineage lineageFor(AnimalRecord record, Traits traits, Function<UUID, AnimalRecord> lookup) {
        if (record == null || traits == null || !traits.hasParent() || record.parentsCleared()
                || record.parentA() != null || record.parentB() != null) return null;
        UUID id = record.id();
        UUID sire = id.equals(traits.sire()) ? null : traits.sire();
        UUID dam = id.equals(traits.dam()) || traits.dam() != null && traits.dam().equals(sire) ? null : traits.dam();
        return sire == null && dam == null || Genealogy.wouldCreateCycle(id, sire, dam, lookup) ? null
                : new Lineage(sire, dam);
    }

    public static boolean reads(String species) {
        return VariantRules.SWEM_HORSES.contains(species) || species.startsWith(HORSE_GENETICS);
    }

    /**
     * SWEM sets a horse's speed attribute to its current gait and its jump and health to trained levels, so
     * none of them is a stat a foal inherits.
     */
    public static boolean managesStats(String species) {
        return VariantRules.SWEM_HORSES.contains(species);
    }

    public static Traits read(Entity entity) {
        String species = PetFilter.species(entity);
        if (!reads(species)) return null;
        CompoundTag saved = saved(entity);
        return saved == null ? null : parse(species, saved);
    }

    /**
     * SWEM 7 keeps its data in Star Worm Core's attachment. Older builds keep a list of behaviors. Returns null for
     * saved data in neither layout, so a future SWEM that moves its data changes no record. Realistic Horse
     * Genetics saves both parents on the foal and colors it from genes, so it has no coat to name.
     */
    public static Traits parse(String species, CompoundTag saved) {
        if (species.startsWith(HORSE_GENETICS))
            return new Traits(null, false, id(saved.get("FatherUUID")), id(saved.get("MotherUUID")));
        if (saved.get("neoforge:attachments") instanceof CompoundTag attachments
                && attachments.get("swcore:components") instanceof CompoundTag components) {
            String coat = variant(components.get("swcore:coat"));
            boolean coatless = NO_COAT.equals(coat);
            return new Traits(coatless ? null : coat, coatless,
                    optionalId(components.get("swcore:lineage/sire")), optionalId(components.get("swcore:lineage/dam")));
        }
        if (!(saved.get("Behaviors") instanceof ListTag behaviors)) return null;
        String coat = null;
        UUID sire = null, dam = null;
        for (Tag entry : behaviors) {
            if (!(entry instanceof CompoundTag behavior)) continue;
            String id = text(behavior.get("Id"));
            if ("swem:coat".equals(id)) {
                coat = variant(behavior.get("Coat"));
            } else if ("swem:lineage".equals(id) && behavior.get("Data") instanceof CompoundTag lineage) {
                sire = id(lineage.get("Sire"));
                dam = id(lineage.get("Dam"));
            }
        }
        return new Traits(coat, false, sire, dam);
    }

    /**
     * Gives a preview entity its coat. SWEM 1.6 syncs the coat ID to clients in a data value its coat behavior
     * names. SWEM 7 has no such value and colors most horses from genes that Family Tree does not record, so its
     * previews keep the default look.
     */
    @SuppressWarnings("unchecked")
    public static boolean apply(Entity entity, String variant) {
        if (variant == null || !VariantRules.SWEM_HORSES.contains(PetFilter.species(entity))) return false;
        try {
            Object behavior = entity.getClass().getMethod("getCoatBehavior").invoke(entity);
            if (!(behavior.getClass().getField("COAT").get(null) instanceof EntityDataAccessor<?> coat)
                    || !(entity.getEntityData().get(coat) instanceof String)) return false;
            entity.getEntityData().set((EntityDataAccessor<String>) coat, variant);
            return true;
        } catch (ReflectiveOperationException | RuntimeException unsupported) {
            return false;
        }
    }

    private static CompoundTag saved(Entity entity) {
        //? if <1.21.6 {
        /*try {
            return entity.saveWithoutId(new CompoundTag());
        } catch (RuntimeException failure) {
            if (WARNED.compareAndSet(false, true))
                FamilyTreeMod.LOGGER.warn("Could not read the saved data of {}. Its coat and parents stay unknown.",
                        PetFilter.species(entity), failure);
            return null;
        }
        *///?} else {
        return null;
        //?}
    }

    private static String variant(Tag tag) {
        String text = text(tag);
        return text == null || text.isBlank() || text.length() > LONGEST_VARIANT ? null : text;
    }

    private static String text(Tag tag) {
        //? if >=1.21.5 {
        return tag instanceof StringTag string ? string.value() : null;
        //?} else {
        /*return tag instanceof StringTag string ? string.getAsString() : null;
        *///?}
    }

    /** Star Worm Core saves an optional UUID as a list that is empty or holds one UUID. */
    private static UUID optionalId(Tag tag) {
        return tag instanceof ListTag list && list.size() == 1 ? id(list.get(0)) : null;
    }

    private static UUID id(Tag tag) {
        if (!(tag instanceof IntArrayTag ints)) return null;
        int[] parts = ints.getAsIntArray();
        return parts.length == 4 ? UUIDUtil.uuidFromIntArray(parts) : null;
    }
}

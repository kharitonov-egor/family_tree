package com.egakh.familytree.util;

import com.egakh.familytree.data.AnimalRecord;

public final class PetRelations {
    private PetRelations() {}

    public static boolean speciesMatch(AnimalRecord a, AnimalRecord b, AnimalRecord child) {
        return speciesMatch(a.speciesId(), b.speciesId(), child.speciesId());
    }

    /** Whether one parent of this species can appear in some valid pairing for the child. */
    public static boolean mayBeParent(String parent, String child) {
        return kind(parent).equals(kind(child)) || child.equals("minecraft:mule")
                && (parent.equals("minecraft:horse") || parent.equals("minecraft:donkey"));
    }

    public static boolean speciesMatch(String a, String b, String child) {
        if (kind(a).equals(kind(b)) && kind(a).equals(kind(child))) return true;
        return child.equals("minecraft:mule")
                && ((a.equals("minecraft:horse") && b.equals("minecraft:donkey"))
                || (a.equals("minecraft:donkey") && b.equals("minecraft:horse")));
    }

    /** SWEM 7 renamed its horse, and a horse that died before the upgrade keeps the old ID in its record. */
    private static String kind(String species) {
        return VariantRules.SWEM_HORSES.contains(species) ? "swem:horse" : species;
    }
}

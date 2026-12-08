package com.egakh.familytree.util;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.menu.FamilyIndex;
import com.egakh.familytree.permissions.PetAccess;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class OnboardingTest {
    private static final UUID KAI = new UUID(7, 1), ALEX = new UUID(7, 2);

    private static AnimalRecord wolf(long id, UUID owner, AnimalRecord a, AnimalRecord b) {
        return new AnimalRecord(new UUID(0, id), "minecraft:wolf", "Wolf " + id, false, a == null ? null : a.id(),
                b == null ? null : b.id(), 1, 2, false, null, null, owner, null, null, null, null);
    }

    private static Predicate<AnimalRecord> editableBy(UUID player, boolean operator) {
        return pet -> PetAccess.canManage(pet, player, operator);
    }

    @Test
    void anEmptyHistoryShowsTheExampleButHasNothingToGiveParentsTo() {
        List<AnimalRecord> none = List.of();
        assertTrue(Onboarding.nearEmpty(none));
        assertTrue(Onboarding.showExample(none, ""));
        assertFalse(Onboarding.suggestAddParents(none, editableBy(KAI, true)));
    }

    @Test
    void discoveredPetsWithoutParentsGetTheExampleAndTheAddParentsLine() {
        List<AnimalRecord> found = List.of(wolf(1, KAI, null, null), wolf(2, KAI, null, null));
        assertTrue(Onboarding.nearEmpty(found));
        assertTrue(Onboarding.showExample(found, "  "));
        assertTrue(Onboarding.suggestAddParents(found, editableBy(KAI, false)));
    }

    @Test
    void theLineNeedsAnAnimalThePlayerMayEdit() {
        List<AnimalRecord> someoneElses = List.of(wolf(1, ALEX, null, null));
        assertFalse(Onboarding.suggestAddParents(someoneElses, editableBy(KAI, false)));
        assertTrue(Onboarding.suggestAddParents(someoneElses, editableBy(KAI, true)), "operators may edit any animal");
    }

    @Test
    void oneRecordedParentEndsTheOnboarding() {
        AnimalRecord mother = wolf(1, KAI, null, null);
        AnimalRecord pup = new AnimalRecord(new UUID(0, 2), "minecraft:wolf", "Pup", false, mother.id(), null,
                1, 2, false, null, null, KAI, null, null, null, null);
        List<AnimalRecord> records = List.of(mother, pup);
        assertFalse(Onboarding.nearEmpty(records));
        assertFalse(Onboarding.showExample(records, ""));
        assertFalse(Onboarding.suggestAddParents(records, editableBy(KAI, true)));
    }

    @Test
    void aSearchHidesTheExample() {
        assertFalse(Onboarding.showExample(List.of(wolf(1, KAI, null, null)), "rex"));
    }

    @Test
    void theChestMenuJudgesOnlyTheAnimalsThePlayerMayView() {
        AnimalRecord a = wolf(1, ALEX, null, null), b = wolf(2, ALEX, null, null);
        List<AnimalRecord> records = List.of(wolf(3, KAI, null, null), a, b, wolf(4, ALEX, a, b));
        assertTrue(FamilyIndex.build(records, KAI, false).nearEmpty());
        assertFalse(FamilyIndex.build(records, KAI, true).nearEmpty());
        assertFalse(FamilyIndex.build(records, ALEX, false).nearEmpty());
        assertTrue(FamilyIndex.empty().nearEmpty());
    }
}

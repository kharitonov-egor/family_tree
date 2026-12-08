package com.egakh.familytree.map;

import com.egakh.familytree.network.RequestLimiter;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class MapChoiceTest {
    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000000a");

    @Test void optingInWaitsForTheEditCooldown() {
        AtomicLong now = new AtomicLong();
        RequestLimiter<UUID> edit = new RequestLimiter<>(250, now::get);
        assertEquals(MapChoice.Check.WRITE, MapChoice.check(true, true, () -> true, () -> edit.allow(ALICE)));
        assertEquals(MapChoice.Check.BUSY, MapChoice.check(true, true, () -> true, () -> edit.allow(ALICE)));
        now.set(250);
        assertEquals(MapChoice.Check.WRITE, MapChoice.check(true, true, () -> true, () -> edit.allow(ALICE)));
    }

    @Test void optingOutNeverWaitsAndUsesNoCooldown() {
        AtomicLong now = new AtomicLong();
        RequestLimiter<UUID> edit = new RequestLimiter<>(250, now::get);
        assertTrue(edit.allow(ALICE));
        for (int i = 0; i < 3; i++)
            assertEquals(MapChoice.Check.WRITE, MapChoice.check(false, false, () -> false, () -> edit.allow(ALICE)));
        now.set(250);
        assertTrue(edit.allow(ALICE), "opting out left the cooldown untouched");
    }

    @Test void optingInChecksTheSettingThenTheNodesBeforeTheCooldown() {
        assertEquals(MapChoice.Check.DISABLED, MapChoice.check(true, false, () -> fail("node"), () -> fail("cooldown")));
        assertEquals(MapChoice.Check.DENIED, MapChoice.check(true, true, () -> false, () -> fail("cooldown")));
    }
}

package com.egakh.familytree.appraisal;

import com.egakh.familytree.appraisal.AppraisalChoice.Check;
import com.egakh.familytree.network.RequestLimiter;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class AppraisalChoiceTest {
    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000000a");

    @Test void eachChangeWaitsForTheEditCooldownAndAskingDoesnt() {
        AtomicLong now = new AtomicLong();
        RequestLimiter<UUID> edit = new RequestLimiter<>(250, now::get);
        assertEquals(Check.OK, AppraisalChoice.check(true, true, true, false, () -> edit.allow(ALICE)));
        assertEquals(Check.BUSY, AppraisalChoice.check(true, true, true, false, () -> edit.allow(ALICE)));
        assertEquals(Check.OK, AppraisalChoice.check(false, true, true, false, () -> fail("the status uses the cooldown")));
        now.set(250);
        assertEquals(Check.OK, AppraisalChoice.check(true, true, true, false, () -> edit.allow(ALICE)));
    }

    @Test void theNodeAndTheSettingComeFirst() {
        for (boolean change : new boolean[] {false, true}) {
            for (boolean clientAsks : new boolean[] {false, true}) {
                assertEquals(Check.DISABLED, AppraisalChoice.check(change, false, false, clientAsks, () -> fail("cooldown")));
                assertEquals(Check.DENIED, AppraisalChoice.check(change, false, true, clientAsks, () -> fail("cooldown")));
            }
        }
    }

    @Test void aGrantedNodeWorksWhileTheSettingIsOff() {
        assertEquals(Check.OK, AppraisalChoice.check(true, true, false, false, () -> true));
    }

    @Test void clientsThatAskForTheStatsThemselvesKeepTheirOwnSetting() {
        assertEquals(Check.CLIENT_SETTING, AppraisalChoice.check(false, true, true, true, () -> fail("cooldown")));
        assertEquals(Check.CLIENT_SETTING, AppraisalChoice.check(true, true, true, true, () -> fail("cooldown")));
    }
}

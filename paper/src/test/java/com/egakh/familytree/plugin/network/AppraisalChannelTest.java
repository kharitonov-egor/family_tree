package com.egakh.familytree.plugin.network;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AppraisalChannelTest {
    private final Set<String> modded = Set.of(Payloads.SNAPSHOT, Payloads.APPRAISAL_RESULT);

    @Test
    void aModdedClientAsksThroughTheChannelOnlyWhileThePluginAnswersOnIt() {
        assertTrue(ClientBridge.answersAppraisals(true, true, modded));
        assertFalse(ClientBridge.answersAppraisals(true, false, modded));
        assertFalse(ClientBridge.answersAppraisals(false, true, modded));
        assertFalse(ClientBridge.answersAppraisals(false, false, modded));
    }

    @Test
    void clientsWithoutTheAppraisalChannelGetTheActionBarLine() {
        assertFalse(ClientBridge.answersAppraisals(true, true, Set.of()));
        assertFalse(ClientBridge.answersAppraisals(true, true, Set.of(Payloads.SNAPSHOT, Payloads.RELATIVES_RESULT)));
    }
}

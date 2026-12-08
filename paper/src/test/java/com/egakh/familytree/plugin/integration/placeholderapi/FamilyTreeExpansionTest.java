package com.egakh.familytree.plugin.integration.placeholderapi;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.junit.jupiter.api.Test;

import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class FamilyTreeExpansionTest {
    private static final Logger LOGGER = Logger.getAnonymousLogger();

    @Test void aRefusedRegistrationReturnsNullSoTheNextReloadRetries() {
        assertNull(FamilyTreeExpansion.register(new Stub(false), LOGGER));
    }

    @Test void anAcceptedRegistrationReturnsTheRemoval() {
        assertNotNull(FamilyTreeExpansion.register(new Stub(true), LOGGER));
    }

    private static final class Stub extends PlaceholderExpansion {
        private final boolean accepted;

        Stub(boolean accepted) {
            this.accepted = accepted;
        }

        @Override public boolean register() { return accepted; }
        @Override public String getIdentifier() { return "familytree"; }
        @Override public String getAuthor() { return "test"; }
        @Override public String getVersion() { return "0"; }
    }
}

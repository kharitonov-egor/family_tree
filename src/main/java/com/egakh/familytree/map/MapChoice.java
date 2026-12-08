package com.egakh.familytree.map;

import java.util.function.BooleanSupplier;

/** The checks {@code /familytree map on|off} runs before it writes the player's choice to disk. */
public final class MapChoice {
    public enum Check { WRITE, DISABLED, DENIED, BUSY }

    private MapChoice() {}

    /**
     * Opting in needs {@code mapMarkers}, the nodes, and the edit cooldown, which also limits how often the file is
     * written. Opting out needs none of them, so a player can always take back their consent at once.
     * {@code allowed} and {@code ready} tell the player why they failed.
     */
    public static Check check(boolean show, boolean enabled, BooleanSupplier allowed, BooleanSupplier ready) {
        if (!show) return Check.WRITE;
        if (!enabled) return Check.DISABLED;
        if (!allowed.getAsBoolean()) return Check.DENIED;
        return ready.getAsBoolean() ? Check.WRITE : Check.BUSY;
    }
}

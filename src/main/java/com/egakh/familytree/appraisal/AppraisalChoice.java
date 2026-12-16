package com.egakh.familytree.appraisal;

import java.util.function.BooleanSupplier;

/** The checks {@code /familytree appraise [on|off]} runs before it answers or writes the player's choice to disk. */
public final class AppraisalChoice {
    public enum Check { OK, DISABLED, DENIED, CLIENT_SETTING, BUSY }

    private AppraisalChoice() {}

    /**
     * The command never overrides the server. A player without {@code familytree.appraise} sees no mount stats, so
     * there is nothing to turn on or off; {@code enabled} is {@code mountAppraisal} and tells them why. A client that
     * asks for the stats itself has its own setting. {@code ready} is the edit cooldown, which limits how often the
     * file is written, so only a change asks for it.
     */
    public static Check check(boolean change, boolean allowed, boolean enabled, boolean clientAsks, BooleanSupplier ready) {
        if (!allowed) return enabled ? Check.DENIED : Check.DISABLED;
        if (clientAsks) return Check.CLIENT_SETTING;
        return !change || ready.getAsBoolean() ? Check.OK : Check.BUSY;
    }
}

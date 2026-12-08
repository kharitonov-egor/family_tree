package com.egakh.familytree.client.appraisal;

import com.egakh.familytree.appraisal.AppraisalText;
import com.egakh.familytree.appraisal.MountAppraisal;
import com.egakh.familytree.appraisal.MountAppraisals;
import com.egakh.familytree.appraisal.MountTargets;
import com.egakh.familytree.client.platform.ClientEnvironment;
import com.egakh.familytree.client.platform.ClientTransport;
import com.egakh.familytree.client.relatives.WorldRelatives;
import com.egakh.familytree.client.settings.FamilyTreeClientSettings;
import com.egakh.familytree.network.payloads.AppraisalRequest;
import com.egakh.familytree.network.payloads.AppraisalResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Shows the stats of the mount the player looks at or rides in the action bar. The server sends the numbers and
 * decides what the player may see. With Jade or WTHIT installed, their tooltip already shows a looked-at animal's
 * Family Tree stats, so only a ridden mount gets the line.
 */
public final class MountAppraiser {
    private static final int REQUEST_INTERVAL = 10;
    private static final int REFRESH_AFTER = 40;
    private static final int REPLY_TIMEOUT = 40;
    private static final int SHOW_INTERVAL = 20;

    private record Cached(MountAppraisal appraisal, long tick) {}
    private record Pending(UUID target, long tick) {}

    private static final Map<UUID, Cached> CACHE = new HashMap<>();
    private static final Map<UUID, Pending> IN_FLIGHT = new HashMap<>();
    private static long ticks;
    private static long lastRequest;
    private static long lastShown;
    private static UUID shownTarget;
    private static UUID rideTarget;
    private static long rideSince;

    private MountAppraiser() {}

    public static void receive(AppraisalResult result) {
        Pending pending = IN_FLIGHT.remove(result.requestId());
        if (pending == null || result.statusValue() == AppraisalResult.Status.BUSY) return;
        CACHE.put(pending.target(), new Cached(MountAppraisals.appraisal(result), ticks));
    }

    public static void tick(Minecraft client) {
        ticks++;
        if (client.level == null || client.player == null || !FamilyTreeClientSettings.mountAppraisal()
                || !ClientTransport.canSend(AppraisalRequest.TYPE)) {
            clear();
            return;
        }
        IN_FLIGHT.values().removeIf(pending -> ticks - pending.tick() > REPLY_TIMEOUT);
        CACHE.values().removeIf(cached -> ticks - cached.tick() > REFRESH_AFTER * 4);
        Entity target = WorldRelatives.held() ? null : target(client);
        if (target == null) {
            shownTarget = null;
            return;
        }
        UUID id = target.getUUID();
        Cached cached = CACHE.get(id);
        if (cached == null || ticks - cached.tick() >= REFRESH_AFTER) request(id);
        if (cached == null || cached.appraisal() == null) return;
        if (!id.equals(shownTarget) || ticks - lastShown >= SHOW_INTERVAL) {
            shownTarget = id;
            lastShown = ticks;
            overlay(client, AppraisalText.line(cached.appraisal()));
        }
    }

    private static Entity target(Minecraft client) {
        Entity ridden = MountTargets.ridden(client.player);
        if (ridden == null) rideTarget = null;
        else if (!ridden.getUUID().equals(rideTarget)) {
            rideTarget = ridden.getUUID();
            rideSince = ticks;
        }
        if (!(client.screen instanceof Screen) && !tooltipModLoaded()) {
            Entity looked = MountTargets.looked(client.player, MountTargets.LOOK_RANGE);
            if (looked != null) return looked;
        }
        return ridden != null && MountAppraisals.showRide(ticks - rideSince) ? ridden : null;
    }

    private static boolean tooltipModLoaded() {
        return ClientEnvironment.isModLoaded("jade") || ClientEnvironment.isModLoaded("wthit");
    }

    private static void request(UUID target) {
        if (ticks - lastRequest < REQUEST_INTERVAL) return;
        for (Pending pending : IN_FLIGHT.values()) if (pending.target().equals(target)) return;
        UUID requestId = UUID.randomUUID();
        lastRequest = ticks;
        IN_FLIGHT.put(requestId, new Pending(target, ticks));
        ClientTransport.send(new AppraisalRequest(requestId, target));
    }

    public static void clear() {
        CACHE.clear();
        IN_FLIGHT.clear();
        shownTarget = null;
        rideTarget = null;
    }

    private static void overlay(Minecraft client, Component message) {
        //? if >=26.2 {
        /*client.player.sendOverlayMessage(message);
        *///?} else {
        client.gui.setOverlayMessage(message, false);
        //?}
    }
}

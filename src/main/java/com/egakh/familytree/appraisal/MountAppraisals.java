package com.egakh.familytree.appraisal;

import com.egakh.familytree.FamilyTreeMod;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.FamilyTreeState;
import com.egakh.familytree.event.PetLifecycleListeners;
import com.egakh.familytree.network.payloads.AppraisalResult;
import com.egakh.familytree.permissions.FamilyTreePermission;
import com.egakh.familytree.permissions.ServerPetAccess;
import com.egakh.familytree.platform.ServerTransport;
import com.egakh.familytree.text.ServerText;
import com.egakh.familytree.util.PetFilter;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Answers the client mod's appraisal requests, and shows players without the mod the same line in their action bar.
 * A looked-at mount's line stays while the player keeps looking. A ridden mount's line appears once the dismount hint
 * has faded and stays for a few seconds. After the chest menu's Show relatives nearby the line waits until the chat list
 * fades, since both sit at the bottom of the screen.
 */
public final class MountAppraisals {
    public static final double REQUEST_RANGE = 16.0;
    public static final int INTERVAL = 10;
    public static final int RIDE_DELAY = 40;
    public static final int RIDE_SHOWN = 100;
    /** How long Minecraft shows a chat line before it fades. */
    public static final int CHAT_SHOWN = 200;
    /** How long Minecraft shows an action bar line, fading included. */
    public static final int ACTION_BAR_SHOWN = 80;

    private record Ride(UUID mount, long since) {}

    private static final Map<UUID, Ride> RIDES = new HashMap<>();
    private static final Map<UUID, Long> QUIET_UNTIL = new HashMap<>();
    private static final Map<UUID, Long> LAST_SHOWN = new HashMap<>();
    private static AppraisalOptOuts optOuts;

    private MountAppraisals() {}

    public static boolean mayAppraise(ServerPlayer player) {
        return ServerPetAccess.allowed(player, FamilyTreePermission.USE) && ServerPetAccess.allowed(player, FamilyTreePermission.APPRAISE);
    }

    public static AppraisalResult answer(ServerPlayer player, UUID requestId, UUID target) {
        List<AbstractHorse> found = player.level().getEntitiesOfClass(AbstractHorse.class,
                player.getBoundingBox().inflate(REQUEST_RANGE), horse -> horse.getUUID().equals(target));
        return found.isEmpty() ? AppraisalResult.empty(requestId, target, AppraisalResult.Status.NOT_MOUNT)
                : answer(player, requestId, found.get(0));
    }

    public static AppraisalResult answer(ServerPlayer player, UUID requestId, Entity mount) {
        UUID target = mount.getUUID();
        if (!MountTargets.appraisable(mount) || mount.distanceToSqr(player) > REQUEST_RANGE * REQUEST_RANGE)
            return AppraisalResult.empty(requestId, target, AppraisalResult.Status.NOT_MOUNT);
        FamilyTreeState state = FamilyTreeState.get(player.level().getServer());
        AnimalRecord record = state.readOnly() ? null : state.get(target);
        boolean viewAll = ServerPetAccess.viewAll(player);
        if (!AppraisalAccess.visible(player.getUUID(), viewAll, record, PetFilter.ownerOf(mount)))
            return AppraisalResult.empty(requestId, target, AppraisalResult.Status.HIDDEN);
        AppraisalAccess.Parents parents = AppraisalAccess.parents(player.getUUID(), viewAll, record, state::get);
        return new AppraisalResult(requestId, target, AppraisalResult.Status.SHOWN.ordinal(), PetFilter.species(mount),
                Optional.ofNullable(PetLifecycleListeners.statsOf(mount)),
                new AppraisalResult.Parents(Optional.ofNullable(parents.parentA()), Optional.ofNullable(parents.parentB())));
    }

    public static MountAppraisal appraisal(AppraisalResult result) {
        if (result.statusValue() != AppraisalResult.Status.SHOWN || result.stats().isEmpty()) return null;
        MountAppraisal appraisal = MountAppraisal.of(result.species(), result.stats().get(),
                result.parents().parentA().orElse(null), result.parents().parentB().orElse(null));
        return appraisal.isEmpty() ? null : appraisal;
    }

    /** Players with the client mod ask for themselves, and their own setting turns the line off. */
    public static boolean clientAsks(ServerPlayer player) {
        return ServerTransport.canSend(player, AppraisalResult.TYPE);
    }

    public static boolean lineOff(ServerPlayer player) {
        return optOuts(player.level().getServer()).contains(player.getUUID());
    }

    public static void setLineOff(ServerPlayer player, boolean off) throws IOException {
        optOuts(player.level().getServer()).set(player.getUUID(), off);
    }

    private static AppraisalOptOuts optOuts(MinecraftServer server) {
        if (optOuts == null) optOuts = AppraisalOptOuts.load(server.getWorldPath(LevelResource.ROOT), (file, failure) ->
                FamilyTreeMod.LOGGER.warn("Could not read {}. Players who turned mount stats off see them until it can be read.", file, failure));
        return optOuts;
    }

    /** Runs every server tick, and leaves out players who ask for themselves or ran {@code /familytree appraise off}. */
    public static void tick(MinecraftServer server) {
        long now = server.getTickCount();
        if (now % INTERVAL != 0) return;
        AppraisalOptOuts off = optOuts(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!off.showsLine(player.getUUID(), clientAsks(player), () -> mayAppraise(player))) {
                RIDES.remove(player.getUUID());
                continue;
            }
            Entity target = target(player, now);
            if (target == null || quiet(player.getUUID(), now)) continue;
            MountAppraisal appraisal = appraisal(answer(player, new UUID(0, 0), target));
            if (appraisal != null) {
                actionBar(player, AppraisalText.line(appraisal));
                LAST_SHOWN.put(player.getUUID(), now);
            }
        }
    }

    private static Entity target(ServerPlayer player, long now) {
        Entity looked = MountTargets.looked(player, MountTargets.LOOK_RANGE);
        Entity ridden = MountTargets.ridden(player);
        if (ridden == null) RIDES.remove(player.getUUID());
        else {
            Ride ride = RIDES.get(player.getUUID());
            if (ride == null || !ride.mount().equals(ridden.getUUID())) RIDES.put(player.getUUID(), ride = new Ride(ridden.getUUID(), now));
            if (looked == null && showRide(now - ride.since())) return ridden;
        }
        return looked;
    }

    private static boolean quiet(UUID player, long now) {
        Long until = QUIET_UNTIL.get(player);
        if (until == null) return false;
        if (now < until) return true;
        QUIET_UNTIL.remove(player);
        return false;
    }

    /**
     * Holds the line back while chat shows a list the line would cover, and clears a line still on screen. The action
     * bar may show another mod's text instead, so it is cleared only right after this class sent a line.
     */
    public static void holdForChat(ServerPlayer player) {
        long now = player.level().getServer().getTickCount();
        QUIET_UNTIL.put(player.getUUID(), now + CHAT_SHOWN);
        Long shown = LAST_SHOWN.remove(player.getUUID());
        if (shown != null && now - shown < ACTION_BAR_SHOWN) actionBar(player, Component.empty());
    }

    public static boolean showRide(long ridingFor) {
        return ridingFor >= RIDE_DELAY && ridingFor < RIDE_DELAY + RIDE_SHOWN;
    }

    private static void actionBar(ServerPlayer player, Component line) {
        player.connection.send(new ClientboundSetActionBarTextPacket(ServerText.localize(ServerText.language(player), line)));
    }

    public static void forget(UUID player) {
        RIDES.remove(player);
        QUIET_UNTIL.remove(player);
        LAST_SHOWN.remove(player);
    }

    public static void clear() {
        RIDES.clear();
        QUIET_UNTIL.clear();
        LAST_SHOWN.clear();
        optOuts = null;
    }
}

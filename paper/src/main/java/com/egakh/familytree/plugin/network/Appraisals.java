package com.egakh.familytree.plugin.network;

import com.egakh.familytree.appraisal.AppraisalAccess;
import com.egakh.familytree.appraisal.AppraisalOptOuts;
import com.egakh.familytree.appraisal.MountAppraisal;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.permissions.FamilyTreePermission;
import com.egakh.familytree.plugin.FamilyTreePlugin;
import com.egakh.familytree.plugin.network.Payloads.AppraisalResult;
import com.egakh.familytree.plugin.storage.FamilyTreeStore;
import com.egakh.familytree.plugin.text.AppraisalLine;
import com.egakh.familytree.plugin.text.Text;
import com.egakh.familytree.plugin.track.Entities;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * The mod's {@code MountAppraisals}: answers the client mod's appraisal channel, and every half second shows players
 * without the mod the looked-at or ridden mount's stats in the action bar. A ridden mount's line appears once the
 * dismount hint has faded and stays for five seconds. After the chest menu's Show relatives nearby the line waits until
 * the chat list fades.
 */
public final class Appraisals {
    public static final double REQUEST_RANGE = 16.0;
    public static final double LOOK_RANGE = 8.0;
    public static final int INTERVAL = 10;
    public static final int RIDE_DELAY = 40;
    public static final int RIDE_SHOWN = 100;
    public static final int CHAT_SHOWN = 200;
    public static final int ACTION_BAR_SHOWN = 80;

    private record Ride(UUID mount, long since) {}

    private final FamilyTreePlugin plugin;
    private final AppraisalOptOuts optOuts;
    private final Map<UUID, Ride> rides = new HashMap<>();
    private final Map<UUID, Long> quietUntil = new HashMap<>();
    private final Map<UUID, Long> lastShown = new HashMap<>();
    private long ticks;

    public Appraisals(FamilyTreePlugin plugin, Path levelRoot) {
        this.plugin = plugin;
        optOuts = AppraisalOptOuts.load(levelRoot, (file, failure) -> plugin.getLogger().log(Level.WARNING,
                "Could not read " + file + ". Players who turned mount stats off see them until it can be read.", failure));
    }

    public boolean lineOff(Player player) {
        return optOuts.contains(player.getUniqueId());
    }

    public void setLineOff(Player player, boolean off) throws IOException {
        optOuts.set(player.getUniqueId(), off);
    }

    public boolean mayAppraise(Player player) {
        return plugin.access().allowed(player, FamilyTreePermission.USE) && plugin.access().allowed(player, FamilyTreePermission.APPRAISE);
    }

    public static boolean appraisable(Entity entity) {
        return entity instanceof AbstractHorse && entity.isValid() && !entity.isDead() && MountAppraisal.appraisable(Entities.species(entity));
    }

    public AppraisalResult answer(Player player, UUID requestId, UUID target) {
        Entity mount = Bukkit.getEntity(target);
        return mount == null ? AppraisalResult.empty(requestId, target, AppraisalResult.Status.NOT_MOUNT) : answer(player, requestId, mount);
    }

    public AppraisalResult answer(Player player, UUID requestId, Entity mount) {
        UUID target = mount.getUniqueId();
        Location at = player.getLocation();
        if (!appraisable(mount) || !mount.getWorld().equals(at.getWorld())
                || mount.getLocation().distanceSquared(at) > REQUEST_RANGE * REQUEST_RANGE)
            return AppraisalResult.empty(requestId, target, AppraisalResult.Status.NOT_MOUNT);
        FamilyTreeStore state = plugin.store();
        AnimalRecord record = state.readOnly() ? null : state.get(target);
        boolean viewAll = plugin.access().viewAll(player);
        if (!AppraisalAccess.visible(player.getUniqueId(), viewAll, record, Entities.owner(mount)))
            return AppraisalResult.empty(requestId, target, AppraisalResult.Status.HIDDEN);
        AppraisalAccess.Parents parents = AppraisalAccess.parents(player.getUniqueId(), viewAll, record, state::get);
        return new AppraisalResult(requestId, target, AppraisalResult.Status.SHOWN.ordinal(), Entities.species(mount),
                Entities.stats(mount), parents.parentA(), parents.parentB());
    }

    public static MountAppraisal appraisal(AppraisalResult result) {
        if (result.status() != AppraisalResult.Status.SHOWN.ordinal() || result.stats() == null) return null;
        MountAppraisal appraisal = MountAppraisal.of(result.species(), result.stats(), result.parentA(), result.parentB());
        return appraisal.isEmpty() ? null : appraisal;
    }

    /**
     * Runs every {@link #INTERVAL} ticks. Players with the client mod ask through the channel instead, and players who
     * ran {@code /familytree appraise off} get no line.
     */
    public void tick() {
        ticks += INTERVAL;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!optOuts.showsLine(player.getUniqueId(), plugin.bridge().hasAppraisalChannel(player), () -> mayAppraise(player))) {
                rides.remove(player.getUniqueId());
                continue;
            }
            Entity target = target(player);
            if (target == null || quiet(player.getUniqueId())) continue;
            MountAppraisal appraisal = appraisal(answer(player, new UUID(0, 0), target));
            if (appraisal != null) {
                plugin.chat().renderer().actionBar(player, AppraisalLine.line(plugin.chat().language(player), appraisal));
                lastShown.put(player.getUniqueId(), ticks);
            }
        }
    }

    private boolean quiet(UUID player) {
        Long until = quietUntil.get(player);
        if (until == null) return false;
        if (ticks < until) return true;
        quietUntil.remove(player);
        return false;
    }

    /**
     * Holds the line back while chat shows a list the line would cover, and clears a line still on screen. The count
     * advances once per {@link #INTERVAL}, so the hold adds one interval to cover a click just after a run. The action
     * bar may show another plugin's text instead, so it is cleared only right after this class sent a line.
     */
    public void holdForChat(Player player) {
        quietUntil.put(player.getUniqueId(), ticks + INTERVAL + CHAT_SHOWN);
        Long shown = lastShown.remove(player.getUniqueId());
        if (shown != null && ticks - shown < ACTION_BAR_SHOWN) plugin.chat().renderer().actionBar(player, Text.empty());
    }

    private Entity target(Player player) {
        Entity looked = looked(player);
        Entity vehicle = player.getVehicle();
        Entity ridden = appraisable(vehicle) ? vehicle : null;
        if (ridden == null) rides.remove(player.getUniqueId());
        else {
            Ride ride = rides.get(player.getUniqueId());
            if (ride == null || !ride.mount().equals(ridden.getUniqueId()))
                rides.put(player.getUniqueId(), ride = new Ride(ridden.getUniqueId(), ticks));
            long riding = ticks - ride.since();
            if (looked == null && riding >= RIDE_DELAY && riding < RIDE_DELAY + RIDE_SHOWN) return ridden;
        }
        return looked;
    }

    private static Entity looked(Player player) {
        Location eye = player.getEyeLocation();
        Entity vehicle = player.getVehicle();
        RayTraceResult hit = player.getWorld().rayTrace(eye, eye.getDirection(), LOOK_RANGE, FluidCollisionMode.NEVER, true, 0.25,
                entity -> entity != player && entity != vehicle && appraisable(entity));
        return hit == null ? null : hit.getHitEntity();
    }

    public void forget(Player player) {
        rides.remove(player.getUniqueId());
        quietUntil.remove(player.getUniqueId());
        lastShown.remove(player.getUniqueId());
    }
}

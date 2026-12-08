package com.egakh.familytree.plugin.map;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.integration.bluemap.BlueMapLayer;
import com.egakh.familytree.map.MapLayer;
import com.egakh.familytree.map.MapOptIns;
import com.egakh.familytree.map.PetMarkers;
import com.egakh.familytree.permissions.FamilyTreePermission;
import com.egakh.familytree.plugin.FamilyTreePlugin;
import com.egakh.familytree.plugin.WorldClock;
import com.egakh.familytree.plugin.text.Messages;
import com.egakh.familytree.plugin.text.VanillaLang;
import com.egakh.familytree.settings.ServerSettings;
import com.egakh.familytree.text.LangTables;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Pets on BlueMap for owners who ran {@code /familytree map on}. A check every five seconds sends the markers again
 * once {@code mapMarkerSeconds} have passed, or sooner after an owner opts in or out.
 */
public final class PluginMapMarkers {
    private static final long CHECK_TICKS = 100L;

    private final FamilyTreePlugin plugin;
    private MapOptIns optIns;
    private MapLayer layer;
    private long lastSent;
    private volatile boolean due = true;
    private boolean showing;
    private boolean warned;

    public PluginMapMarkers(FamilyTreePlugin plugin) {
        this.plugin = plugin;
    }

    public void start(Path levelRoot) {
        Path file = levelRoot.resolve(MapOptIns.FILE_NAME);
        try {
            optIns = MapOptIns.load(file);
        } catch (IOException | RuntimeException failure) {
            plugin.getLogger().log(Level.WARNING, "Could not read " + file + ". No pets show on the web map until it can be read.", failure);
            optIns = null;
        }
        if (Bukkit.getPluginManager().getPlugin("BlueMap") == null) return;
        try {
            layer = BlueMapLayer.start(this::world, this::setLabel, this::detail, () -> due = true);
            plugin.getLogger().info("Family Tree found BlueMap. Pet markers are " + (plugin.settings().mapMarkers().enabled()
                    ? "on for owners who opt in." : "off until mapMarkers is true."));
        } catch (LinkageError | RuntimeException unsupported) {
            plugin.getLogger().log(Level.WARNING, "Family Tree could not use this BlueMap version's API", unsupported);
            return;
        }
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::check, CHECK_TICKS, CHECK_TICKS);
    }

    public void stop() {
        MapLayer current = layer;
        layer = null;
        if (current != null) current.stop();
    }

    /** Settings changed, so the markers follow them now instead of at the next interval. Call on the main thread. */
    public void refresh() {
        due = true;
        check();
    }

    public boolean shown(UUID owner) {
        return optIns != null && optIns.contains(owner);
    }

    /** Returns whether the answer changed, and throws when the file can't be written. */
    public boolean set(UUID owner, boolean shown) throws IOException {
        if (optIns == null) throw new IOException(MapOptIns.FILE_NAME + " could not be read at startup");
        boolean changed = optIns.set(owner, shown);
        if (changed) due = true;
        return changed;
    }

    private void check() {
        if (layer == null) return;
        ServerSettings.MapMarkers settings = plugin.settings().mapMarkers();
        if (!settings.enabled() || optIns == null) {
            if (showing && show(List.of())) showing = false;
            due = true;
            return;
        }
        long now = System.currentTimeMillis();
        if (!due && now - lastSent < settings.seconds() * 1000L) return;
        due = false;
        lastSent = now;
        List<PetMarkers.Marker> markers = plugin.store().readOnly() ? List.of()
                : PetMarkers.select(plugin.store().all(), optIns, this::ownerAllowed, this::position);
        if (show(markers)) showing = !markers.isEmpty();
        else showing = true;
    }

    /** Returns false when BlueMap threw. After a LinkageError its API no longer matches, so Family Tree stops using it. */
    private boolean show(List<PetMarkers.Marker> markers) {
        try {
            layer.show(markers);
            return true;
        } catch (LinkageError broken) {
            layer = null;
            warn(broken);
        } catch (RuntimeException failure) {
            warn(failure);
        }
        return false;
    }

    private void warn(Throwable failure) {
        if (warned) return;
        warned = true;
        plugin.getLogger().log(Level.WARNING, "BlueMap rejected Family Tree's pet markers", failure);
    }

    /** Owners who are online must still hold the nodes that let them opt in. Offline owners keep their choice. */
    private boolean ownerAllowed(UUID owner) {
        Player player = Bukkit.getPlayer(owner);
        return player == null || plugin.access().allowed(player, FamilyTreePermission.MAP)
                && plugin.access().allowed(player, FamilyTreePermission.LOCATE);
    }

    /**
     * A loaded animal's live position on the server thread, without changing its record, and otherwise its last
     * known one. Placeholders can ask from other threads, where only the saved position is safe to read.
     */
    public PetMarkers.Position position(AnimalRecord record) {
        if (Bukkit.isPrimaryThread()) {
            Entity live = Bukkit.getEntity(record.id());
            if (live != null && live.isValid()) {
                Location location = live.getLocation();
                return new PetMarkers.Position(location.getX(), location.getY(), location.getZ(), WorldClock.dimension(live.getWorld()));
            }
        }
        return PetMarkers.lastSeen(record);
    }

    private Object world(String dimension) {
        return WorldClock.world(dimension);
    }

    private String language() {
        String configured = plugin.settings().serverLanguage();
        return configured.equals(ServerSettings.AUTO_LANGUAGE) ? LangTables.DEFAULT : configured;
    }

    private String setLabel() {
        return Messages.plain(language(), "familytree.map.set_label");
    }

    private String detail(PetMarkers.Marker marker) {
        String template = Messages.template(language(), "familytree.map.marker");
        return PetMarkers.detail(template == null ? "%s, %s, %s" : template, marker, speciesName(marker.speciesId()));
    }

    private static String speciesName(String speciesId) {
        int colon = speciesId.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : speciesId.substring(0, colon);
        String path = colon < 0 ? speciesId : speciesId.substring(colon + 1);
        return namespace.equals("minecraft") ? VanillaLang.english("entity.minecraft." + path.replace('/', '.')) : path.replace('_', ' ');
    }
}

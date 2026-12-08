package com.egakh.familytree.map;

import com.egakh.familytree.FamilyTreeMod;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.FamilyTreeState;
import com.egakh.familytree.integration.bluemap.BlueMapLayer;
import com.egakh.familytree.permissions.FamilyTreePermission;
import com.egakh.familytree.permissions.ServerPetAccess;
import com.egakh.familytree.settings.FamilyTreeServerSettings;
import com.egakh.familytree.settings.ServerSettings;
import com.egakh.familytree.text.LangTables;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Pets on BlueMap for owners who ran {@code /familytree map on}, on a dedicated or integrated server. A timer thread
 * asks the server thread every five seconds, and markers move once {@code mapMarkerSeconds} have passed or an owner
 * changes their choice. Only loaded animals move; the rest stay at their last known position.
 */
public final class ServerMapMarkers {
    private static final long CHECK_SECONDS = 5;
    private static final String BLUEMAP_API = "de.bluecolored.bluemap.api.BlueMapAPI";

    private static volatile MinecraftServer server;
    private static MapOptIns optIns;
    private static MapLayer layer;
    private static ScheduledExecutorService timer;
    private static long lastSent;
    private static volatile boolean due = true;
    private static boolean showing;
    private static boolean warned;

    private ServerMapMarkers() {}

    public static synchronized void start(MinecraftServer started) {
        stop();
        server = started;
        warned = false;
        Path file = started.getWorldPath(LevelResource.ROOT).resolve(MapOptIns.FILE_NAME);
        try {
            optIns = MapOptIns.load(file);
        } catch (IOException | RuntimeException failure) {
            FamilyTreeMod.LOGGER.warn("Could not read {}. No pets show on the web map until it can be read.", file, failure);
            optIns = null;
        }
        if (!blueMapInstalled()) return;
        try {
            layer = BlueMapLayer.start(ServerMapMarkers::level, ServerMapMarkers::setLabel, ServerMapMarkers::detail, () -> due = true);
            FamilyTreeMod.LOGGER.info("Family Tree found BlueMap. Pet markers are {}", FamilyTreeServerSettings.current().mapMarkers().enabled()
                    ? "on for owners who opt in." : "off until mapMarkers is true.");
        } catch (LinkageError | RuntimeException unsupported) {
            FamilyTreeMod.LOGGER.warn("Family Tree could not use this BlueMap version's API", unsupported);
            return;
        }
        timer = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "Family Tree map markers");
            thread.setDaemon(true);
            return thread;
        });
        timer.scheduleAtFixedRate(() -> {
            MinecraftServer current = server;
            if (current != null && current.isRunning()) current.execute(ServerMapMarkers::check);
        }, CHECK_SECONDS, CHECK_SECONDS, TimeUnit.SECONDS);
    }

    public static synchronized void stop() {
        if (timer != null) timer.shutdownNow();
        timer = null;
        MapLayer current = layer;
        layer = null;
        try {
            if (current != null) current.stop();
        } catch (LinkageError | RuntimeException failure) {
            FamilyTreeMod.LOGGER.warn("Family Tree could not take its markers off BlueMap", failure);
        }
        server = null;
        optIns = null;
        showing = false;
        due = true;
    }

    public static boolean shown(UUID owner) {
        MapOptIns current = optIns;
        return current != null && current.contains(owner);
    }

    /** Returns whether the answer changed, and throws when the file can't be written. */
    public static boolean set(UUID owner, boolean shown) throws IOException {
        MapOptIns current = optIns;
        if (current == null) throw new IOException(MapOptIns.FILE_NAME + " could not be read at startup");
        boolean changed = current.set(owner, shown);
        if (changed) due = true;
        return changed;
    }

    /** Settings changed, so the markers follow them now instead of at the next interval. */
    public static void refresh() {
        due = true;
        MinecraftServer current = server;
        if (current != null) current.execute(ServerMapMarkers::check);
    }

    private static boolean blueMapInstalled() {
        try {
            Class.forName(BLUEMAP_API, false, ServerMapMarkers.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError absent) {
            return false;
        }
    }

    private static void check() {
        MapLayer current = layer;
        MinecraftServer running = server;
        if (current == null || running == null) return;
        ServerSettings.MapMarkers settings = FamilyTreeServerSettings.current().mapMarkers();
        if (!settings.enabled() || optIns == null) {
            if (showing && show(current, List.of())) showing = false;
            due = true;
            return;
        }
        long now = System.currentTimeMillis();
        if (!due && now - lastSent < settings.seconds() * 1000L) return;
        due = false;
        lastSent = now;
        FamilyTreeState state = FamilyTreeState.get(running);
        List<PetMarkers.Marker> markers = state.readOnly() ? List.of()
                : PetMarkers.select(state.all(), optIns, owner -> ownerAllowed(running, owner), record -> position(running, record));
        if (show(current, markers)) showing = !markers.isEmpty();
        else showing = true;
    }

    /** Returns false when BlueMap threw. After a LinkageError its API no longer matches, so Family Tree stops using it. */
    private static boolean show(MapLayer current, List<PetMarkers.Marker> markers) {
        try {
            current.show(markers);
            return true;
        } catch (LinkageError broken) {
            layer = null;
            warn(broken);
        } catch (RuntimeException failure) {
            warn(failure);
        }
        return false;
    }

    private static void warn(Throwable failure) {
        if (warned) return;
        warned = true;
        FamilyTreeMod.LOGGER.warn("BlueMap rejected Family Tree's pet markers", failure);
    }

    /** Owners who are online must still hold the nodes that let them opt in. Offline owners keep their choice. */
    private static boolean ownerAllowed(MinecraftServer running, UUID owner) {
        ServerPlayer player = running.getPlayerList().getPlayer(owner);
        return player == null || ServerPetAccess.allowed(player, FamilyTreePermission.MAP)
                && ServerPetAccess.allowed(player, FamilyTreePermission.LOCATE);
    }

    private static PetMarkers.Position position(MinecraftServer running, AnimalRecord record) {
        for (ServerLevel level : running.getAllLevels()) {
            Entity live = level.getEntity(record.id());
            if (live != null) return new PetMarkers.Position(live.getX(), live.getY(), live.getZ(), dimension(level));
        }
        return PetMarkers.lastSeen(record);
    }

    private static String dimension(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    private static Object level(String dimension) {
        MinecraftServer running = server;
        if (running == null) return null;
        for (ServerLevel level : running.getAllLevels()) if (dimension(level).equals(dimension)) return level;
        return null;
    }

    private static String language() {
        String configured = FamilyTreeServerSettings.language();
        return configured.equals(ServerSettings.AUTO_LANGUAGE) ? LangTables.DEFAULT : configured;
    }

    private static String setLabel() {
        String label = LangTables.template(language(), "familytree.map.set_label");
        return label == null ? "Pets" : label;
    }

    private static String detail(PetMarkers.Marker marker) {
        String template = LangTables.template(language(), "familytree.map.marker");
        return PetMarkers.detail(template == null ? "%s, %s, %s" : template, marker, speciesName(marker.speciesId()));
    }

    /** The server only has English names for Minecraft's own species. Other mods' species show their id's path. */
    private static String speciesName(String speciesId) {
        int colon = speciesId.indexOf(':');
        String namespace = colon < 0 ? "minecraft" : speciesId.substring(0, colon);
        String path = colon < 0 ? speciesId : speciesId.substring(colon + 1);
        String key = "entity." + namespace + "." + path.replace('/', '.');
        String name = Component.translatable(key).getString();
        return name.equals(key) ? path.replace('_', ' ') : name;
    }
}

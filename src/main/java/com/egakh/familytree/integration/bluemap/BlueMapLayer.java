package com.egakh.familytree.integration.bluemap;

import com.egakh.familytree.map.MapLayer;
import com.egakh.familytree.map.PetMarkers;
import de.bluecolored.bluemap.api.BlueMapAPI;
import de.bluecolored.bluemap.api.BlueMapMap;
import de.bluecolored.bluemap.api.BlueMapWorld;
import de.bluecolored.bluemap.api.markers.Marker;
import de.bluecolored.bluemap.api.markers.MarkerSet;
import de.bluecolored.bluemap.api.markers.POIMarker;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Family Tree's marker set on every BlueMap map. The mod and the plugin both use it, through BlueMap's API, which
 * has no Minecraft classes. Only code that already checked BlueMap is installed may load this class.
 */
public final class BlueMapLayer implements MapLayer {
    private final Function<String, Object> worldOf;
    private final Supplier<String> setLabel;
    private final Function<PetMarkers.Marker, String> detail;
    private final Runnable ready;
    private final Consumer<BlueMapAPI> enabled = this::enabled;
    private final Consumer<BlueMapAPI> disabled = api -> this.api = null;
    private volatile BlueMapAPI api;

    /**
     * {@code worldOf} turns a saved dimension id into the object BlueMap accepts for the platform's world, or null.
     * {@code detail} gives a marker's popup as HTML. {@code ready} runs when BlueMap starts or reloads, from
     * BlueMap's own thread, and should ask for the markers again.
     */
    public static BlueMapLayer start(Function<String, Object> worldOf, Supplier<String> setLabel,
                                     Function<PetMarkers.Marker, String> detail, Runnable ready) {
        BlueMapLayer layer = new BlueMapLayer(worldOf, setLabel, detail, ready);
        BlueMapAPI.onEnable(layer.enabled);
        BlueMapAPI.onDisable(layer.disabled);
        return layer;
    }

    private BlueMapLayer(Function<String, Object> worldOf, Supplier<String> setLabel,
                         Function<PetMarkers.Marker, String> detail, Runnable ready) {
        this.worldOf = worldOf;
        this.setLabel = setLabel;
        this.detail = detail;
        this.ready = ready;
    }

    @Override
    public void stop() {
        BlueMapAPI current = api;
        api = null;
        try {
            if (current != null) clear(current);
        } finally {
            BlueMapAPI.unregisterListener(enabled);
            BlueMapAPI.unregisterListener(disabled);
        }
    }

    private void enabled(BlueMapAPI api) {
        this.api = api;
        ready.run();
    }

    /** Replaces the markers on every map, and removes Family Tree's marker set from maps with none. */
    @Override
    public void show(List<PetMarkers.Marker> markers) {
        BlueMapAPI current = api;
        if (current == null) return;
        if (markers.isEmpty()) {
            clear(current);
            return;
        }
        Map<String, String> worldIds = new HashMap<>();
        Map<String, Map<String, Marker>> byWorld = new HashMap<>();
        for (PetMarkers.Marker marker : markers) {
            String dimension = marker.position().dimension();
            String worldId = worldIds.computeIfAbsent(dimension, id -> worldId(current, id));
            if (worldId.isEmpty()) continue;
            POIMarker poi = POIMarker.builder()
                    .label(PetMarkers.label(marker))
                    .position(marker.position().x(), marker.position().y(), marker.position().z())
                    .detail(detail.apply(marker))
                    .build();
            byWorld.computeIfAbsent(worldId, id -> new HashMap<>()).put(marker.key(), poi);
        }
        String label = setLabel.get();
        for (BlueMapMap map : current.getMaps()) {
            Map<String, Marker> shown = byWorld.getOrDefault(map.getWorld().getId(), Map.of());
            if (shown.isEmpty()) {
                map.getMarkerSets().remove(PetMarkers.SET_ID);
                continue;
            }
            MarkerSet set = map.getMarkerSets().computeIfAbsent(PetMarkers.SET_ID, id -> new MarkerSet(label, true, false));
            set.setLabel(label);
            set.getMarkers().keySet().retainAll(shown.keySet());
            set.getMarkers().putAll(shown);
        }
    }

    private String worldId(BlueMapAPI api, String dimension) {
        Object world = worldOf.apply(dimension);
        if (world == null) return "";
        Optional<BlueMapWorld> found = api.getWorld(world);
        return found.map(BlueMapWorld::getId).orElse("");
    }

    private static void clear(BlueMapAPI api) {
        for (BlueMapMap map : api.getMaps()) map.getMarkerSets().remove(PetMarkers.SET_ID);
    }
}

package com.egakh.familytree.integration.bluemap;

import com.egakh.familytree.map.PetMarkers;
import com.flowpowered.math.vector.Vector2i;
import de.bluecolored.bluemap.api.AssetStorage;
import de.bluecolored.bluemap.api.BlueMapAPI;
import de.bluecolored.bluemap.api.BlueMapMap;
import de.bluecolored.bluemap.api.BlueMapWorld;
import de.bluecolored.bluemap.api.RenderManager;
import de.bluecolored.bluemap.api.WebApp;
import de.bluecolored.bluemap.api.markers.MarkerSet;
import de.bluecolored.bluemap.api.markers.POIMarker;
import de.bluecolored.bluemap.api.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/** Runs the BlueMap adapter against a fake BlueMap API, so the test needs no BlueMap install. */
class BlueMapLayerTest {
    private final FakeWorld overworld = new FakeWorld("world");
    private final FakeMap surface = new FakeMap("surface", overworld);
    private final FakeMap caves = new FakeMap("caves", overworld);
    private final FakeMap nether = new FakeMap("nether", new FakeWorld("world_nether"));
    private final FakeApi api = new FakeApi(List.of(surface, caves, nether));
    private BlueMapLayer layer;

    @AfterEach void stop() throws Exception {
        if (layer != null) layer.stop();
        FakeApi.remove(api);
    }

    @Test void markersGoToEveryMapOfTheirWorldAndNamesStayEscaped() throws Exception {
        AtomicInteger ready = new AtomicInteger();
        layer = BlueMapLayer.start(dimension -> dimension.equals("minecraft:overworld") ? "overworld-object" : null,
                () -> "Pets", marker -> PetMarkers.detail("%1$s, %2$s, owned by %3$s", marker, "Wolf"), ready::incrementAndGet);
        FakeApi.add(api);
        assertEquals(1, ready.get(), "BlueMap starting asks for the markers");

        PetMarkers.Marker biscuit = marker("<b>Biscuit</b>", "minecraft:overworld");
        PetMarkers.Marker lost = marker("Lost", "minecraft:the_end");
        layer.show(List.of(biscuit, lost));

        for (FakeMap map : List.of(surface, caves)) {
            MarkerSet set = map.getMarkerSets().get(PetMarkers.SET_ID);
            assertNotNull(set, map.getId());
            assertEquals("Pets", set.getLabel());
            assertEquals(1, set.getMarkers().size(), "a dimension BlueMap doesn't know has no marker");
            POIMarker poi = (POIMarker) set.getMarkers().get(biscuit.key());
            assertEquals("bBiscuit/b", poi.getLabel());
            assertEquals("&lt;b&gt;Biscuit&lt;/b&gt;, Wolf, owned by Alice", poi.getDetail());
            assertEquals(10.5, poi.getPosition().getX());
        }
        assertFalse(nether.getMarkerSets().containsKey(PetMarkers.SET_ID));
    }

    @Test void anOptOutRemovesTheMarkerAndNoMarkersRemoveTheSet() throws Exception {
        layer = BlueMapLayer.start(dimension -> "overworld-object", () -> "Pets", marker -> "", () -> {});
        FakeApi.add(api);
        PetMarkers.Marker first = marker("First", "minecraft:overworld");
        PetMarkers.Marker second = marker("Second", "minecraft:overworld");
        layer.show(List.of(first, second));
        layer.show(List.of(second));
        assertEquals(List.of(second.key()), List.copyOf(surface.getMarkerSets().get(PetMarkers.SET_ID).getMarkers().keySet()));
        layer.show(List.of());
        assertFalse(surface.getMarkerSets().containsKey(PetMarkers.SET_ID));
    }

    @Test void stoppingTakesTheMarkersOffAndNothingHappensWithoutBlueMap() throws Exception {
        layer = BlueMapLayer.start(dimension -> "overworld-object", () -> "Pets", marker -> "", () -> {});
        layer.show(List.of(marker("Early", "minecraft:overworld")));
        FakeApi.add(api);
        assertFalse(surface.getMarkerSets().containsKey(PetMarkers.SET_ID), "markers sent before BlueMap started go nowhere");
        layer.show(List.of(marker("Biscuit", "minecraft:overworld")));
        layer.stop();
        layer = null;
        assertFalse(surface.getMarkerSets().containsKey(PetMarkers.SET_ID));
    }

    private static PetMarkers.Marker marker(String name, String dimension) {
        return new PetMarkers.Marker(UUID.randomUUID(), name, "minecraft:wolf", "Alice",
                new PetMarkers.Position(10.5, 64, -3, dimension));
    }

    private static final class FakeApi extends BlueMapAPI {
        private final List<FakeMap> maps;

        FakeApi(List<FakeMap> maps) {
            this.maps = maps;
        }

        static void add(FakeApi api) throws Exception {
            registerInstance(api);
        }

        static void remove(FakeApi api) throws Exception {
            unregisterInstance(api);
        }

        @Override public RenderManager getRenderManager() { return null; }
        @Override public WebApp getWebApp() { return null; }
        @Override public Plugin getPlugin() { return null; }
        @Override public Collection<BlueMapMap> getMaps() { return List.copyOf(maps); }
        @Override public Collection<BlueMapWorld> getWorlds() { return List.of(); }
        @Override public Optional<BlueMapMap> getMap(String id) { return Optional.empty(); }
        @Override public String getBlueMapVersion() { return "test"; }

        @Override public Optional<BlueMapWorld> getWorld(Object world) {
            return "overworld-object".equals(world) ? Optional.of(maps.get(0).getWorld()) : Optional.empty();
        }
    }

    private record FakeWorld(String getId) implements BlueMapWorld {
        @Override public Path getSaveFolder() { return Path.of(getId); }
        @Override public Collection<BlueMapMap> getMaps() { return List.of(); }
    }

    private static final class FakeMap implements BlueMapMap {
        private final String id;
        private final BlueMapWorld world;
        private final Map<String, MarkerSet> sets = new ConcurrentHashMap<>();

        FakeMap(String id, BlueMapWorld world) {
            this.id = id;
            this.world = world;
        }

        @Override public String getId() { return id; }
        @Override public String getName() { return id; }
        @Override public BlueMapWorld getWorld() { return world; }
        @Override public AssetStorage getAssetStorage() { return null; }
        @Override public Map<String, MarkerSet> getMarkerSets() { return sets; }
        @Override public Vector2i getTileSize() { return Vector2i.ONE; }
        @Override public Vector2i getTileOffset() { return Vector2i.ZERO; }
        @Override public void setTileFilter(Predicate<Vector2i> filter) {}
        @Override public void setFrozen(boolean frozen) {}
        @Override public boolean isFrozen() { return false; }
        @Override public Predicate<Vector2i> getTileFilter() { return tile -> true; }
    }
}

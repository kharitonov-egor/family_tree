package com.egakh.familytree.demo;

import com.egakh.familytree.client.FamilyTreeClient;
import com.egakh.familytree.client.screen.FamilyTreeBrowserScreen;
import com.egakh.familytree.client.screen.FamilyTreeViewScreen;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.FamilyTreeState;
import com.egakh.familytree.frame.FrameData;
import com.egakh.familytree.frame.FramedTreeItems;
import com.egakh.familytree.frame.FramedTrees;
import com.egakh.familytree.network.payloads.FamilyTreeSnapshotPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

/**
 * A disposable scene in survival mode. The Frame button draws a staged wolf family, the real upload pays in empty
 * maps, and the client's own item use hangs the tree. A second run on the same world checks that the tree is still
 * on the wall after the restart.
 */
public final class FrameCapture {
    private static final int WALL_Z = 6, EMPTY_MAPS = 16;
    private static final AABB ROOM = new AABB(-9, 100, -7, 9, 109, 8);
    private int tick, kitTick;
    private boolean restarted;
    private FamilyTreeBrowserScreen browser;
    private FamilyTreeViewScreen tree;
    private FrameData kit;

    public void tick(Minecraft client, DemoClient runner) throws Exception {
        if (client.level == null || client.player == null) return;
        tick++;
        MinecraftServer server = client.getSingleplayerServer();
        UUID id = client.player.getUUID();
        if (tick == 40) {
            restarted = server.submit(() -> tiles(server).size()).get() > 0;
            if (!restarted) server.submit(() -> setUp(server, id)).get();
        }
        if (tick < 40) return;
        if (restarted) {
            if (tick == 160) {
                runner.capture(client, "frame-08-after-restart.png");
                String kept = server.submit(() -> keptAfterRestart(server)).get();
                Files.writeString(client.gameDirectory.toPath().resolve("demo-result.txt"), "PASS: " + kept + "\n");
                client.stop();
            }
            return;
        }
        if (tick % 2 == 0) runner.capture(client, String.format("frame-seq-%04d.png", tick));
        if (tick == 75) runner.capture(client, "frame-01-wall-before.png");
        if (tick == 80) {
            browser = new FamilyTreeBrowserScreen();
            runner.show(client, browser);
            FamilyTreeClient.requestSnapshot(false);
        }
        if (tick == 110) {
            var field = FamilyTreeBrowserScreen.class.getDeclaredField("snapshot");
            field.setAccessible(true);
            var snapshot = (FamilyTreeSnapshotPayload) field.get(browser);
            if (snapshot == null || snapshot.records().size() != 7) throw new AssertionError("The staged family did not arrive over the network");
            tree = FamilyTreeViewScreen.forSpecies(browser, snapshot, "minecraft:wolf", Component.translatable("familytree.screen.view.title", "Moss"));
            runner.show(client, tree);
        }
        if (tick == 150) {
            runner.capture(client, "frame-02-tree-with-button.png");
            runner.press(DemoClient.tr("familytree.frame.button"));
        }
        if (tick > 150 && kit == null) {
            if (tick % 5 == 0) kit = server.submit(() -> carriedKit(server.getPlayerList().getPlayer(id))).get();
            if (kit != null) kitTick = tick;
            else if (tick > 700) throw new AssertionError("The server never gave a framed tree. Status: " + status());
            return;
        }
        if (kit == null) return;
        int at = tick - kitTick;
        int maps = kit.maps().length;
        if (at == 10) {
            String expected = DemoClient.tr("familytree.frame.done", kit.columns(), kit.rows());
            if (!expected.equals(status())) throw new AssertionError("The tree screen says \"" + status() + "\" instead of \"" + expected + "\"");
            int left = server.submit(() -> emptyMaps(server.getPlayerList().getPlayer(id))).get();
            if (left != EMPTY_MAPS - maps) throw new AssertionError("A tree of " + maps + " maps left " + left + " of " + EMPTY_MAPS + " empty maps");
            runner.capture(client, "frame-03-framed-status.png");
        }
        if (at == 30) {
            runner.show(client, null);
            server.submit(() -> holdKit(server.getPlayerList().getPlayer(id))).get();
        }
        if (at == 60) runner.capture(client, "frame-04-item-in-hand.png");
        if (at == 70) useOnWall(client);
        if (at == 90) {
            server.submit(() -> requireHung(server, id, maps, true)).get();
            command(server, "tp @a 0.5 101 0.5 0 -9");
        }
        if (at == 150) runner.capture(client, "frame-05-hung.png");
        if (at == 160) server.submit(() -> turnAndPunch(server, id)).get();
        if (at == 185) runner.capture(client, "frame-06-taken-down.png");
        if (at == 195) {
            server.submit(() -> pickUp(server, id)).get();
            command(server, "tp @a 0.5 101 2.5 0 0");
        }
        if (at == 230) useOnWall(client);
        if (at == 250) {
            server.submit(() -> requireHung(server, id, maps, true)).get();
            command(server, "tp @a 4.5 101 0.5 32 -9");
            hideHud(client, true);
        }
        if (at == 320) {
            runner.capture(client, "frame-07-hung-again.png");
            hideHud(client, false);
        }
        if (at == 330) runner.show(client, tree);
        if (at == 350) runner.press(DemoClient.tr("familytree.frame.button"));
        if (at == 390) {
            String expected = DemoClient.tr("familytree.frame.need_maps", maps);
            if (!expected.equals(status())) throw new AssertionError("With too few maps the tree screen says \"" + status() + "\" instead of \"" + expected + "\"");
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (server.submit(() -> carriedKit(player) != null || emptyMaps(player) != EMPTY_MAPS - maps).get())
                throw new AssertionError("A refused framed tree still gave an item or took maps");
            runner.capture(client, "frame-09-needs-maps.png");
            server.submit(() -> fillCreativeInventory(player)).get();
        }
        if (at == 400) runner.press(DemoClient.tr("familytree.frame.button"));
        if (at > 400 && at % 5 == 0) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (!server.submit(() -> holdsKit(player)).get()) {
                if (at > 520) throw new AssertionError("A creative player with a full inventory got no framed tree. Status: " + status());
                return;
            }
            server.submit(() -> requireReplacedItemThrown(server)).get();
            runner.capture(client, "frame-10-creative-full-inventory.png");
            Files.writeString(client.gameDirectory.toPath().resolve("demo-result.txt"), "PASS: Frame button; upload of " + maps
                    + " maps (" + kit.columns() + " by " + kit.rows() + "); empty maps paid in survival; item use hangs the tree;"
                    + " right click turns no tile and uses no item; a punch takes the whole tree down as one item; the item hangs again;"
                    + " a second tree without enough maps is refused; a creative player with a full inventory gets the tree in the hand\n");
            client.stop();
        }
    }

    // Reflection keeps this development-only runner usable across the supported game APIs.
    private static void hideHud(Minecraft client, boolean hidden) throws ReflectiveOperationException {
        try {
            client.options.getClass().getField("hideGui").setBoolean(client.options, hidden);
        } catch (NoSuchFieldException newerVersion) {
            Object hud = client.gui.getClass().getField("hud").get(client.gui);
            var field = hud.getClass().getDeclaredField("isHidden");
            field.setAccessible(true);
            field.setBoolean(hud, hidden);
        }
    }

    private String status() throws Exception {
        var field = FamilyTreeViewScreen.class.getDeclaredField("status");
        field.setAccessible(true);
        Object status = field.get(tree);
        return status == null ? "" : ((Component) status).getString();
    }

    private static Void setUp(MinecraftServer server, UUID id) {
        for (String command : new String[]{"gamemode survival @a", "difficulty peaceful", "time set day", "weather clear",
                "kill @e[type=!minecraft:player]", "fill -8 100 -6 8 100 7 smooth_stone", "fill -8 101 -6 8 108 5 air",
                "fill -8 101 " + WALL_Z + " 8 108 " + WALL_Z + " spruce_planks", "clear @a", "tp @a 0.5 101 2.5 0 0",
                "give @a minecraft:map " + EMPTY_MAPS})
            command(server, command);
        FamilyTreeState state = FamilyTreeState.get(server);
        state.removeMatching(pet -> true);
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        String owner = player.getScoreboardName();
        AnimalRecord moss = pet("Moss", null, null, "minecraft:pale", 2, id, owner);
        AnimalRecord fern = pet("Fern", null, null, "minecraft:woods", 4, id, owner);
        moss.markDeceased(82, 5000, new AnimalRecord.DeathCause("Creeper", "explosion"));
        AnimalRecord juniper = pet("Juniper", moss, fern, "minecraft:woods", 18, id, owner);
        AnimalRecord willow = pet("Willow", moss, fern, "minecraft:chestnut", 44, id, owner);
        AnimalRecord cedar = pet("Cedar", null, null, "minecraft:snowy", 41, id, owner);
        AnimalRecord clover = pet("Clover", willow, cedar, "minecraft:chestnut", 108, id, owner);
        AnimalRecord birch = pet("Birch", willow, cedar, "minecraft:snowy", 108, id, owner);
        for (AnimalRecord pet : List.of(moss, fern, juniper, willow, cedar, clover, birch)) state.put(pet);
        return null;
    }

    private static AnimalRecord pet(String name, AnimalRecord a, AnimalRecord b, String variant, long day, UUID owner, String ownerName) {
        return new AnimalRecord(UUID.nameUUIDFromBytes(("frame/" + name).getBytes(StandardCharsets.UTF_8)), "minecraft:wolf", name, false,
                a == null ? null : a.id(), b == null ? null : b.id(), day, 1000, false, null, null, owner, ownerName, variant, null, null);
    }

    private static void command(MinecraftServer server, String command) {
        server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
    }

    private static List<ItemFrame> tiles(MinecraftServer server) {
        return server.overworld().getEntitiesOfClass(ItemFrame.class, ROOM).stream().filter(FramedTrees::holdsTile).toList();
    }

    private static FrameData carriedKit(ServerPlayer player) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            FrameData data = FramedTreeItems.read(player.getInventory().getItem(slot));
            if (data != null && data.kit()) return data;
        }
        return null;
    }

    private static int emptyMaps(ServerPlayer player) {
        int count = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(Items.MAP)) count += stack.getCount();
        }
        return count;
    }

    private static Void fillCreativeInventory(ServerPlayer player) {
        player.setGameMode(GameType.CREATIVE);
        for (int slot = 0; slot < 36; slot++) player.getInventory().setItem(slot, new ItemStack(Items.STONE, 64));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND));
        if (player.getInventory().getFreeSlot() >= 0) throw new AssertionError("The staged inventory still has a free slot");
        return null;
    }

    private static boolean holdsKit(ServerPlayer player) {
        FrameData held = FramedTreeItems.read(player.getMainHandItem());
        return held != null && held.kit();
    }

    /** Checked within the thrown item's two seconds of pickup delay, after which a full creative inventory deletes it. */
    private static Void requireReplacedItemThrown(MinecraftServer server) {
        long thrown = server.overworld().getEntitiesOfClass(ItemEntity.class, ROOM).stream()
                .filter(drop -> drop.getItem().is(Items.DIAMOND)).count();
        if (thrown != 1) throw new AssertionError("The item the framed tree replaced in the hand was not thrown, " + thrown + " found");
        if (!drops(server).isEmpty()) throw new AssertionError("A framed tree lies on the ground where a creative player deletes it");
        return null;
    }

    private static Void holdKit(ServerPlayer player) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            FrameData data = FramedTreeItems.read(stack);
            if (data == null || !data.kit()) continue;
            ItemStack held = player.getMainHandItem();
            if (held == stack) return null;
            player.getInventory().setItem(slot, held.copy());
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            return null;
        }
        throw new AssertionError("The player doesn't carry a framed tree");
    }

    /** The client decides and sends the use itself, as a right click on the wall would. */
    private static void useOnWall(Minecraft client) throws Exception {
        Object gameMode = Minecraft.class.getField("gameMode").get(client);
        BlockHitResult hit = new BlockHitResult(new Vec3(0.5, 102.5, WALL_Z), Direction.NORTH, new BlockPos(0, 102, WALL_Z), false);
        for (var method : gameMode.getClass().getMethods()) {
            if (!method.getName().equals("useItemOn") || method.getParameterCount() != 3) continue;
            method.invoke(gameMode, client.player, InteractionHand.MAIN_HAND, hit);
            return;
        }
        throw new IllegalStateException("No client item use");
    }

    private static Void requireHung(MinecraftServer server, UUID id, int maps, boolean consumed) {
        List<ItemFrame> frames = tiles(server);
        if (frames.size() != maps) throw new AssertionError("The wall holds " + frames.size() + " of " + maps + " maps");
        if (frames.stream().anyMatch(frame -> frame.getDirection() != Direction.NORTH || frame.getPos().getZ() != WALL_Z - 1))
            throw new AssertionError("A map hangs off the wall");
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (consumed && carriedKit(player) != null) throw new AssertionError("Hanging the tree in survival kept the item");
        return null;
    }

    private static Void turnAndPunch(MinecraftServer server, UUID id) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        List<ItemFrame> frames = tiles(server);
        ItemFrame frame = frames.get(frames.size() / 2);
        try {
            for (var method : ItemFrame.class.getMethods()) {
                if (!method.getName().equals("interact") || method.getParameterTypes()[1] != InteractionHand.class) continue;
                Object result = method.getParameterCount() == 2 ? method.invoke(frame, player, InteractionHand.MAIN_HAND)
                        : method.invoke(frame, player, InteractionHand.MAIN_HAND, Vec3.ZERO);
                if (!((InteractionResult) result).consumesAction())
                    throw new AssertionError("A right click on a hung tree went on to use the held item");
                break;
            }
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
        if (frame.getRotation() != 0) throw new AssertionError("A right click turned one map of the picture");
        player.attack(frame);
        if (!tiles(server).isEmpty()) throw new AssertionError("A punch left " + tiles(server).size() + " maps on the wall");
        List<ItemEntity> drops = drops(server);
        if (drops.size() != 1) throw new AssertionError("Taking the tree down dropped " + drops.size() + " items");
        return null;
    }

    private static List<ItemEntity> drops(MinecraftServer server) {
        return server.overworld().getEntitiesOfClass(ItemEntity.class, ROOM).stream().filter(drop -> {
            FrameData data = FramedTreeItems.read(drop.getItem());
            return data != null && data.kit();
        }).toList();
    }

    /** The drop starts inside the wall's edge and the game pushes it out, sometimes far enough that the player already has it. */
    private static Void pickUp(MinecraftServer server, UUID id) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        List<ItemEntity> drops = drops(server);
        if (drops.isEmpty()) return holdKit(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, drops.get(0).getItem().copy());
        drops.get(0).discard();
        return null;
    }

    private static String keptAfterRestart(MinecraftServer server) {
        List<ItemFrame> frames = tiles(server);
        FrameData first = FramedTreeItems.read(frames.get(0).getItem());
        if (frames.size() != first.maps().length) throw new AssertionError("The restart kept " + frames.size() + " of " + first.maps().length + " maps");
        for (ItemFrame frame : frames) {
            FrameData tile = FramedTreeItems.read(frame.getItem());
            MapItemSavedData map = mapData(server, tile.map());
            if (map == null || !map.locked) throw new AssertionError("Map " + tile.map() + " is missing or unlocked after the restart");
            boolean drawn = false;
            for (byte color : map.colors) drawn |= color != map.colors[0];
            if (!drawn) throw new AssertionError("Map " + tile.map() + " is blank after the restart");
        }
        return "the framed tree's " + frames.size() + " maps and item frames kept their picture after a restart";
    }

    private static MapItemSavedData mapData(MinecraftServer server, int map) {
        try {
            for (var method : server.overworld().getClass().getMethods()) {
                if (!method.getName().equals("getMapData") || method.getParameterCount() != 1) continue;
                Class<?> key = method.getParameterTypes()[0];
                return (MapItemSavedData) method.invoke(server.overworld(), key == String.class ? "map_" + map : key.getConstructor(int.class).newInstance(map));
            }
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
        return null;
    }
}

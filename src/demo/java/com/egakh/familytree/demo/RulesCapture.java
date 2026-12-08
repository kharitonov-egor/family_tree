package com.egakh.familytree.demo;

import com.egakh.familytree.client.FamilyTreeClient;
import com.egakh.familytree.client.screen.BreedingPlannerScreen;
import com.egakh.familytree.client.screen.FamilyTreeBrowserScreen;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.FamilyTreeState;
import com.egakh.familytree.network.payloads.FamilyTreeSnapshotPayload;
import com.egakh.familytree.util.EntityVariants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Stages two horses with fixed stats and two named frogs, then captures the planner, Best pairs, and the chest menu's
 * plan book. Fixed stats make the captures comparable between builds, with and without a breeding rule data pack.
 */
public final class RulesCapture {
    private final Map<String, UUID> ids = new LinkedHashMap<>();
    private int tick;
    private volatile String failure;
    private FamilyTreeBrowserScreen browser;
    private FamilyTreeSnapshotPayload snapshot;

    public void tick(Minecraft client, DemoClient runner) throws Exception {
        if (client.level == null || client.player == null) return;
        if (failure != null) throw new AssertionError(failure);
        tick++;
        MinecraftServer server = client.getSingleplayerServer();
        UUID playerId = client.player.getUUID();
        if (tick == 1) server.execute(() -> {
            try { setup(server, playerId); }
            catch (Throwable error) { failure = error.toString(); }
        });
        if (tick == 40) {
            runner.capture(client, "rules-world.png");
            browser = new FamilyTreeBrowserScreen();
            runner.show(client, browser);
            FamilyTreeClient.requestSnapshot(false);
        }
        if (tick == 70) {
            snapshot = snapshot();
            if (snapshot == null) throw new AssertionError("No snapshot reached the browser");
            for (String name : ids.keySet()) {
                AnimalRecord record = snapshot.records().stream().filter(pet -> pet.id().equals(ids.get(name))).findFirst().orElse(null);
                if (record == null) throw new AssertionError(name + " is missing from the snapshot");
            }
            runner.show(client, new BreedingPlannerScreen(browser, snapshot, ids.get("Quill"), ids.get("Sorrel")));
        }
        if (tick == 90) {
            runner.capture(client, "rules-horse-planner.png");
            runner.press(DemoClient.tr("familytree.planner.best"));
        }
        if (tick == 120) {
            runner.capture(client, "rules-best-pairs.png");
            runner.show(client, new BreedingPlannerScreen(browser, snapshot, ids.get("Lily"), ids.get("Moss")));
        }
        if (tick == 140) {
            runner.capture(client, "rules-frog-planner.png");
            runner.show(client, null);
            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayer(playerId);
                server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "familytree menu");
            });
        }
        if (tick == 160) clickItem(client, "Quill");
        if (tick == 180) clickItem(client, DemoClient.tr("familytree.menu.plan"));
        if (tick == 200) clickItem(client, "Sorrel");
        if (tick >= 220 && tick < 300 && tick % 10 == 0) {
            if (!(runner.current(client) instanceof BookViewScreen book))
                throw new AssertionError("The chest menu plan opened " + runner.current(client) + ", not a book");
            book.setPage((tick - 220) / 10);
        }
        if (tick >= 225 && tick < 300 && tick % 10 == 5) runner.capture(client, "rules-menu-book-" + ((tick - 225) / 10 + 1) + ".png");
        if (tick == 300) runner.show(client, null);
        if (tick == 310) {
            Files.writeString(client.gameDirectory.toPath().resolve("demo-result.txt"),
                    "PASS: rules; staged horses and frogs; planner, best pairs, frog planner, chest menu book\n");
            client.stop();
        }
    }

    private void setup(MinecraftServer server, UUID playerId) throws Exception {
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        for (String command : new String[]{"gamemode creative @a", "time set day", "gamerule doDaylightCycle false", "weather clear",
                "kill @e[type=!minecraft:player]", "fill -12 100 -6 12 100 12 grass_block", "fill -12 101 -6 12 106 12 air",
                "tp @a 0 103 -6 0 25"})
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
        FamilyTreeState.get(server).removeMatching(pet -> true);
        ServerLevel world = server.overworld();
        horse(world, player, "Quill", -3, 4, "CHESTNUT", "WHITE_DOTS", 0.30, 0.80, 26);
        horse(world, player, "Sorrel", 0, 4, "BLACK", "NONE", 0.25, 0.70, 22);
        frog(world, player, "Lily", 3.5, 3, "minecraft:warm");
        frog(world, player, "Moss", 5.5, 3, "minecraft:cold");
        for (UUID id : ids.values())
            if (FamilyTreeState.get(server).get(id) == null) throw new AssertionError("An animal was not recorded");
    }

    private void horse(ServerLevel world, ServerPlayer owner, String name, double x, double z, String coat, String markings,
                       double speed, double jump, double health) throws Exception {
        Animal animal = HorseCapture.create(world, "HORSE");
        animal.setPos(x, 101, z);
        animal.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(speed);
        animal.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(jump);
        animal.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        animal.setHealth(animal.getMaxHealth());
        for (Method method : animal.getClass().getDeclaredMethods()) {
            if (!method.getName().equals("setVariantAndMarkings")) continue;
            method.setAccessible(true);
            method.invoke(animal, constant(method.getParameterTypes()[0], coat), constant(method.getParameterTypes()[1], markings));
        }
        animal.setCustomName(Component.literal(name));
        animal.setCustomNameVisible(true);
        animal.getClass().getMethod("tameWithName", Player.class).invoke(animal, owner);
        world.addFreshEntity(animal);
        ids.put(name, animal.getUUID());
    }

    private void frog(ServerLevel world, ServerPlayer owner, String name, double x, double z, String variant) throws Exception {
        Animal frog = HorseCapture.create(world, "FROG");
        frog.setPos(x, 101, z);
        EntityVariants.apply(frog, variant, world.registryAccess());
        frog.setCustomNameVisible(true);
        world.addFreshEntity(frog);
        AnimalCapture.nameTag(owner, frog, name);
        ids.put(name, frog.getUUID());
    }

    private static Object constant(Class<?> type, String name) {
        for (Object value : type.getEnumConstants()) if (((Enum<?>) value).name().equals(name)) return value;
        throw new IllegalArgumentException(name);
    }

    private static void clickItem(Minecraft client, String name) throws Exception {
        var menu = client.player.containerMenu;
        int slot = -1;
        for (int i = 0; i < Math.min(54, menu.slots.size()); i++)
            if (menu.slots.get(i).getItem().getHoverName().getString().equals(name)) slot = i;
        if (slot < 0) throw new AssertionError("The chest menu has no " + name);
        for (Method method : client.gameMode.getClass().getMethods()) {
            boolean click = method.getName().equals("handleInventoryMouseClick") || method.getName().equals("handleContainerInput");
            if (!click || method.getParameterCount() != 5) continue;
            Object pickup = null;
            for (Object value : method.getParameterTypes()[3].getEnumConstants())
                if (((Enum<?>) value).name().equals("PICKUP")) pickup = value;
            method.invoke(client.gameMode, menu.containerId, slot, 0, pickup, client.player);
            return;
        }
        throw new IllegalStateException("No inventory click method");
    }

    private FamilyTreeSnapshotPayload snapshot() throws Exception {
        Field field = FamilyTreeBrowserScreen.class.getDeclaredField("snapshot");
        field.setAccessible(true);
        return (FamilyTreeSnapshotPayload) field.get(browser);
    }
}

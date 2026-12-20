package com.egakh.familytree.demo;

import com.egakh.familytree.client.FamilyTreeClient;
import com.egakh.familytree.client.platform.ClientTransport;
import com.egakh.familytree.client.screen.FamilyTreeBrowserScreen;
import com.egakh.familytree.client.screen.FamilyTreeViewScreen;
import com.egakh.familytree.frame.FrameData;
import com.egakh.familytree.frame.FramedTreeItems;
import com.egakh.familytree.frame.FramedTrees;
import com.egakh.familytree.network.payloads.FamilyTreeSnapshotPayload;
import com.egakh.familytree.network.payloads.FrameTileRequest;
import com.egakh.familytree.network.payloads.OpenFamilyTreeRequest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;

/**
 * Joins a dedicated server with {@code -PdemoServer}. {@code -PframeServer=frame} frames the player's wolves and
 * hangs the tree on the wall at z 6 that the server's console built. {@code outdated} expects a Family Tree release
 * without framed trees, where the tree screen must not offer the button.
 */
public final class FrameServerCapture {
    private int tick, kitTick, slot = -1;
    private FamilyTreeBrowserScreen browser;
    private FamilyTreeViewScreen tree;
    private FrameData kit;

    public void tick(Minecraft client, DemoClient runner) throws Exception {
        if (client.level == null || client.player == null) return;
        tick++;
        String expected = System.getProperty("familytree.demo.frameServer");
        boolean outdated = expected.equals("outdated");
        if (!outdated && !expected.equals("frame")) throw new AssertionError("Unknown expectation " + expected);
        if (tick == 100) {
            browser = new FamilyTreeBrowserScreen();
            runner.show(client, browser);
            FamilyTreeClient.requestSnapshot(false);
        }
        if (tick == 160) {
            var field = FamilyTreeBrowserScreen.class.getDeclaredField("snapshot");
            field.setAccessible(true);
            var snapshot = (FamilyTreeSnapshotPayload) field.get(browser);
            if (snapshot == null || snapshot.records().isEmpty()) throw new AssertionError("The server sent no pets");
            tree = FamilyTreeViewScreen.forSpecies(browser, snapshot, "minecraft:wolf", Component.translatable("familytree.screen.view.title", "Moss"));
            runner.show(client, tree);
        }
        if (tick == 200) {
            runner.capture(client, "frame-server-" + expected + "-tree.png");
            String label = DemoClient.tr("familytree.frame.button");
            boolean button = tree.children().stream().anyMatch(widget -> widget instanceof Button found && found.getMessage().getString().equals(label));
            if (outdated) {
                if (ClientTransport.canSend(FrameTileRequest.TYPE)) throw new AssertionError("The older server claims to take framed trees");
                if (!ClientTransport.canSend(OpenFamilyTreeRequest.TYPE)) throw new AssertionError("The older server has no Family Tree channels");
                if (button) throw new AssertionError("The tree screen offers Frame on a server that can't take it");
                if (client.getConnection() == null) throw new AssertionError("The client was disconnected");
                Files.writeString(client.gameDirectory.toPath().resolve("demo-result.txt"),
                        "PASS: joined a server with an older Family Tree; the browser and tree load; no Frame button; still connected\n");
                client.stop();
                return;
            }
            if (!button) throw new AssertionError("The tree screen has no Frame button on a server that takes framed trees");
            runner.press(label);
        }
        if (outdated || tick <= 200) return;
        if (kit == null) {
            for (int hotbar = 0; hotbar < 9 && kit == null; hotbar++) {
                FrameData data = FramedTreeItems.read(client.player.getInventory().getItem(hotbar));
                if (data == null || !data.kit()) continue;
                kit = data;
                slot = hotbar;
                kitTick = tick;
            }
            if (kit == null && tick > 900) throw new AssertionError("The server never gave a framed tree");
            return;
        }
        int at = tick - kitTick;
        if (at == 20) runner.capture(client, "frame-server-status.png");
        if (at == 30) {
            runner.show(client, null);
            var inventory = client.player.getInventory();
            try {
                inventory.getClass().getMethod("setSelectedSlot", int.class).invoke(inventory, slot);
            } catch (NoSuchMethodException olderVersion) {
                inventory.getClass().getField("selected").setInt(inventory, slot);
            }
        }
        if (at == 60) {
            runner.capture(client, "frame-server-item.png");
            Object gameMode = Minecraft.class.getField("gameMode").get(client);
            BlockHitResult hit = new BlockHitResult(new Vec3(0.5, 102.5, 6), Direction.NORTH, new BlockPos(0, 102, 6), false);
            for (var method : gameMode.getClass().getMethods()) {
                if (method.getName().equals("useItemOn") && method.getParameterCount() == 3)
                    method.invoke(gameMode, client.player, InteractionHand.MAIN_HAND, hit);
            }
        }
        if (at == 140) {
            int hung = 0;
            for (Entity entity : client.level.entitiesForRendering())
                if (entity instanceof ItemFrame frame && FramedTrees.holdsTile(frame)) hung++;
            if (hung != kit.maps().length) throw new AssertionError("The client sees " + hung + " of " + kit.maps().length + " maps on the wall");
            runner.capture(client, "frame-server-hung.png");
            Files.writeString(client.gameDirectory.toPath().resolve("demo-result.txt"), "PASS: on a dedicated server, Frame gave a tree of "
                    + kit.columns() + " by " + kit.rows() + " maps and the client's item use hung all " + hung + "\n");
            client.stop();
        }
    }
}

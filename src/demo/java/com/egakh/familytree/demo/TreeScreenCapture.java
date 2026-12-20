package com.egakh.familytree.demo;

import com.egakh.familytree.client.FamilyTreeClient;
import com.egakh.familytree.client.screen.FamilyTreeBrowserScreen;
import com.egakh.familytree.client.screen.FamilyTreeViewScreen;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.FamilyTreeState;
import com.egakh.familytree.data.HorseStats;
import com.egakh.familytree.network.payloads.FamilyTreeSnapshotPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Captures the tree screen's layout at the window's GUI scale: the example family, a four-generation horse tree with
 * stats, the drawer, the status after Frame, the parent editor, the rename dialog, and a species view with pages. It uses no API newer than 1.6.0,
 * so copying it into a 1.6.0 checkout captures the same scenes before the change.
 */
public final class TreeScreenCapture {
    private int tick;
    private FamilyTreeBrowserScreen browser;
    private FamilyTreeViewScreen tree;
    private FamilyTreeSnapshotPayload snapshot;
    private String prefix;
    private final List<String> notes = new ArrayList<>();

    public void tick(Minecraft client, DemoClient runner) throws Exception {
        if (client.level == null || client.player == null) return;
        tick++;
        MinecraftServer server = client.getSingleplayerServer();
        UUID owner = client.player.getUUID();
        if (tick == 30) {
            prefix = "tree-s" + Math.round(client.getWindow().getWidth() / (double) client.getWindow().getGuiScaledWidth());
            server.submit(() -> {
                for (String command : new String[]{"gamemode creative @a", "time set day", "weather clear"})
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
                FamilyTreeState state = FamilyTreeState.get(server);
                state.removeMatching(pet -> true);
                for (AnimalRecord record : family(owner)) state.put(record);
            }).get();
        }
        if (tick == 40) {
            browser = new FamilyTreeBrowserScreen();
            runner.show(client, browser);
            FamilyTreeClient.requestSnapshot(false);
        }
        if (tick == 60) {
            runner.show(client, FamilyTreeViewScreen.example(browser));
        }
        if (tick == 80) runner.capture(client, prefix + "-01-example-tree.png");
        if (tick == 90) {
            var field = FamilyTreeBrowserScreen.class.getDeclaredField("snapshot");
            field.setAccessible(true);
            snapshot = (FamilyTreeSnapshotPayload) field.get(browser);
            if (snapshot == null || snapshot.records().size() != 8) throw new AssertionError("The staged horses did not arrive");
            tree = new FamilyTreeViewScreen(browser, snapshot, id("Ember"));
            runner.show(client, tree);
        }
        if (tick == 110) runner.capture(client, prefix + "-02-ember-tree.png");
        if (tick == 115) {
            if (pressIfPresent(runner, DemoClient.tr("familytree.screen.more"))) notes.add("drawer");
        }
        if (tick == 125 && notes.contains("drawer")) runner.capture(client, prefix + "-03-ember-drawer.png");
        if (tick == 130) {
            runner.show(client, tree);
            runner.press(DemoClient.tr("familytree.frame.button"));
        }
        if (tick > 130 && tick < 400 && tick % 5 == 0 && !notes.contains("framed") && !status().isEmpty()
                && !status().equals(DemoClient.tr("familytree.frame.preparing"))
                && !status().equals(DemoClient.tr("familytree.frame.sending"))) {
            notes.add("framed");
            runner.capture(client, prefix + "-04-after-frame.png");
        }
        if (tick == 400) {
            if (!notes.contains("framed")) throw new AssertionError("Frame did not finish: " + status());
            runner.show(client, tree);
            if (!pressIfPresent(runner, DemoClient.tr("familytree.parents.edit_button")))
                runner.press(DemoClient.tr("familytree.parents.button"));
        }
        if (tick == 420) runner.capture(client, prefix + "-05-edit-parents.png");
        if (tick == 430) {
            runner.show(client, tree);
            runner.press(DemoClient.tr("familytree.rename.button"));
        }
        if (tick == 450) runner.capture(client, prefix + "-06-rename.png");
        if (tick == 460) runner.show(client, FamilyTreeViewScreen.forSpecies(browser, snapshot, "minecraft:horse",
                Component.translatable("entity.minecraft.horse")));
        if (tick == 480) runner.capture(client, prefix + "-07-horse-species.png");
        if (tick == 485) {
            List<AnimalRecord> herd = new ArrayList<>();
            for (int i = 0; i < 80; i++) herd.add(horse(String.format("Herd %02d", i), null, null, i, "white/none", 0.2, 0.6, 20.0, owner));
            tree = FamilyTreeViewScreen.forSpecies(browser, new FamilyTreeSnapshotPayload(herd, 120, 0L, false, false, false),
                    "minecraft:horse", Component.translatable("entity.minecraft.horse"));
            runner.show(client, tree);
        }
        if (tick == 487 && pressIfPresent(runner, DemoClient.tr("familytree.screen.more"))) notes.add("paged drawer");
        if (tick == 489) runner.capture(client, prefix + "-08-paged-species.png");
        if (tick == 491) {
            int first = page();
            runner.press(">");
            if (page() == first) throw new IllegalStateException("The next page button did not turn the page");
            notes.add("second page");
        }
        if (tick == 494) runner.capture(client, prefix + "-09-second-page.png");
        if (tick == 500) {
            Files.writeString(client.gameDirectory.toPath().resolve("demo-result.txt"), "PASS: " + prefix + " " + notes + "\n");
            client.stop();
        }
    }

    private boolean pressIfPresent(DemoClient runner, String label) throws Exception {
        for (var widget : tree.children())
            if (widget instanceof Button button && button.getMessage().getString().equals(label)) {
                runner.press(label);
                return true;
            }
        return false;
    }

    private int page() throws Exception {
        var field = FamilyTreeViewScreen.class.getDeclaredField("page");
        field.setAccessible(true);
        return field.getInt(tree);
    }

    private String status() throws Exception {
        var field = FamilyTreeViewScreen.class.getDeclaredField("status");
        field.setAccessible(true);
        Object status = field.get(tree);
        return status == null ? "" : ((Component) status).getString();
    }

    private static List<AnimalRecord> family(UUID owner) {
        AnimalRecord comet = horse("Comet", null, null, 2, "chestnut/white", 0.2400, 0.70, 26.0, owner);
        AnimalRecord dusk = horse("Dusk", null, null, 3, "black/none", 0.2100, 0.80, 22.0, owner);
        AnimalRecord sable = horse("Sable", null, null, 10, "gray/white_dots", 0.2300, 0.65, 28.0, owner);
        AnimalRecord ember = horse("Ember", comet, dusk, 40, "chestnut/none", 0.2550, 0.76, 25.0, owner);
        AnimalRecord nova = horse("Nova", ember, sable, 96, "gray/white", 0.2800, 0.78, 27.0, owner);
        AnimalRecord pip = horse("Pip", ember, sable, 98, "chestnut/white_dots", 0.2200, 0.62, 21.0, owner);
        AnimalRecord ash = horse("Ash", null, null, 60, "darkbrown/none", 0.2350, 0.72, 24.0, owner);
        AnimalRecord rosemary = horse("Rosemary", nova, ash, 140, "creamy/white_field", 0.2700, 0.74, 26.0, owner);
        dusk.markDeceased(70, 0L, new AnimalRecord.DeathCause(null, "fall"));
        return List.of(comet, dusk, sable, ember, nova, pip, ash, rosemary);
    }

    private static AnimalRecord horse(String name, AnimalRecord a, AnimalRecord b, long birthDay, String variant,
                                      double speed, double jump, double health, UUID owner) {
        AnimalRecord record = new AnimalRecord(id(name), "minecraft:horse", name, false,
                a == null ? null : a.id(), b == null ? null : b.id(), birthDay, 1000L, false, null, null,
                owner, "Alex", variant, null, null);
        record.setHorseStats(new HorseStats(speed, jump, health, null));
        return record;
    }

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("familytree:treescreen/" + name).getBytes(StandardCharsets.UTF_8));
    }
}

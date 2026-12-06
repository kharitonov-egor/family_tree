package com.egakh.familytree.demo;

import com.egakh.familytree.client.FamilyTreeClient;
import com.egakh.familytree.client.screen.FamilyTreeBrowserScreen;
import com.egakh.familytree.client.screen.FamilyTreeViewScreen;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.FamilyTreeState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

/**
 * Captures what a new player sees: the browser for an empty history, the browser after discovery found three pets
 * with unknown parents, the example family when the build has one, and the chest menu's info item. It uses only API
 * that 1.4.0 also has, so the same scene captures the before and after images.
 */
final class OnboardingCapture {
    private int tick;
    private String exampleResult = "no example family in this build";

    void tick(Minecraft client, DemoClient runner) throws Exception {
        tick++;
        var server = client.getSingleplayerServer();
        if (tick == 1) server.execute(() -> {
            for (String command : List.of("gamemode creative @a", "time set day", "weather clear"))
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
            FamilyTreeState.get(server).removeMatching(pet -> true);
        });
        if (tick == 10) openBrowser(client, runner);
        if (tick == 40) runner.capture(client, "onboarding-empty.png");
        if (tick == 45) {
            UUID owner = client.player.getUUID();
            String ownerName = client.player.getName().getString();
            List<AnimalRecord> found = List.of(wolf("Biscuit", "minecraft:pale", 3, owner, ownerName),
                    wolf("Juniper", "minecraft:woods", 5, owner, ownerName), wolf("Pepper", "minecraft:ashen", 8, owner, ownerName));
            server.execute(() -> found.forEach(FamilyTreeState.get(server)::put));
        }
        if (tick == 55) openBrowser(client, runner);
        if (tick == 85) runner.capture(client, "onboarding-near-empty.png");
        if (tick == 90) {
            Method example = exampleFactory();
            if (example != null) {
                runner.show(client, (Screen) example.invoke(null, runner.current(client)));
                exampleResult = "example family";
            }
        }
        if (tick == 115 && exampleFactory() != null) runner.capture(client, "onboarding-example-tree.png");
        if (tick == 120) {
            runner.show(client, null);
            server.execute(() -> server.getCommands().performPrefixedCommand(
                    server.getPlayerList().getPlayer(client.player.getUUID()).createCommandSourceStack(), "familytree menu"));
        }
        if (tick == 150) hoverInfoItem(client, runner);
        if (tick == 165) runner.capture(client, "onboarding-menu-info.png");
        if (tick == 175) {
            Files.writeString(client.gameDirectory.toPath().resolve("demo-result.txt"),
                    "PASS: onboarding scene; empty browser; near-empty browser; " + exampleResult + "; chest menu info item\n",
                    StandardCharsets.UTF_8);
            client.stop();
        }
    }

    private static void openBrowser(Minecraft client, DemoClient runner) throws Exception {
        runner.show(client, new FamilyTreeBrowserScreen());
        FamilyTreeClient.requestSnapshot(false);
    }

    private static Method exampleFactory() {
        try {
            return FamilyTreeViewScreen.class.getMethod("example", Screen.class);
        } catch (NoSuchMethodException olderBuild) {
            return null;
        }
    }

    private static AnimalRecord wolf(String name, String variant, long day, UUID owner, String ownerName) {
        return new AnimalRecord(UUID.nameUUIDFromBytes(("onboarding/" + name).getBytes(StandardCharsets.UTF_8)),
                "minecraft:wolf", name, false, null, null, day, 1000, false, null, null, owner, ownerName, variant, null, null);
    }

    /** Puts the game's cursor over the info item, so the screenshot shows its tooltip. No mouse event is sent. */
    private static void hoverInfoItem(Minecraft client, DemoClient runner) throws Exception {
        if (!(runner.current(client) instanceof AbstractContainerScreen<?> chest))
            throw new AssertionError("/familytree menu did not open a chest, but " + runner.current(client));
        String title = DemoClient.tr("familytree.menu.count", 3);
        var menu = client.player.containerMenu;
        var slot = menu.slots.stream().limit(54).filter(candidate -> candidate.getItem().getHoverName().getString().equals(title))
                .findFirst().orElseThrow(() -> new AssertionError("The chest menu has no item named " + title));
        int left = field(AbstractContainerScreen.class, "leftPos").getInt(chest);
        int top = field(AbstractContainerScreen.class, "topPos").getInt(chest);
        double scale = (double) client.getWindow().getWidth() / chest.width;
        field(client.mouseHandler.getClass(), "xpos").setDouble(client.mouseHandler, (left + slot.x + 8) * scale);
        field(client.mouseHandler.getClass(), "ypos").setDouble(client.mouseHandler, (top + slot.y + 8) * scale);
    }

    private static java.lang.reflect.Field field(Class<?> owner, String name) throws NoSuchFieldException {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}

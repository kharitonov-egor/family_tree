package com.egakh.familytree.demo;

import com.egakh.familytree.client.FamilyTreeClient;
import com.egakh.familytree.client.screen.FamilyTreeBrowserScreen;
import com.egakh.familytree.client.screen.FamilyTreeSettingsScreen;
import com.egakh.familytree.client.screen.FamilyTreeViewScreen;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.FamilyTreeState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

/**
 * Captures what a new player sees: the browser for an empty history, the browser after discovery found three pets
 * with unknown parents, the example family when the build has one, the settings that can hide it, and the chest menu's
 * info item. It uses only API that 1.4.0 also has, so the same scene captures the before and after images.
 */
final class OnboardingCapture {
    private int tick;
    private String exampleResult = "no example family in this build";
    private String settingResult = "no setting for it in this build";
    private boolean hasExampleSetting;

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
        if (tick == 120) openBrowser(client, runner);
        if (tick == 140) runner.show(client, new FamilyTreeSettingsScreen(runner.current(client)));
        if (tick == 150) runner.capture(client, "onboarding-settings.png");
        if (tick == 155 && hasExampleSetting(client, runner)) runner.press(exampleSetting(true));
        if (tick == 165) {
            runner.capture(client, "onboarding-settings-off.png");
            runner.current(client);
            runner.press(DemoClient.tr("familytree.screen.back"));
        }
        if (tick == 175) {
            runner.capture(client, "onboarding-example-off.png");
            if (hasExampleSetting) requireExampleHidden(client, runner);
        }
        if (tick == 180) {
            runner.show(client, null);
            server.execute(() -> server.getCommands().performPrefixedCommand(
                    server.getPlayerList().getPlayer(client.player.getUUID()).createCommandSourceStack(), "familytree menu"));
        }
        if (tick == 210) hoverInfoItem(client, runner);
        if (tick == 225) runner.capture(client, "onboarding-menu-info.png");
        if (tick == 235) {
            Files.writeString(client.gameDirectory.toPath().resolve("demo-result.txt"),
                    "PASS: onboarding scene; empty browser; near-empty browser; " + exampleResult + "; " + settingResult
                            + "; chest menu info item\n", StandardCharsets.UTF_8);
            client.stop();
        }
    }

    private static String exampleSetting(boolean shown) {
        return DemoClient.tr("familytree.screen.settings.show_example",
                Component.translatable(shown ? "familytree.screen.settings.on" : "familytree.screen.settings.off"));
    }

    private boolean hasExampleSetting(Minecraft client, DemoClient runner) throws Exception {
        hasExampleSetting = runner.current(client).children().stream()
                .anyMatch(widget -> widget instanceof Button button && button.getMessage().getString().equals(exampleSetting(true)));
        return hasExampleSetting;
    }

    /** Turns the setting on again before any check can fail, because the next demo run in this folder expects the example. */
    private void requireExampleHidden(Minecraft client, DemoClient runner) throws Exception {
        Screen browser = runner.current(client);
        boolean shownWhileOff = field(FamilyTreeBrowserScreen.class, "exampleShown").getBoolean(browser);
        boolean guideWhileOff = !((List<?>) field(FamilyTreeBrowserScreen.class, "leadLines").get(browser)).isEmpty();
        runner.show(client, new FamilyTreeSettingsScreen(browser));
        runner.press(exampleSetting(false));
        runner.press(DemoClient.tr("familytree.screen.back"));
        if (shownWhileOff) throw new AssertionError("The browser listed the example family with the setting off");
        if (!guideWhileOff) throw new AssertionError("Hiding the example family also hid the Add parents line");
        if (!field(FamilyTreeBrowserScreen.class, "exampleShown").getBoolean(browser))
            throw new AssertionError("The browser didn't list the example family after the setting was turned on again");
        settingResult = "setting hides it and shows it again";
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

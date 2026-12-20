package com.egakh.familytree.demo;

import com.egakh.familytree.client.screen.FamilyTreeBrowserScreen;
import com.egakh.familytree.client.screen.FamilyTreeViewScreen;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.network.payloads.FamilyTreeSnapshotPayload;
import com.egakh.familytree.client.FamilyTreeClient;
import com.egakh.familytree.data.FamilyTreeState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class DemoClient {
    private final GameplayCapture gameplay = new GameplayCapture();
    private final HorseCapture horses = new HorseCapture();
    private final TreeScreenCapture treeScreen = new TreeScreenCapture();
    private final AnimalCapture animals = new AnimalCapture();
    private final SwemCapture swem = new SwemCapture();
    private final FarmCapture farm = new FarmCapture();
    private final IntegrationCapture integrations = new IntegrationCapture();
    private final PlannerCapture planner = new PlannerCapture();
    private final RulesCapture rules = new RulesCapture();
    private final ModdedRulesCapture moddedRules = new ModdedRulesCapture();
    private final ModSweepCapture sweep = new ModSweepCapture();
    private final MediaCapture media = new MediaCapture();
    private final RelativesCapture relatives = new RelativesCapture();
    private final RelativesServerCapture relativesServer = new RelativesServerCapture();
    private final OnboardingCapture onboarding = new OnboardingCapture();
    private final FrameCapture frame = new FrameCapture();
    private final FrameServerCapture frameServer = new FrameServerCapture();
    private int tick;
    private int totalTicks;
    private final List<AnimalRecord> pets = new ArrayList<>();
    private FamilyTreeBrowserScreen browser;
    private AnimalRecord willow, cedar;
    private Screen currentScreen;
    private FamilyTreeSnapshotPayload beforeDiscovery;
    private FamilyTreeBrowserScreen scrolledBrowser;
    private long exportsBefore;

    public void tick(Minecraft client) {
        try {
            if (++totalTicks > 2400 && client.level == null) throw new AssertionError("Demo world did not open in two minutes");
            if (totalTicks == 600 && client.level == null) capture(client, "startup-blocked.png");
            if (client.level == null || client.player == null) return;
            if (!ModSweepCapture.MOD.isEmpty()) { sweep.tick(client, this); return; }
            if (Boolean.getBoolean("familytree.demo.gameplay")) { gameplay.tick(client, this); return; }
            if (Boolean.getBoolean("familytree.demo.horses")) { horses.tick(client, this); return; }
            if (Boolean.getBoolean("familytree.demo.planner")) { planner.tick(client, this); return; }
            if (Boolean.getBoolean("familytree.demo.rules")) {
                if (ModdedRulesCapture.SPECIES.isEmpty()) rules.tick(client, this);
                else moddedRules.tick(client, this);
                return;
            }
            if (Boolean.getBoolean("familytree.demo.animals")) { animals.tick(client, this); return; }
            if (Boolean.getBoolean("familytree.demo.swem")) { swem.tick(client, this); return; }
            if (Boolean.getBoolean("familytree.demo.farm")) { farm.tick(client, this); return; }
            if (Boolean.getBoolean("familytree.demo.media")) { media.tick(client, this); return; }
            if (!System.getProperty("familytree.demo.relativesServer", "").isEmpty()) { relativesServer.tick(client, this); return; }
            if (Boolean.getBoolean("familytree.demo.relatives")) { relatives.tick(client, this); return; }
            if (Boolean.getBoolean("familytree.demo.integrationScene")) { integrations.tick(client, this); return; }
            if (Boolean.getBoolean("familytree.demo.onboarding")) { onboarding.tick(client, this); return; }
            if (!System.getProperty("familytree.demo.frameServer", "").isEmpty()) { frameServer.tick(client, this); return; }
            if (Boolean.getBoolean("familytree.demo.frame")) { frame.tick(client, this); return; }
            if (Boolean.getBoolean("familytree.demo.treeScreen")) { treeScreen.tick(client, this); return; }
            tick++;
            if (tick == 1) {
                exportsBefore = exportCount(client);
                AnimalRecord probe = pet("Network check", null, null, "minecraft:pale", 1);
                client.getSingleplayerServer().execute(() -> FamilyTreeState.get(client.getSingleplayerServer()).put(probe));
                pets.clear();
            }
            if (tick == 10) {
                browser = new FamilyTreeBrowserScreen();
                show(client, browser);
                FamilyTreeClient.requestSnapshot(false);
            }
            if (tick == 18) {
                FamilyTreeSnapshotPayload received = receivedSnapshot();
                if (received != null && com.egakh.familytree.util.Onboarding.nearEmpty(received.records())
                        && !browserFlag("exampleShown")) throw new AssertionError("Near-empty browser did not list the example family");
                capture(client, "browser-onboarding.png");
            }
            if (tick == 19) show(client, FamilyTreeViewScreen.example(browser));
            if (tick == 23) {
                capture(client, "example-tree.png");
                List<String> keys = new ArrayList<>(List.of("familytree.rename.button", "familytree.locate.button",
                        "familytree.export.button", "familytree.parents.button", "familytree.parents.edit_button",
                        "familytree.refresh", "familytree.planner.button", "familytree.frame.button", "familytree.export.open_folder"));
                if (com.egakh.familytree.client.integration.MapWaypoints.available()) keys.add("familytree.waypoint.button");
                for (String key : keys) requireAbsent(tr(key));
            }
            if (tick == 24) show(client, browser);
            if (tick == 25) {
                beforeDiscovery = receivedSnapshot();
                if (beforeDiscovery == null || beforeDiscovery.records().stream().noneMatch(pet -> pet.name().equals("Network check")))
                    throw new AssertionError("Server snapshot did not reach the browser");
                try { press(tr("familytree.discover.button")); }
                catch (AssertionError movedIntoMore) {
                    if (!movedIntoMore.getMessage().startsWith("Missing button")) throw movedIntoMore;
                    var discover = FamilyTreeBrowserScreen.class.getDeclaredMethod("discover");
                    discover.setAccessible(true);
                    discover.invoke(browser);
                }
            }
            if (tick == 38 && receivedSnapshot() == beforeDiscovery)
                throw new AssertionError("Discovery did not return a new snapshot");
            if (tick == 40) {
                var moss = pet("Moss", null, null, "minecraft:pale", 2);
                var fern = pet("Fern", null, null, "minecraft:woods", 4);
                moss.markDeceased(82, 5000, new AnimalRecord.DeathCause("Creeper", "explosion"));
                pet("Juniper", moss, fern, "minecraft:woods", 18);
                willow = pet("Willow", moss, fern, "minecraft:chestnut", 44);
                cedar = pet("Cedar", null, null, "minecraft:snowy", 41);
                browser = new FamilyTreeBrowserScreen();
                show(client, browser);
                FamilyTreeBrowserScreen.deliverSnapshot(snapshot());
            }
            if (tick == 70) capture(client, "browser.png");
            if (tick == 90) openTree(client);
            if (tick == 120) capture(client, "tree-before.png");
            if (tick == 180) {
                pet("Clover", willow, cedar, "minecraft:chestnut", 108);
                pet("Birch", willow, cedar, "minecraft:snowy", 108);
                openTree(client);
            }
            if (tick >= 130 && tick <= 280 && tick % 4 == 2) capture(client, String.format("demo-%04d.png", tick));
            if (tick == 220) {
                capture(client, "tree.png");
                press(tr("familytree.export.button"));
            }
            if (tick == 320) {
                show(client, new com.egakh.familytree.client.screen.FamilyTreeHelpScreen(browser));
                capture(client, "getting-started.png");
            }
            if (tick == 340) {
                client.getSingleplayerServer().execute(() -> pets.forEach(pet -> FamilyTreeState.get(client.getSingleplayerServer()).put(pet)));
                var focused = new FamilyTreeViewScreen(browser, snapshot(), willow.id());
                show(client, focused);
                press(tr("familytree.parents.edit_button"));
                currentScreen = activeScreen(client);
            }
            if (tick == 360) {
                capture(client, "parent-links.png");
                press(tr("familytree.parents.choose", 1, "Moss"));
                currentScreen = activeScreen(client);
            }
            if (tick == 380) {
                capture(client, "pet-picker.png");
                ((com.egakh.familytree.client.screen.PetPickerScreen) currentScreen).pick(cedar.id());
                currentScreen = activeScreen(client);
            }
            if (tick == 400) press(tr("familytree.parents.confirm"));
            if (tick == 420) {
                if (activeScreen(client) instanceof com.egakh.familytree.client.screen.ParentLinksScreen)
                    throw new AssertionError("Parent edit did not return to the tree");
                var check = client.getSingleplayerServer().submit(() -> FamilyTreeState.get(client.getSingleplayerServer()).get(willow.id()).parentA()).get();
                if (!cedar.id().equals(check)) throw new AssertionError("Server did not apply parent edit");
                capture(client, "parent-links-success.png");
            }
            if (tick == 450) {
                capture(client, "export-success.png");
                if (exportCount(client) <= exportsBefore) throw new AssertionError("Export did not write a PNG");
                scrolledBrowser = scrolledBrowser(client, false);
            }
            if (tick == 460) {
                capture(client, "browser-scrolled.png");
                UUID expected = clickScrolledRow(scrolledBrowser);
                requireTree(client, expected, "A click on a row of the scrolled list");
                scrolledBrowser = scrolledBrowser(client, true);
            }
            if (tick == 470) {
                capture(client, "browser-scrolled-example.png");
                int exampleTop = (Integer) browserMethod("exampleTop").invoke(scrolledBrowser);
                click(scrolledBrowser, exampleTop + 10);
                requireTree(client, null, "A click on the example card of the scrolled list");
            }
            if (tick == 480) {
                java.nio.file.Files.writeString(client.gameDirectory.toPath().resolve("demo-result.txt"),
                        "PASS: server snapshot; example family; discovery round trip; browser; tree; portraits; PNG export; help; parent picker; server parent edit; scrolled list clicks\n");
                client.stop();
            }
        } catch (Throwable failure) {
            failure.printStackTrace();
            try { java.nio.file.Files.writeString(client.gameDirectory.toPath().resolve("demo-result.txt"), "FAIL: " + failure); }
            catch (java.io.IOException ignored) {}
            client.stop();
        }
    }

    private void openTree(Minecraft client) throws Exception {
        show(client, FamilyTreeViewScreen.forSpecies(browser, snapshot(), "minecraft:wolf", Component.translatable("familytree.screen.view.title", "Moss")));
    }

    private FamilyTreeSnapshotPayload snapshot() { return new FamilyTreeSnapshotPayload(List.copyOf(pets), 108, 6000, true, true, true); }

    private AnimalRecord pet(String name, AnimalRecord a, AnimalRecord b, String variant, long day) {
        var record = new AnimalRecord(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                "minecraft:wolf", name, false, a == null ? null : a.id(), b == null ? null : b.id(),
                day, 1000, false, null, null, Minecraft.getInstance().player.getUUID(), "Alex", variant, null, null);
        pets.add(record);
        return record;
    }

    private boolean browserFlag(String name) throws Exception {
        var field = FamilyTreeBrowserScreen.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.getBoolean(browser);
    }

    /** The example family leaves out the tools that would change or save something. */
    private void requireAbsent(String label) {
        for (var widget : currentScreen.children())
            if (widget instanceof Button button && button.getMessage().getString().equals(label))
                throw new AssertionError(label + " is shown in the example family");
    }

    /** Thirty owned wolves without parents, so the list scrolls and the guide and example card show. */
    private FamilyTreeBrowserScreen scrolledBrowser(Minecraft client, boolean toBottom) throws Exception {
        List<AnimalRecord> rows = new ArrayList<>();
        UUID owner = client.player.getUUID();
        for (int i = 0; i < 30; i++) {
            String name = String.format("Row %02d", i);
            rows.add(new AnimalRecord(UUID.nameUUIDFromBytes(("scrolled/" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                    "minecraft:wolf", name, false, null, null, i, 1000, false, null, null, owner, "Alex", "minecraft:pale", null, null));
        }
        var screen = new FamilyTreeBrowserScreen();
        show(client, screen);
        FamilyTreeBrowserScreen.deliverSnapshot(new FamilyTreeSnapshotPayload(rows, 108, 6000, true, true, true));
        int maxScroll = (Integer) browserMethod("maxScroll").invoke(screen);
        int scroll = toBottom ? maxScroll : 10 * 42;
        if (maxScroll < scroll) throw new AssertionError("The thirty-row list scrolls only " + maxScroll + " pixels");
        browserField("scroll").setInt(screen, scroll);
        return screen;
    }

    /** Clicks the middle of the list through the screen's own click handler and returns the row that sits there. */
    private UUID clickScrolledRow(FamilyTreeBrowserScreen screen) throws Exception {
        int listTop = browserField("listTop").getInt(screen);
        int scroll = browserField("scroll").getInt(screen);
        int leadHeight = (Integer) browserMethod("leadHeight").invoke(screen);
        if (leadHeight <= 0) throw new AssertionError("The near-empty list shows no Add parents guide");
        int mouseY = (listTop + screen.height - 16) / 2;
        int index = Math.floorDiv(mouseY - (listTop + 4 - scroll + leadHeight), 42);
        @SuppressWarnings("unchecked")
        UUID expected = ((List<AnimalRecord>) browserField("filtered").get(screen)).get(index).id();
        click(screen, mouseY);
        return expected;
    }

    private void click(FamilyTreeBrowserScreen screen, int mouseY) throws Exception {
        var handler = FamilyTreeBrowserScreen.class.getDeclaredMethod("onMouseClick", double.class, double.class, int.class, boolean.class);
        handler.setAccessible(true);
        if (!(Boolean) handler.invoke(screen, screen.width / 2.0, (double) mouseY, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, false))
            throw new AssertionError("The scrolled browser ignored a click at y=" + mouseY);
    }

    /** A null id expects the example family's tree. */
    private void requireTree(Minecraft client, UUID expected, String what) throws Exception {
        Screen active = activeScreen(client);
        if (!(active instanceof FamilyTreeViewScreen tree)) throw new AssertionError(what + " opened " + active);
        var field = FamilyTreeViewScreen.class.getDeclaredField("focusId");
        field.setAccessible(true);
        UUID focus = (UUID) field.get(tree);
        boolean matches = expected == null ? com.egakh.familytree.client.screen.ExampleFamily.isExample(focus) : expected.equals(focus);
        if (!matches) throw new AssertionError(what + " opened the tree of " + focus + " instead of " + (expected == null ? "the example" : expected));
    }

    private static java.lang.reflect.Field browserField(String name) throws NoSuchFieldException {
        var field = FamilyTreeBrowserScreen.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static java.lang.reflect.Method browserMethod(String name) throws NoSuchMethodException {
        var method = FamilyTreeBrowserScreen.class.getDeclaredMethod(name);
        method.setAccessible(true);
        return method;
    }

    private FamilyTreeSnapshotPayload receivedSnapshot() throws Exception {
        var field = FamilyTreeBrowserScreen.class.getDeclaredField("snapshot");
        field.setAccessible(true);
        return (FamilyTreeSnapshotPayload) field.get(browser);
    }

    // Reflection keeps this development-only runner usable across the supported game APIs.
    private Screen activeScreen(Minecraft client) throws Exception {
        try { return (Screen) Minecraft.class.getField("screen").get(client); }
        catch (NoSuchFieldException newerVersion) {
            return (Screen) client.gui.getClass().getMethod("screen").invoke(client.gui);
        }
    }

    Screen current(Minecraft client) throws Exception {
        currentScreen = activeScreen(client);
        return currentScreen;
    }

    void show(Minecraft client, Screen screen) throws Exception {
        currentScreen = screen;
        try { Minecraft.class.getMethod("setScreen", Screen.class).invoke(client, screen); }
        catch (NoSuchMethodException newerVersion) { Minecraft.class.getMethod("setScreenAndShow", Screen.class).invoke(client, screen); }
    }

    /** Buttons are found by their text, so look it up in the game's current language. */
    static String tr(String key, Object... args) {
        return net.minecraft.network.chat.Component.translatable(key, args).getString();
    }

    void press(String label) throws Exception {
        for (var widget : currentScreen.children()) {
            if (!(widget instanceof Button button) || !button.getMessage().getString().equals(label)) continue;
            if (!button.active) throw new AssertionError(label + " is disabled");
            try { Button.class.getMethod("onPress").invoke(button); }
            catch (NoSuchMethodException newerVersion) {
                var infoType = Class.forName("net.minecraft.client.input.MouseButtonInfo");
                var eventType = Class.forName("net.minecraft.client.input.MouseButtonEvent");
                Object info = infoType.getConstructor(int.class, int.class).newInstance(0, 0);
                Object event = eventType.getConstructor(double.class, double.class, infoType)
                        .newInstance((double) button.getX() + 2, (double) button.getY() + 2, info);
                Button.class.getMethod("onPress", Class.forName("net.minecraft.client.input.InputWithModifiers")).invoke(button, event);
            }
            return;
        }
        throw new AssertionError("Missing button: " + label);
    }

    long exportCount(Minecraft client) throws java.io.IOException {
        var directory = client.gameDirectory.toPath().resolve("screenshots/familytree");
        if (!java.nio.file.Files.exists(directory)) return 0;
        try (var files = java.nio.file.Files.list(directory)) { return files.filter(file -> file.toString().endsWith(".png")).count(); }
    }

    void capture(Minecraft client, String name) throws Exception {
        Object renderTarget;
        try { renderTarget = Minecraft.class.getMethod("getMainRenderTarget").invoke(client); }
        catch (NoSuchMethodException newerVersion) {
            Object renderer = Minecraft.class.getField("gameRenderer").get(client);
            renderTarget = renderer.getClass().getMethod("mainRenderTarget").invoke(renderer);
        }
        for (var method : Screenshot.class.getMethods()) {
            if (!method.getName().equals("grab") || method.getParameterCount() < 4 || method.getParameterTypes()[1] != String.class) continue;
            java.util.function.Consumer<Component> callback = message -> {};
            if (method.getParameterCount() == 5)
                method.invoke(null, client.gameDirectory, name, renderTarget, 1, callback);
            else method.invoke(null, client.gameDirectory, name, renderTarget, callback);
            return;
        }
        throw new IllegalStateException("Screenshot API missing");
    }
}

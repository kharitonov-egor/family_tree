package com.egakh.familytree.demo;

import com.egakh.familytree.breeding.BreedingRules;
import com.egakh.familytree.breeding.VariantOdds;
import com.egakh.familytree.client.FamilyTreeClient;
import com.egakh.familytree.client.screen.BreedingPlannerScreen;
import com.egakh.familytree.client.screen.FamilyTreeBrowserScreen;
import com.egakh.familytree.client.screen.FamilyTreeViewScreen;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.FamilyTreeState;
import com.egakh.familytree.network.payloads.FamilyTreeSnapshotPayload;
import com.egakh.familytree.util.EntityVariants;
import com.egakh.familytree.util.VariantRules;
import com.egakh.familytree.util.VariantText;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Plans and breeds two animals of a modded species, each named after its variant. Then it runs the mod's own breeding
 * code for every pair of variants and compares the babies with the odds the client's planner shows.
 */
public final class ModdedRulesCapture {
    static final String SPECIES = System.getProperty("familytree.demo.moddedAnimal", "");
    private static final String FOOD = System.getProperty("familytree.demo.moddedFood", "minecraft:wheat");
    private static final String PAIR = System.getProperty("familytree.demo.moddedVariants", "");
    private static final boolean WITHOUT_RULE = Boolean.getBoolean("familytree.demo.withoutRule");
    private static final boolean BUILT_IN = Boolean.getBoolean("familytree.demo.builtInOdds");
    private static final boolean SCREENS_ONLY = Boolean.getBoolean("familytree.demo.screensOnly");
    private static final int BABIES = 2000;

    private record Scene(Animal first, Animal second, List<String> variants) {}

    private interface Step<T> { T run() throws Exception; }

    private final List<String[]> pairs = new ArrayList<>();
    private final List<String> report = new ArrayList<>();
    private int tick, bornTick, planned, ruled;
    private boolean finished;
    private CompletableFuture<Scene> staged;
    private CompletableFuture<UUID> baby = CompletableFuture.completedFuture(null);
    private CompletableFuture<Map<String, Integer>> batch;
    private Scene scene;
    private FamilyTreeBrowserScreen browser;

    public void tick(Minecraft client, DemoClient runner) throws Exception {
        if (finished) return;
        tick++;
        MinecraftServer server = client.getSingleplayerServer();
        UUID playerId = client.player.getUUID();
        if (tick == 1) staged = onServer(server, () -> stage(server, playerId));
        if (tick == 40) {
            scene = staged.join();
            openBrowser(client, runner);
        }
        if (tick == 70) runner.show(client, new BreedingPlannerScreen(browser, snapshot(), scene.first().getUUID(), scene.second().getUUID()));
        if (tick == 90) {
            runner.capture(client, "rules-modded-planner.png");
            runner.show(client, null);
        }
        // The setup commands' feedback has left the chat by now.
        if (tick == 260) onServer(server, () -> {
            ServerPlayer player = server.getPlayerList().getPlayer(playerId);
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), String.format("familytree breed \"%s\" \"%s\"",
                    scene.first().getName().getString(), scene.second().getName().getString()));
            return null;
        }).join();
        if (tick == 280) {
            runner.capture(client, "rules-modded-command.png");
            onServer(server, () -> feed(server, playerId)).join();
        }
        if (tick > 280 && bornTick == 0 && baby.isDone()) {
            if (baby.join() != null) bornTick = tick;
            else if (tick > 1200) throw new AssertionError("The pair had no recorded baby");
            else baby = onServer(server, () -> AnimalCapture.childOf(server, scene.first(), scene.second()));
        }
        if (bornTick == 0) return;
        int step = tick - bornTick;
        if (step == 1) openBrowser(client, runner);
        if (step == 30) runner.show(client, new FamilyTreeViewScreen(browser, snapshot(), baby.join()));
        // The advancement and recipe toasts for the first bred animal have left by now.
        if (step == 160) {
            runner.capture(client, "rules-modded-baby.png");
            if (SCREENS_ONLY) {
                finished = true;
                Files.writeString(client.gameDirectory.toPath().resolve("demo-result.txt"),
                        "PASS: screens only for " + SPECIES + "; nothing checked\n");
                client.stop();
                return;
            }
            checkBaby();
            for (int a = 0; a < scene.variants().size(); a++)
                for (int b = a; b < scene.variants().size(); b++) pairs.add(new String[]{scene.variants().get(a), scene.variants().get(b)});
        }
        if (step >= 160) breedEveryPair(client, server);
    }

    private void breedEveryPair(Minecraft client, MinecraftServer server) throws Exception {
        if (batch != null) {
            if (!batch.isDone()) return;
            compare(pairs.get(report.size()), batch.join());
        }
        if (report.size() < pairs.size()) {
            String[] next = pairs.get(report.size());
            batch = onServer(server, () -> breed(server.overworld(), next[0], next[1]));
            return;
        }
        finished = true;
        Files.write(client.gameDirectory.toPath().resolve("rules-modded-odds.txt"), report);
        long wrong = report.stream().filter(line -> line.startsWith("WRONG")).count();
        String result = String.format("%s; %d variants; the planner has odds for %d of %d pairs, %d from a breeding rule; %d babies per pair",
                SPECIES, scene.variants().size(), planned, pairs.size(), ruled, BABIES);
        if (wrong > 0) throw new AssertionError(result + "; " + wrong + " pairs don't fit the odds, see rules-modded-odds.txt");
        if (planned != (WITHOUT_RULE ? 0 : pairs.size())) throw new AssertionError(result + "; "
                + (WITHOUT_RULE ? "-PwithoutRule expects none" : "use -PwithoutRule if the planner should have no odds"));
        if (ruled != (WITHOUT_RULE || BUILT_IN ? 0 : pairs.size())) throw new AssertionError(result + "; "
                + (BUILT_IN ? "-PbuiltInOdds expects no breeding rule for the species" : "use -PbuiltInOdds if no rule is installed"));
        Files.writeString(client.gameDirectory.toPath().resolve("demo-result.txt"), "PASS: rules for " + result + "\n");
        client.stop();
    }

    private static Scene stage(MinecraftServer server, UUID playerId) throws Exception {
        for (String command : new String[]{"gamemode creative @a", "time set day", "weather clear",
                "kill @e[type=!minecraft:player]", "fill -12 100 -6 12 100 12 grass_block", "fill -12 101 -6 12 106 12 air",
                "fill -4 101 1 4 101 1 oak_fence", "fill -4 101 7 4 101 7 oak_fence",
                "fill -4 101 1 -4 101 7 oak_fence", "fill 4 101 1 4 101 7 oak_fence", "tp @a 0 101 -2 0 10"})
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
        FamilyTreeState.get(server).removeMatching(pet -> true);
        ServerLevel world = server.overworld();
        List<String> variants = variants(world);
        if (variants.size() < 2 && !SCREENS_ONLY) throw new AssertionError("Family Tree reads fewer than two variants of " + SPECIES);
        List<String> pair = PAIR.isEmpty() ? variants : List.of(PAIR.split(","));
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        return new Scene(parent(world, player, pair.get(0), 2), parent(world, player, pair.get(1), -2), variants);
    }

    private static Animal parent(ServerLevel world, ServerPlayer player, String variant, double x) throws Exception {
        Animal animal = AnimalCapture.animal(world, SPECIES, x, 4, variant);
        if (!variant.equals(EntityVariants.read(animal)) && !ModSweepCapture.apply(world, animal, variant) && !SCREENS_ONLY)
            throw new AssertionError(SPECIES + " has no variant " + variant);
        // A name tag doesn't record a wild animal of a tameable species, so the player owns these as they would a pet.
        if (animal instanceof TamableAnimal tameable) tameable.tame(player);
        var label = VariantText.label(SPECIES, variant);
        AnimalCapture.nameTag(player, animal, label == null ? VariantRules.humanize(variant) : label.getString());
        return animal;
    }

    /** Every registry ID that this species accepts as a variant, or every number from 0 for a mod that numbers them. */
    private static List<String> variants(ServerLevel world) throws Exception {
        Animal probe = AnimalCapture.create(world, SPECIES);
        TreeSet<String> accepted = new TreeSet<>();
        world.registryAccess().registries().forEach(registry -> registry.value().keySet().forEach(id -> {
            if (EntityVariants.apply(probe, id.toString(), world.registryAccess())) accepted.add(id.toString());
        }));
        List<String> numbered = new ArrayList<>();
        for (int number = 0; number < 32 && ModSweepCapture.apply(world, probe, Integer.toString(number)); number++)
            numbered.add(Integer.toString(number));
        if (accepted.isEmpty() && numbered.size() < 32) return numbered;
        return List.copyOf(accepted);
    }

    private Void feed(MinecraftServer server, UUID playerId) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "item replace entity @a weapon.mainhand with " + FOOD + " 64");
        for (Animal parent : List.of(scene.first(), scene.second())) {
            parent.mobInteract(player, InteractionHand.MAIN_HAND);
            if (!parent.isInLove()) throw new AssertionError(FOOD + " did not start breeding");
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return null;
    }

    private void checkBaby() throws Exception {
        AnimalRecord first = record(scene.first().getUUID()), second = record(scene.second().getUUID()), born = record(baby.join());
        VariantOdds.Result odds = odds(first.variantId(), second.variantId());
        if (odds != null && odds.groups().get(0).unpredictable() == 0
                && odds.groups().get(0).chances().stream().noneMatch(chance -> chance.variant().equals(born.variantId())))
            throw new AssertionError("The planner left out the baby's variant " + born.variantId());
    }

    private static Map<String, Integer> breed(ServerLevel world, String a, String b) throws Exception {
        Animal first = AnimalCapture.create(world, SPECIES), second = AnimalCapture.create(world, SPECIES);
        ModSweepCapture.apply(world, first, a);
        ModSweepCapture.apply(world, second, b);
        Map<String, Integer> born = new TreeMap<>();
        for (int i = 0; i < BABIES; i++) {
            Animal mother = i % 2 == 0 ? first : second, father = i % 2 == 0 ? second : first;
            born.merge(String.valueOf(EntityVariants.read(mother.getBreedOffspring(world, father))), 1, Integer::sum);
        }
        return born;
    }

    private void compare(String[] pair, Map<String, Integer> born) {
        VariantOdds.Result odds = odds(pair[0], pair[1]);
        if (odds == null) {
            report.add("NO ODDS " + pair[0] + " + " + pair[1] + ": born " + born);
            return;
        }
        planned++;
        if (odds.note() == VariantOdds.Note.RULE) ruled++;
        VariantOdds.Group group = odds.groups().get(0);
        Map<String, Double> shares = new TreeMap<>();
        boolean fits = true;
        int unnamed = BABIES;
        for (VariantOdds.Chance chance : group.chances()) {
            int count = born.getOrDefault(chance.variant(), 0);
            shares.put(chance.variant(), chance.probability());
            fits &= likely(count, chance.probability());
            unnamed -= count;
        }
        fits &= likely(unnamed, group.unpredictable());
        report.add((fits ? "OK " : "WRONG ") + pair[0] + " + " + pair[1] + ": planned " + shares + ", born " + born);
    }

    /** A breeding rule's odds, or the mod's built-in odds for the species. Null when the planner shows none. */
    private static VariantOdds.Result odds(String a, String b) {
        VariantOdds.Result ruled = BreedingRules.client().variants(SPECIES, a, b);
        if (ruled != null) return ruled;
        VariantOdds.Result builtIn = VariantOdds.forPair(SPECIES, SPECIES, a, b);
        return builtIn.groups().isEmpty() ? null : builtIn;
    }

    /** Within five standard deviations, which correct odds miss about once in two million checks. */
    private static boolean likely(int count, double chance) {
        return Math.abs(count - BABIES * chance) <= 5 * Math.sqrt(BABIES * chance * (1 - chance)) + 1e-6;
    }

    private static <T> CompletableFuture<T> onServer(MinecraftServer server, Step<T> step) {
        return server.submit(() -> {
            try { return step.run(); }
            catch (Exception failure) { throw new IllegalStateException(failure); }
        });
    }

    private void openBrowser(Minecraft client, DemoClient runner) throws Exception {
        browser = new FamilyTreeBrowserScreen();
        runner.show(client, browser);
        FamilyTreeClient.requestSnapshot(false);
    }

    private FamilyTreeSnapshotPayload snapshot() throws Exception {
        var field = FamilyTreeBrowserScreen.class.getDeclaredField("snapshot");
        field.setAccessible(true);
        var snapshot = (FamilyTreeSnapshotPayload) field.get(browser);
        if (snapshot == null) throw new AssertionError("No snapshot reached the browser");
        return snapshot;
    }

    private AnimalRecord record(UUID id) throws Exception {
        return snapshot().records().stream().filter(pet -> pet.id().equals(id)).findFirst()
                .orElseThrow(() -> new AssertionError("An animal is missing from the snapshot"));
    }
}

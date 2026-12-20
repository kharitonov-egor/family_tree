package com.egakh.familytree.demo;

import com.egakh.familytree.breeding.BreedingRules;
import com.egakh.familytree.breeding.VariantOdds;
import com.egakh.familytree.client.FamilyTreeClient;
import com.egakh.familytree.client.screen.FamilyTreeBrowserScreen;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.FamilyTreeState;
import com.egakh.familytree.util.EntityVariants;
import com.egakh.familytree.util.VariantRules;
import com.egakh.familytree.util.VariantText;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Walks every animal of one mod. Each species gets a pen with two adults. The player feeds them the species' own
 * food and the mod's AI breeds them. The report says which babies Family Tree recorded, which variants it reads and
 * how it labels them, and whether the planner's odds fit 2,000 babies from the mod's own breeding code.
 */
public final class ModSweepCapture {
    static final String MOD = System.getProperty("familytree.demo.sweep", "");
    private static final int CELL = 8, FIRST_Z = 8, BABIES = 2000, SAMPLE = 400, MAX_VARIANTS = 8, WAIT = 400, SUMMONED = 24;
    private static final Comparator<String> NUMBERS_FIRST = Comparator.<String, Integer>comparing(text -> {
        Integer number = VariantRules.number(text);
        return number == null ? Integer.MAX_VALUE : number;
    }).thenComparing(Comparator.naturalOrder());

    private static final class Pen {
        final String species;
        Animal first, second;
        List<String> variants = List.of();
        String variantA, variantB, fed = "", bred = "no baby";
        UUID baby;
        boolean parentsRecorded;
        final Map<String, Map<String, Integer>> born = new LinkedHashMap<>();
        final List<String> notes = new ArrayList<>();

        Pen(String species) {
            this.species = species;
        }
    }

    private interface Step<T> { T run() throws Exception; }

    private final List<Pen> pens = new ArrayList<>();
    private final List<String> others = new ArrayList<>();
    private int tick, fedTick, sampling = -1, doneTick;
    private CompletableFuture<?> pending = CompletableFuture.completedFuture(null);
    private FamilyTreeBrowserScreen browser;

    public void tick(Minecraft client, DemoClient runner) throws Exception {
        if (doneTick < 0 || !pending.isDone()) return;
        pending.join();
        tick++;
        MinecraftServer server = client.getSingleplayerServer();
        UUID playerId = client.player.getUUID();
        if (tick == 1) pending = onServer(server, () -> build(server));
        // Animals a previous run left in these chunks have loaded by now, so the kill command reaches them.
        if (tick == 40) pending = onServer(server, () -> stage(server));
        if (tick == 70) {
            runner.capture(client, "sweep-world.png");
            pending = onServer(server, () -> feed(server, playerId));
            fedTick = tick;
        }
        if (fedTick == 0 || doneTick > 0) {
            if (doneTick > 0) finish(client, runner);
            return;
        }
        int waited = tick - fedTick;
        if (waited > 0 && waited < WAIT && waited % 20 == 0) pending = onServer(server, () -> {
            for (Pen pen : pens) if (pen.baby == null) born(server, pen, "the mod's AI bred them");
            return null;
        });
        if (waited == WAIT - 100) runner.capture(client, "sweep-babies.png");
        if (waited == WAIT) pending = onServer(server, () -> {
            for (Pen pen : pens) if (pen.baby == null) born(server, pen, "the mod's AI bred them");
            for (Pen pen : pens) if (pen.first != null) pen.parentsRecorded = FamilyTreeState.get(server).get(pen.first.getUUID()) != null
                    && FamilyTreeState.get(server).get(pen.second.getUUID()) != null;
            return null;
        });
        if (waited == WAIT + 1) pending = onServer(server, () -> breedDirectly(server, playerId));
        if (waited > WAIT + 1) {
            sampling++;
            if (sampling < pens.size()) {
                Pen pen = pens.get(sampling);
                pending = onServer(server, () -> sample(server.overworld(), pen));
            } else doneTick = tick;
        }
    }

    private void finish(Minecraft client, DemoClient runner) throws Exception {
        int step = tick - doneTick;
        if (step == 1) {
            browser = new FamilyTreeBrowserScreen();
            runner.show(client, browser);
            FamilyTreeClient.requestSnapshot(false);
        }
        if (step != 40) return;
        runner.capture(client, "sweep-browser.png");
        List<String> report = new ArrayList<>();
        int withVariants = 0, recorded = 0, byAi = 0, wrong = 0, planned = 0;
        for (Pen pen : pens) {
            if (!pen.variants.isEmpty()) withVariants++;
            if (pen.baby != null) recorded++;
            if (pen.bred.startsWith("the mod's AI")) byAi++;
            report.add(pen.species);
            report.add("  variants: " + (pen.variants.isEmpty() ? "none read" : pen.variants.size() + " " + labels(pen)));
            report.add("  food: " + pen.fed);
            report.add("  breeding: " + pen.bred + (pen.parentsRecorded ? "; both parents recorded" : "; parents not recorded"));
            for (String note : pen.notes) report.add("  note: " + note);
            for (Map.Entry<String, Map<String, Integer>> pair : pen.born.entrySet()) {
                String[] parents = pair.getKey().split(" \\+ ");
                String line = compare(pen.species, parents[0], parents[1], pair.getValue());
                if (line.startsWith("WRONG")) wrong++;
                if (!line.startsWith("NO ODDS")) planned++;
                report.add("  " + line);
            }
        }
        report.add("");
        report.add("Not animals, so the game's breeding never reaches them: " + (others.isEmpty() ? "none" : String.join(", ", others)));
        Files.write(client.gameDirectory.toPath().resolve("sweep-" + MOD + ".txt"), report);
        doneTick = -1;
        String result = String.format("%s; %d animal species; %d with variants; %d babies recorded, %d of them bred by the mod's AI;"
                + " planner odds fit %d sampled pairs", MOD, pens.size(), withVariants, recorded, byAi, planned);
        if (wrong > 0) throw new AssertionError(result + "; " + wrong + " pairs don't fit the odds, see sweep-" + MOD + ".txt");
        if (pens.isEmpty()) throw new AssertionError("No animals found in the " + MOD + " namespace");
        Files.writeString(client.gameDirectory.toPath().resolve("demo-result.txt"), "PASS: sweep of " + result + "\n");
        client.stop();
    }

    private Void build(MinecraftServer server) {
        ServerLevel world = server.overworld();
        run(server, "gamemode creative @a", "time set day", "weather clear", "gamerule doMobSpawning false", "gamerule spawn_mobs false");
        TreeSet<String> ids = new TreeSet<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            String id = String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(type));
            if (id.startsWith(MOD + ":")) ids.add(id);
        }
        for (String id : ids) {
            try {
                if (AnimalCapture.create(world, id) != null) pens.add(new Pen(id));
                else others.add(id);
            } catch (Exception | AssertionError notAnAnimal) {
                others.add(id);
            }
        }
        int columns = Math.max(1, (int) Math.ceil(Math.sqrt(pens.size()))), rows = Math.max(1, (pens.size() + columns - 1) / columns);
        int west = -columns * CELL / 2, east = west + columns * CELL, south = FIRST_Z + rows * CELL;
        run(server, String.format("forceload add %d %d %d %d", west, FIRST_Z - 16, east, south));
        for (int row = 0; row < rows; row++) {
            int z = FIRST_Z + row * CELL;
            run(server, String.format("fill %d 100 %d %d 100 %d grass_block", west, z, east, z + CELL),
                    String.format("fill %d 101 %d %d 107 %d air", west, z, east, z + CELL),
                    String.format("fill %d 107 %d %d 107 %d glass", west, z, east, z + CELL));
        }
        for (int column = 0; column <= columns; column++)
            run(server, String.format("fill %d 101 %d %d 106 %d glass", west + column * CELL, FIRST_Z, west + column * CELL, south));
        for (int row = 0; row <= rows; row++)
            run(server, String.format("fill %d 101 %d %d 106 %d glass", west, FIRST_Z + row * CELL, east, FIRST_Z + row * CELL));
        run(server, String.format("fill -1 %d %d 1 %d %d glass", 112, FIRST_Z - 14, 112, FIRST_Z - 12),
                String.format("tp @a 0 113 %d 0 35", FIRST_Z - 13));
        return null;
    }

    private Void stage(MinecraftServer server) {
        ServerLevel world = server.overworld();
        run(server, "kill @e[type=!minecraft:player]");
        FamilyTreeState.get(server).removeMatching(pet -> true);
        int columns = Math.max(1, (int) Math.ceil(Math.sqrt(pens.size())));
        int west = -columns * CELL / 2;
        List<String> registryIds = new ArrayList<>();
        world.registryAccess().registries().forEach(registry -> registry.value().keySet().forEach(id -> registryIds.add(id.toString())));
        for (int i = 0; i < pens.size(); i++) {
            Pen pen = pens.get(i);
            double x = west + (i % columns) * CELL + CELL / 2.0, z = FIRST_Z + (i / columns) * CELL + CELL / 2.0;
            try {
                pen.variants = variants(server, world, pen, registryIds, x, z);
                pen.first = AnimalCapture.create(world, pen.species);
                pen.second = AnimalCapture.create(world, pen.species);
                pen.variantA = place(world, pen, pen.first, x - 1, z, 0);
                pen.variantB = place(world, pen, pen.second, x + 1, z, 1);
            } catch (Exception | LinkageError failure) {
                pen.notes.add("could not be staged: " + failure);
                pen.first = pen.second = null;
            }
        }
        run(server, "effect give @e[type=!minecraft:player] minecraft:resistance infinite 255 true",
                "effect give @e[type=!minecraft:player] minecraft:water_breathing infinite 0 true");
        return null;
    }

    private static String place(ServerLevel world, Pen pen, Animal animal, double x, double z, int variant) {
        animal.setPos(x, 101, z);
        animal.setPersistenceRequired();
        animal.setAge(0);
        if (!pen.variants.isEmpty()) apply(world, animal, pen.variants.get(variant % pen.variants.size()));
        if (!world.addFreshEntity(animal)) pen.notes.add("the game refused to add the animal");
        return EntityVariants.read(animal);
    }

    /** Variants a summoned animal spawns with, plus every registry ID and small number the species accepts. */
    private static List<String> variants(MinecraftServer server, ServerLevel world, Pen pen, List<String> registryIds, double x, double z) throws Exception {
        TreeSet<String> found = new TreeSet<>(NUMBERS_FIRST);
        Animal probe = AnimalCapture.create(world, pen.species);
        AABB box = new AABB(x - 3, 100, z - 3, x + 3, 106, z + 3);
        for (int i = 0; i < SUMMONED; i++) run(server, String.format("summon %s %.1f 101 %.1f", pen.species, x, z));
        for (Entity entity : world.getEntitiesOfClass(Entity.class, box)) {
            if (entity instanceof ServerPlayer) continue;
            String variant = entity.getType() == probe.getType() ? EntityVariants.read(entity) : null;
            if (variant != null) found.add(variant);
            entity.discard();
        }
        List<String> accepted = new ArrayList<>(), numbered = new ArrayList<>();
        for (String id : registryIds) if (EntityVariants.apply(probe, id, world.registryAccess())) accepted.add(id);
        for (int i = 0; i < 32; i++) if (EntityVariants.apply(probe, Integer.toString(i), world.registryAccess())) numbered.add(Integer.toString(i));
        if (accepted.size() <= 64) found.addAll(accepted);
        else pen.notes.add("takes any text as a variant, so only spawned variants are listed");
        if (numbered.size() < 32) found.addAll(numbered);
        else if (!numbered.isEmpty()) pen.notes.add("takes any number as a variant, so only spawned variants are listed");
        return List.copyOf(found);
    }

    private Void feed(MinecraftServer server, UUID playerId) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        List<Item> items = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) items.add(item);
        items.sort(Comparator.comparing(item -> {
            String id = String.valueOf(BuiltInRegistries.ITEM.getKey(item));
            return (id.startsWith("minecraft:") ? "0" : "1") + id;
        }));
        for (Pen pen : pens) {
            if (pen.first == null) continue;
            try {
                Item food = null;
                for (Item item : items) if (pen.first.isFood(new ItemStack(item))) { food = item; break; }
                if (food == null) pen.fed = "no item counts as food";
                else {
                    String id = String.valueOf(BuiltInRegistries.ITEM.getKey(food));
                    for (Animal parent : List.of(pen.first, pen.second))
                        for (int tries = 0; tries < 3 && !parent.isInLove(); tries++) {
                            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(food, 64));
                            parent.mobInteract(player, InteractionHand.MAIN_HAND);
                        }
                    pen.fed = pen.first.isInLove() && pen.second.isInLove() ? id + " started breeding" : id + " did not start breeding";
                }
            } catch (RuntimeException | LinkageError failure) {
                pen.fed = "feeding failed: " + failure;
            }
            for (Animal parent : List.of(pen.first, pen.second)) if (!parent.isInLove()) parent.setInLove(player);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return null;
    }

    private Void breedDirectly(MinecraftServer server, UUID playerId) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        for (Pen pen : pens) {
            if (pen.first == null || pen.baby != null) continue;
            String waited = pen.first.isInLove() || pen.second.isInLove() ? "the pair never bred in " + WAIT + " ticks"
                    : "the pair's love ended without a baby, as with an egg, a pregnancy, or the mod's own breeding goal";
            FamilyTreeState state = FamilyTreeState.get(server);
            if (state.get(pen.first.getUUID()) != null && state.get(pen.second.getUUID()) != null)
                waited += ", and Family Tree had recorded both parents by then";
            try {
                pen.first.setInLove(player);
                pen.second.setInLove(player);
                pen.first.spawnChildFromBreeding(server.overworld(), pen.second);
                born(server, pen, waited + "; calling the game's breeding method");
                if (pen.baby == null) pen.bred = waited + "; calling the game's breeding method recorded no baby";
                else pen.parentsRecorded = FamilyTreeState.get(server).get(pen.first.getUUID()) != null
                        && FamilyTreeState.get(server).get(pen.second.getUUID()) != null;
            } catch (RuntimeException | LinkageError failure) {
                pen.bred = waited + "; the game's breeding method failed: " + failure;
            }
        }
        return null;
    }

    private static void born(MinecraftServer server, Pen pen, String how) {
        if (pen.first == null) return;
        pen.baby = AnimalCapture.childOf(server, pen.first, pen.second);
        if (pen.baby == null) return;
        AnimalRecord baby = FamilyTreeState.get(server).get(pen.baby);
        pen.bred = how + " and Family Tree recorded the baby"
                + (pen.variantA == null && pen.variantB == null && baby.variantId() == null ? ""
                : ": " + baby.variantId() + " from " + pen.variantA + " and " + pen.variantB
                + (baby.variantOrigin() == null ? "" : " (" + baby.variantOrigin() + ")"));
    }

    private static Void sample(ServerLevel world, Pen pen) {
        if (pen.first == null || pen.variants.size() < 2) return null;
        List<String> variants = pen.variants.subList(0, Math.min(MAX_VARIANTS, pen.variants.size()));
        try {
            Animal first = AnimalCapture.create(world, pen.species), second = AnimalCapture.create(world, pen.species);
            boolean hasOdds = !VariantOdds.forPair(pen.species, pen.species, variants.get(0), variants.get(1)).groups().isEmpty()
                    || BreedingRules.client().variants(pen.species, variants.get(0), variants.get(1)) != null;
            int babies = hasOdds ? BABIES : SAMPLE, pairs = 0;
            for (int a = 0; a < variants.size(); a++)
                for (int b = a; b < variants.size(); b++) {
                    if (!hasOdds && pairs++ >= 3) continue;
                    if (!apply(world, first, variants.get(a)) || !apply(world, second, variants.get(b))) {
                        pen.notes.add("variants can't be set on a new animal, so no babies were sampled");
                        return null;
                    }
                    Map<String, Integer> born = new TreeMap<>(NUMBERS_FIRST);
                    for (int i = 0; i < babies; i++) {
                        Animal mother = i % 2 == 0 ? first : second, father = i % 2 == 0 ? second : first;
                        Entity baby = mother.getBreedOffspring(world, father);
                        born.merge(baby == null ? "no baby" : String.valueOf(EntityVariants.read(baby)), 1, Integer::sum);
                    }
                    pen.born.put(variants.get(a) + " + " + variants.get(b), born);
                }
        } catch (Exception | LinkageError failure) {
            pen.notes.add("sampling babies failed: " + failure);
        }
        return null;
    }

    /** Falls back to the saved {@code Variant} tag on game versions that still load entities from a CompoundTag. */
    static boolean apply(ServerLevel world, Animal animal, String variant) {
        if (EntityVariants.apply(animal, variant, world.registryAccess())) return true;
        try {
            CompoundTag tag = new CompoundTag();
            Entity.class.getMethod("saveWithoutId", CompoundTag.class).invoke(animal, tag);
            Integer number = VariantRules.number(variant);
            if (number != null) tag.putInt("Variant", number);
            else tag.putString("Variant", variant);
            Entity.class.getMethod("load", CompoundTag.class).invoke(animal, tag);
        } catch (ReflectiveOperationException | RuntimeException newerGame) {
            return false;
        }
        return variant.equals(EntityVariants.read(animal));
    }

    private static String compare(String species, String a, String b, Map<String, Integer> born) {
        int babies = born.values().stream().mapToInt(Integer::intValue).sum();
        VariantOdds.Result odds = BreedingRules.client().variants(species, a, b);
        String source = "a breeding rule";
        if (odds == null) {
            odds = VariantOdds.forPair(species, species, a, b);
            source = "built-in odds";
        }
        if (odds.groups().isEmpty()) return "NO ODDS " + a + " + " + b + ": born " + born;
        VariantOdds.Group group = odds.groups().get(0);
        Map<String, Double> shares = new TreeMap<>(NUMBERS_FIRST);
        boolean fits = true;
        int unnamed = babies;
        for (VariantOdds.Chance chance : group.chances()) {
            int count = born.getOrDefault(chance.variant(), 0);
            shares.put(chance.variant(), chance.probability());
            fits &= likely(babies, count, chance.probability());
            unnamed -= count;
        }
        fits &= likely(babies, unnamed, group.unpredictable());
        return (fits ? "OK " : "WRONG ") + a + " + " + b + ": " + source + " " + shares + ", born " + born;
    }

    /** Within five standard deviations, which correct odds miss about once in two million checks. */
    private static boolean likely(int babies, int count, double chance) {
        return Math.abs(count - babies * chance) <= 5 * Math.sqrt(babies * chance * (1 - chance)) + 1e-6;
    }

    private static String labels(Pen pen) {
        List<String> labels = new ArrayList<>();
        for (String variant : pen.variants) {
            var label = VariantText.label(pen.species, variant);
            labels.add(variant + (label == null ? " (no label)" : " \"" + label.getString() + "\""));
        }
        return labels.toString();
    }

    private static void run(MinecraftServer server, String... commands) {
        for (String command : commands) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static <T> CompletableFuture<T> onServer(MinecraftServer server, Step<T> step) {
        return server.submit(() -> {
            try { return step.run(); }
            catch (Exception failure) { throw new IllegalStateException(failure); }
        });
    }
}

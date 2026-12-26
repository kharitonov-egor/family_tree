package com.egakh.familytree.smoke;

import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.FamilyTreeState;
import com.egakh.familytree.data.HorseStats;
import com.egakh.familytree.event.PetLifecycleListeners;
import com.egakh.familytree.frame.FrameData;
import com.egakh.familytree.frame.FrameGrid;
import com.egakh.familytree.frame.FrameUploads;
import com.egakh.familytree.frame.FramedTreeItems;
import com.egakh.familytree.frame.FramedTrees;
import com.egakh.familytree.naming.PetRenaming;
import com.egakh.familytree.permissions.PetAccess;
import com.egakh.familytree.platform.FamilyTreePaths;
import com.egakh.familytree.settings.FamilyTreeServerSettings;
import com.egakh.familytree.util.EntityVariants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/** Runs only in the separate smoke-test mod. */
public final class SmokeChecks {
    private SmokeChecks() {}

    public static void run(MinecraftServer server) {
        run(server, ignored -> "");
    }

    /** {@code loaderChecks} runs after the shared checks and returns what it covered, for the result line. */
    public static void run(MinecraftServer server, Function<MinecraftServer, String> loaderChecks) {
        try {
            ServerLevel world = server.overworld();
            world.getChunk(0, 0);
            FamilyTreeState state = FamilyTreeState.get(server);
            int oldCount = state.all().size();
            if (Integer.getInteger("familytree.smoke.minimumHistory", 0) > oldCount)
                throw new AssertionError("Previous-release history did not load");
            Animal first = create(world, "WOLF"), second = create(world, "WOLF"), child = create(world, "WOLF");
            first.setPos(2, 64, 2);
            second.setPos(4, 64, 2);
            child.setPos(6, 64, 2);
            tame(first);
            tame(second);
            tame(child);
            world.addFreshEntity(first);
            world.addFreshEntity(second);
            world.addFreshEntity(child);
            require(state.contains(first.getUUID()) && state.contains(second.getUUID()) && state.contains(child.getUUID()),
                    "Entity-load discovery failed");
            UUID owner = UUID.randomUUID();
            state.update(first.getUUID(), pet -> pet.setOwner(owner, "Smoke owner"));
            state.update(second.getUUID(), pet -> pet.setOwner(owner, "Smoke owner"));
            first.finalizeSpawnChildFromBreeding(world, second, child);
            AnimalRecord baby = state.get(child.getUUID());
            require(first.getUUID().equals(baby.parentA()) && second.getUUID().equals(baby.parentB()), "Breeding mixin lost parents");
            require(owner.equals(baby.ownerId()), "Newborn did not inherit the recorded owner");
            require(!PetAccess.canManage(baby, UUID.randomUUID(), false), "Foreign player can edit pet");
            require(PetRenaming.rename(baby, owner, false, "Smoke puppy") == PetRenaming.Result.SUCCESS, "Rename failed");
            require(!baby.originalName().equals(baby.name()), "Tree rename changed original name");
            PetLifecycleListeners.onDeath(child, world.damageSources().fall());
            require(baby.deceased() && baby.deathCause() != null, "Death history missing");
            require(state.all().size() >= oldCount + 3, "Old history disappeared");
            String revivals = revivalChecks(world, state);
            horseChecks(world, state);
            String animals = animalChecks(server, world, state) + "; " + frameChecks(world);
            Files.writeString(Path.of("smoke-result.txt"), "PASS: old history=" + oldCount
                    + "; automatic discovery; breeding mixin; owner inheritance; permissions; rename; death record; " + revivals
                    + "; horse discovery, breeding, and owner inheritance; horse stats at birth and unload; llama strength"
                    + "; unclaimed camel and skeleton horse ignored; a horse tamed without tameWithName; " + animals + loaderChecks.apply(server) + "\n");
        } catch (Throwable failure) {
            failure.printStackTrace();
            try { Files.writeString(Path.of("smoke-result.txt"), "FAIL: " + failure); } catch (Exception ignored) {}
        } finally {
            server.halt(false);
        }
    }

    /** A pet that comes back with its own UUID is alive again. A dying animal, and a copy Minecraft rejects, are not. */
    private static String revivalChecks(ServerLevel world, FamilyTreeState state) throws Exception {
        Animal wolf = create(world, "WOLF"), returned = create(world, "WOLF");
        tame(wolf);
        wolf.setPos(8, 64, 2);
        world.addFreshEntity(wolf);
        returned.restoreFrom(wolf);
        wolf.setHealth(0);
        wolf.die(world.damageSources().fall());
        PetLifecycleListeners.ensureRecord(world, state, wolf);
        String results = "dying wolf " + status(state, wolf);
        require(!world.addFreshEntity(returned), "Minecraft accepted a second wolf with the same UUID");
        results += ", rejected copy " + status(state, wolf);
        wolf.remove(Entity.RemovalReason.KILLED);
        require(world.addFreshEntity(returned), "The returning wolf did not join the world");
        results += ", returned wolf " + status(state, returned);

        Animal wronglyDead = create(world, "WOLF"), stillDying = create(world, "WOLF");
        stillDying.setHealth(0);
        for (Animal loaded : List.of(wronglyDead, stillDying)) {
            state.put(new AnimalRecord(loaded.getUUID(), "minecraft:wolf", "Old save", false, null, null, 1, 1,
                    true, 5L, 5L, null, null, null, null, new AnimalRecord.DeathCause(null, "fall")));
            loaded.setPos(8, 64, 4);
            require(world.addFreshEntity(loaded), "A wolf from an old save did not join the world");
        }
        results += ", living wolf from an old save " + status(state, wronglyDead)
                + ", dying wolf after a restart " + status(state, stillDying);
        require(results.equals("dying wolf dead, rejected copy dead, returned wolf alive, living wolf from an old save alive"
                + ", dying wolf after a restart dead"), "Wrong life status: " + results);
        return results;
    }

    private static String status(FamilyTreeState state, Animal animal) {
        return state.get(animal.getUUID()).deceased() ? "dead" : "alive";
    }

    private static void horseChecks(ServerLevel world, FamilyTreeState state) throws Exception {
        UUID owner = UUID.randomUUID();
        Animal mare = create(world, "HORSE"), stallion = create(world, "HORSE");
        tame(mare, owner);
        tame(stallion, owner);
        mare.setPos(10, 64, 2);
        stallion.setPos(12, 64, 2);
        world.addFreshEntity(mare);
        world.addFreshEntity(stallion);
        AnimalRecord mareRecord = state.get(mare.getUUID());
        require(mareRecord != null && owner.equals(mareRecord.ownerId()), "Owned horse was not discovered");
        require(sameStats(mareRecord.horseStats(), mare), "Horse stats were not recorded on discovery");

        Animal foal = (Animal) mare.getBreedOffspring(world, stallion);
        foal.setPos(11, 64, 4);
        mare.finalizeSpawnChildFromBreeding(world, stallion, foal);
        world.addFreshEntity(foal);
        AnimalRecord foalRecord = state.get(foal.getUUID());
        require(foalRecord != null && mare.getUUID().equals(foalRecord.parentA())
                && stallion.getUUID().equals(foalRecord.parentB()), "Foal lost its parents");
        require(owner.equals(foalRecord.ownerId()), "Foal did not inherit the owner");
        require(sameStats(foalRecord.horseStats(), foal), "Foal stats were not recorded at birth");
        foal.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.3);
        PetLifecycleListeners.onUnload(foal, world);
        require(foalRecord.horseStats().speed() == 0.3, "Unloading the foal did not refresh its stats");

        Animal llama = create(world, "LLAMA");
        tame(llama, owner);
        llama.setPos(14, 64, 2);
        world.addFreshEntity(llama);
        Object strength = llama.getClass().getMethod("getStrength").invoke(llama);
        require(state.get(llama.getUUID()) != null && strength.equals(state.get(llama.getUUID()).horseStats().strength()),
                "Llama strength was not recorded");

        Animal camel = create(world, "CAMEL"), trapHorse = create(world, "SKELETON_HORSE");
        tame(trapHorse, null);
        camel.setPos(16, 64, 2);
        trapHorse.setPos(18, 64, 2);
        world.addFreshEntity(camel);
        world.addFreshEntity(trapHorse);
        require(!state.contains(camel.getUUID()), "A camel without a rider was recorded");
        require(!state.contains(trapHorse.getUUID()), "An unclaimed skeleton horse was recorded");

        Animal tamedLater = create(world, "HORSE"), notAdded = create(world, "HORSE");
        own(tamedLater, owner);
        own(notAdded, owner);
        tamedLater.setPos(20, 64, 2);
        world.addFreshEntity(tamedLater);
        require(!state.contains(tamedLater.getUUID()), "An owned horse that isn't tamed was recorded");
        setTamed(tamedLater);
        AnimalRecord tamedRecord = state.get(tamedLater.getUUID());
        require(tamedRecord != null && owner.equals(tamedRecord.ownerId()),
                "A horse tamed without tameWithName was not recorded in the same tick");
        setTamed(notAdded);
        require(!state.contains(notAdded.getUUID()), "A tamed horse that had not joined the world was recorded");
    }

    /** Animals other than pets: entry rules, ownership, variants, settings, the farm limit, and opt-in cleanup. */
    private static String animalChecks(MinecraftServer server, ServerLevel world, FamilyTreeState state) throws Exception {
        Path config = FamilyTreePaths.config().resolve("familytree-server.properties");
        String original = Files.exists(config) ? Files.readString(config) : null;
        try {
            UUID breeder = UUID.randomUUID();
            Animal wild = place(world, "COW", 30), mate = place(world, "COW", 32);
            require(!state.contains(wild.getUUID()), "A wild cow was recorded when it loaded");
            Animal wildCalf = child(wild, mate, world);
            wild.finalizeSpawnChildFromBreeding(world, mate, wildCalf);
            require(!state.contains(wildCalf.getUUID()) && !state.contains(wild.getUUID()),
                    "Breeding without a player recorded wild cows");

            Animal ewe = place(world, "SHEEP", 34), ram = place(world, "SHEEP", 36);
            require(EntityVariants.apply(ewe, "red", server.registryAccess())
                    && EntityVariants.apply(ram, "white", server.registryAccess()), "Sheep colors were not applied");
            Animal lamb = child(ewe, ram, world);
            PetLifecycleListeners.recordBirth(world, ewe, ram, lamb, breeder, "Breeder");
            world.addFreshEntity(lamb);
            AnimalRecord lambRecord = state.get(lamb.getUUID());
            require(lambRecord != null && ewe.getUUID().equals(lambRecord.parentA()) && ram.getUUID().equals(lambRecord.parentB()),
                    "A player's breeding did not record the lamb's parents");
            require(breeder.equals(lambRecord.ownerId()) && breeder.equals(state.get(ewe.getUUID()).ownerId()),
                    "The breeder does not own the sheep family");
            require("pink".equals(lambRecord.variantId()) && "red".equals(state.get(ewe.getUUID()).variantId()),
                    "Wool colors were not recorded: " + lambRecord.variantId());
            require(lambRecord.nameAutogenerated() && lambRecord.name().startsWith("Sheep "), "Farm name: " + lambRecord.name());

            Animal secondLamb = child(ewe, ram, world);
            ewe.finalizeSpawnChildFromBreeding(world, ram, secondLamb);
            require(state.contains(secondLamb.getUUID()) && breeder.equals(state.get(secondLamb.getUUID()).ownerId()),
                    "A recorded family stopped growing when bred without a player");

            Animal axolotl = place(world, "AXOLOTL", 40);
            require(EntityVariants.apply(axolotl, "blue", server.registryAccess()), "Axolotl color was not applied");
            require(PetLifecycleListeners.addAnimal(world, state, axolotl, breeder, "Breeder") == PetLifecycleListeners.AddResult.ADDED
                    && "blue".equals(state.get(axolotl.getUUID()).variantId()), "Adding an axolotl lost its color");

            Animal vixen = place(world, "FOX", 8), tod = place(world, "FOX", 9);
            require(PetLifecycleListeners.addAnimal(world, state, vixen, breeder, "Breeder") == PetLifecycleListeners.AddResult.ADDED,
                    "Adding a fox failed");
            runBreedGoal(vixen, tod);
            AnimalRecord kit = state.all().stream().filter(record -> vixen.getUUID().equals(record.parentA())
                    && tod.getUUID().equals(record.parentB())).findFirst().orElse(null);
            require(kit != null && kit.speciesId().equals("minecraft:fox") && breeder.equals(kit.ownerId()),
                    "Fox breeding through its own goal did not record the kit");

            Animal turtle = place(world, "TURTLE", 10), turtleMate = place(world, "TURTLE", 11);
            runBreedGoal(turtle, turtleMate);
            require(!state.contains(turtle.getUUID()) && !state.contains(turtleMate.getUUID()),
                    "Turtles bred without a player were recorded");

            // Stand-ins for a mod's animals: one whose species has no offspring, and one that lays an egg from its own goal.
            Animal doe = place(world, "GOAT", 12), buck = place(world, "GOAT", 13);
            fedBy(doe, breeder);
            doe.setInLove(null);
            buck.setInLove(null);
            tickUntilBred(new BreedGoal(doe, 1.0) {
                @Override
                protected void breed() {}
            }, buck);
            require(!state.contains(doe.getUUID()) && !state.contains(buck.getUUID()),
                    "A pair that bred neither a baby nor an egg was recorded");
            tickUntilBred(new BreedGoal(doe, 1.0) {
                @Override
                protected void breed() {
                    animal.resetLove();
                    partner.resetLove();
                }
            }, buck);
            require(state.contains(buck.getUUID()) && breeder.equals(state.get(doe.getUUID()).ownerId()),
                    "An egg laid from a mod's breed goal did not record the parents");

            StringBuilder variants = new StringBuilder();
            String[][] checks = {{"AXOLOTL", "blue"}, {"PANDA", "brown/brown"}, {"RABBIT", "salt"}, {"FOX", "snow"},
                    {"MOOSHROOM", "brown"}, {"FROG", "minecraft:cold"}, {"PARROT", "gray"}, {"SHEEP", "pink"},
                    {"LLAMA", "gray"}, {"COW", "minecraft:warm"}, {"PIG", "minecraft:cold"}, {"CHICKEN", "minecraft:warm"}};
            // Cows, pigs, and chickens have variants from Minecraft 1.21.5.
            boolean farmVariants = exists("net.minecraft.world.entity.animal.CowVariant")
                    || exists("net.minecraft.world.entity.animal.cow.CowVariant");
            for (String[] check : checks) {
                Animal animal = create(world, check[0]);
                if (!farmVariants && List.of("COW", "PIG", "CHICKEN").contains(check[0])) continue;
                require(EntityVariants.apply(animal, check[1], server.registryAccess()), check[0] + " variant was not applied");
                require(check[1].equals(EntityVariants.read(animal)), check[0] + " variant reads " + EntityVariants.read(animal));
                variants.append(variants.length() == 0 ? "" : ",").append(check[0].toLowerCase(java.util.Locale.ROOT));
            }

            Files.writeString(config, "trackFarmAnimals=false\n");
            FamilyTreeServerSettings.load();
            Animal sow = place(world, "PIG", 42), boar = place(world, "PIG", 44), piglet = child(sow, boar, world);
            PetLifecycleListeners.recordBirth(world, sow, boar, piglet, breeder, "Breeder");
            require(!state.contains(piglet.getUUID()) && !state.contains(sow.getUUID()), "A disabled category was recorded");

            long pets = state.all().stream().filter(record -> record.speciesId().equals("minecraft:wolf")).count();
            int limit = state.recountUnnamedFarmRecords() + 3;
            Files.writeString(config, "farmRecordLimit=" + limit + "\n");
            FamilyTreeServerSettings.load();
            Animal cow = place(world, "COW", 46), bull = place(world, "COW", 48);
            Animal calf = child(cow, bull, world), lateCalf = child(cow, bull, world);
            PetLifecycleListeners.recordBirth(world, cow, bull, calf, breeder, "Breeder");
            require(state.contains(calf.getUUID()), "A calf under the farm limit was not recorded");
            PetLifecycleListeners.recordBirth(world, cow, bull, lateCalf, breeder, "Breeder");
            require(!state.contains(lateCalf.getUUID()), "The farm limit did not stop a new unnamed calf");

            PetLifecycleListeners.onDeath(calf, world.damageSources().fall());
            Files.writeString(config, "farmRecordLimit=" + limit + "\nautoPruneFarmRecords=true\n");
            FamilyTreeServerSettings.load();
            Path backups = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("familytree-backups");
            long before = cleanupBackups(backups);
            PetLifecycleListeners.recordBirth(world, cow, bull, lateCalf, breeder, "Breeder");
            require(cleanupBackups(backups) == before + 1, "Cleanup did not write a backup first");
            require(!state.contains(calf.getUUID()) && state.contains(lateCalf.getUUID()),
                    "Cleanup did not make room by removing the deceased unnamed calf");
            require(state.contains(lamb.getUUID()) && state.contains(ewe.getUUID()), "Cleanup removed living animals");
            require(pets == state.all().stream().filter(record -> record.speciesId().equals("minecraft:wolf")).count(),
                    "Cleanup removed pets");
            return "farm animals: wild ignored, player breeding, lineage without a player, added axolotl, fox kit from its own breed goal, turtle breed goal, egg from a stand-in mod breed goal, variants ("
                    + variants + "), disabled category, farm limit, cleanup with backup";
        } finally {
            if (original == null) Files.deleteIfExists(config);
            else Files.writeString(config, original);
            FamilyTreeServerSettings.load();
        }
    }

    /**
     * Makes a framed tree from drawn tiles, hangs it on a wall, and takes it down. The map numbers go into a file,
     * so the next run on the same world checks that the maps survived the restart.
     */
    private static String frameChecks(ServerLevel world) throws Exception {
        Path saved = Path.of("frame-smoke.txt");
        String restart = "no earlier run to compare";
        if (Files.exists(saved)) {
            for (String entry : Files.readString(saved).trim().split(",")) {
                String[] mapAndColor = entry.split("=");
                require(framedColor(world, Integer.parseInt(mapAndColor[0])) == Integer.parseInt(mapAndColor[1]),
                        "Map " + mapAndColor[0] + " changed after a restart");
            }
            restart = "maps kept after a restart";
        }
        int columns = 3, rows = 2;
        byte[][] tiles = new byte[columns * rows][FrameGrid.TILE_BYTES];
        for (int index = 0; index < tiles.length; index++) Arrays.fill(tiles[index], (byte) (8 + 4 * index));
        ItemStack kit = FramedTreeItems.create(world, new FrameUploads.Picture(columns, rows, "Smoke family", tiles), "en_us");
        FrameData data = FramedTreeItems.read(kit);
        require(data != null && data.kit() && data.maps().length == 6 && data.title().equals("Smoke family"), "The framed tree item lost its data");
        StringBuilder numbers = new StringBuilder();
        for (int index = 0; index < 6; index++) {
            require(framedColor(world, data.maps()[index]) == 8 + 4 * index, "Tile " + index + " has the wrong colors");
            numbers.append(index == 0 ? "" : ",").append(data.maps()[index]).append('=').append(8 + 4 * index);
        }
        framedColor(world, data.preview());
        Direction face = Direction.SOUTH;
        for (int x = 5; x <= 9; x++) {
            for (int y = 79; y <= 82; y++) {
                world.setBlockAndUpdate(new BlockPos(x, y, 10), Blocks.STONE.defaultBlockState());
                world.setBlockAndUpdate(new BlockPos(x, y, 11), Blocks.AIR.defaultBlockState());
            }
        }
        BlockPos clicked = new BlockPos(7, 80, 11);
        AABB wall = new AABB(4, 78, 10, 11, 84, 13);
        require(FramedTrees.hang(world, clicked.above(3), face, data, "en_us", pos -> true).isEmpty()
                && world.getEntitiesOfClass(ItemFrame.class, wall).isEmpty(),
                "A framed tree hung past the top of its wall");
        require(FramedTrees.hang(world, clicked, face, data, "en_us", pos -> !pos.equals(clicked)).isEmpty(),
                "A framed tree hung where a block is protected");
        BlockPos neighbor = new BlockPos(7, 81, 11);
        require(FramedTrees.hang(world, new BlockPos(9, 82, 11), face, data, "en_us", pos -> !pos.equals(neighbor)).isEmpty(),
                "A framed tree moved onto a protected block");
        BlockPos torch = new BlockPos(7, 81, 11);
        world.setBlockAndUpdate(torch, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, face));
        require(FramedTrees.hang(world, new BlockPos(9, 82, 11), face, data, "en_us", pos -> true).isEmpty(),
                "A framed tree moved over a wall torch");
        world.setBlockAndUpdate(torch, Blocks.AIR.defaultBlockState());
        ArmorStand stand = new ArmorStand(world, 7.5, 81.0, 11.25);
        stand.setNoGravity(true);
        world.addFreshEntity(stand);
        require(FramedTrees.hang(world, new BlockPos(9, 82, 11), face, data, "en_us", pos -> true).isEmpty(),
                "A framed tree moved over an armor stand");
        stand.discard();
        ArmorStand edge = new ArmorStand(world, 6.85, 81.0, 11.25);
        edge.setNoGravity(true);
        world.addFreshEntity(edge);
        require(FramedTrees.hang(world, new BlockPos(9, 82, 11), face, data, "en_us", pos -> true).isEmpty(),
                "A framed tree moved over the edge of an armor stand that its maps would cover");
        edge.discard();
        List<ItemFrame> shifted = FramedTrees.hang(world, new BlockPos(9, 82, 11), face, data, "en_us", pos -> true);
        require(shifted.size() == 6 && shifted.get(0).getPos().equals(new BlockPos(7, 82, 11))
                && shifted.get(5).getPos().equals(new BlockPos(9, 81, 11)),
                "A framed tree aimed at the wall's top corner did not move down and left onto the wall");
        require(shifted.stream().allMatch(frame -> frame instanceof GlowItemFrame), "A framed tree hung in plain item frames");
        require(FramedTrees.hang(world, new BlockPos(8, 81, 11), face, data, "en_us", pos -> true).isEmpty()
                && world.getEntitiesOfClass(ItemFrame.class, wall).size() == 6, "A framed tree hung over another one");
        shifted.forEach(Entity::discard);
        List<ItemFrame> frames = FramedTrees.hang(world, clicked, face, data, "en_us", pos -> true);
        require(frames.size() == 6 && world.getEntitiesOfClass(ItemFrame.class, wall).size() == 6,
                "The framed tree did not hang six frames");
        for (int index = 0; index < 6; index++) {
            ItemFrame frame = frames.get(index);
            FrameData tile = FramedTreeItems.read(frame.getItem());
            require(tile != null && tile.index() == index && tile.map() == data.maps()[index], "Frame " + index + " holds the wrong map");
            require(frame.getPos().getX() == 6 + index % 3 && frame.getPos().getY() == 81 - index / 3,
                    "Frame " + index + " hangs at " + frame.getPos() + ", so the picture is out of order for a viewer");
            require(FramedTrees.holdsTile(frame), "A tile's frame can be turned");
            require(!frame.isSilent(), "Frame " + index + " stayed silent after hanging");
        }
        require(FramedTrees.takeDown(frames.get(4), null), "Taking down a tile was left to Minecraft");
        takenDown(world, wall, frames, data, 1, "A direct call");
        require(FramedTrees.takeDown(frames.get(2), null) && FramedTrees.takeDown(frames.get(4), null),
                "A frame its tree took down was left to Minecraft");
        takenDown(world, wall, frames, data, 0, "A second request for the drop");

        frames = FramedTrees.hang(world, clicked, face, data, "en_us", pos -> true);
        damage(world, frames.get(1));
        takenDown(world, wall, frames, data, 1, "A punch");

        frames = FramedTrees.hang(world, clicked, face, data, "en_us", pos -> true);
        BlockPos behind = frames.get(0).getPos().relative(face.getOpposite());
        world.setBlockAndUpdate(behind, Blocks.AIR.defaultBlockState());
        for (int tick = 0; tick < 110 && !frames.get(0).isRemoved(); tick++) frames.get(0).tick();
        world.setBlockAndUpdate(behind, Blocks.STONE.defaultBlockState());
        takenDown(world, wall, frames, data, 1, "A broken wall");

        frames = FramedTrees.hang(world, clicked, face, data, "en_us", pos -> true);
        frames.get(3).move(MoverType.PISTON, new Vec3(1, 0, 0));
        takenDown(world, wall, frames, data, 1, "A piston");

        frames = FramedTrees.hang(world, clicked, face, data, "en_us", pos -> true);
        world.explode((Entity) null, 7.5, 81.0, 12.5, 3.0F, Level.ExplosionInteraction.NONE);
        takenDown(world, wall, frames, data, 1, "An explosion");

        entityDrops(world, false);
        frames = FramedTrees.hang(world, clicked, face, data, "en_us", pos -> true);
        damage(world, frames.get(5));
        entityDrops(world, true);
        takenDown(world, wall, frames, data, 0, "A punch with entity drops off");

        frames = FramedTrees.hang(world, clicked, face, data, "en_us", pos -> true);
        damage(world, frames.get(0));
        takenDown(world, wall, frames, data, 1, "A punch with entity drops back on");
        Files.writeString(saved, numbers.toString());
        return "framed tree maps, hanging, and taking down by a punch, a broken wall, a piston, and an explosion; " + restart;
    }

    /** Every frame of the tree is gone, and the wall holds exactly {@code expected} items, each the whole tree. */
    private static void takenDown(ServerLevel world, AABB wall, List<ItemFrame> frames, FrameData data, int expected, String cause) {
        require(frames.size() == data.maps().length, cause + ": the tree did not hang first");
        long left = world.getEntitiesOfClass(ItemFrame.class, wall).stream().filter(frame -> !frame.isRemoved()).count();
        require(left == 0 && frames.stream().allMatch(Entity::isRemoved), cause + " left " + left + " frames on the wall");
        List<ItemEntity> drops = world.getEntitiesOfClass(ItemEntity.class, wall);
        require(drops.size() == expected, cause + " dropped " + drops.size() + " items instead of " + expected);
        for (ItemEntity drop : drops) {
            FrameData dropped = FramedTreeItems.read(drop.getItem());
            require(dropped != null && dropped.kit() && dropped.samePicture(data) && dropped.map() == data.preview(),
                    cause + " dropped something other than the whole tree");
            drop.discard();
        }
    }

    /** Minecraft's own damage, which an item frame with an item answers by dropping the item. */
    private static void damage(ServerLevel world, Entity target) throws Exception {
        var source = world.damageSources().generic();
        for (var method : Entity.class.getMethods()) {
            if (!method.getName().equals("hurtServer")) continue;
            method.invoke(target, world, source, 1.0F);
            return;
        }
        Entity.class.getMethod("hurt", net.minecraft.world.damagesource.DamageSource.class, float.class).invoke(target, source, 1.0F);
    }

    /** The game rule got a new name in 1.21.11, so this tries each spelling. The checks around it prove one worked. */
    private static void entityDrops(ServerLevel world, boolean drops) {
        MinecraftServer server = world.getServer();
        for (String rule : List.of("doEntityDrops", "entity_drops", "minecraft:entity_drops")) {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "gamerule " + rule + " " + drops);
        }
    }

    /** The first byte of a stored map, after checking that it is locked and one color throughout. */
    private static int framedColor(ServerLevel world, int map) throws Exception {
        Object data = null;
        for (var method : ServerLevel.class.getMethods()) {
            if (!method.getName().equals("getMapData") || method.getParameterCount() != 1) continue;
            Class<?> key = method.getParameterTypes()[0];
            data = method.invoke(world, key == String.class ? "map_" + map : key.getConstructor(int.class).newInstance(map));
        }
        require(data instanceof MapItemSavedData, "Map " + map + " is missing");
        var stored = (MapItemSavedData) data;
        require(stored.locked, "Map " + map + " is not locked, so the world could redraw it");
        return stored.colors[0];
    }

    private static boolean exists(String className) {
        try {
            Class.forName(className);
            return true;
        } catch (ClassNotFoundException missing) {
            return false;
        }
    }

    private static long cleanupBackups(Path directory) throws java.io.IOException {
        if (!Files.exists(directory)) return 0;
        try (var files = Files.list(directory)) {
            return files.filter(file -> file.getFileName().toString().startsWith("before-farm-cleanup-")).count();
        }
    }

    private static Animal place(ServerLevel world, String type, double x) throws Exception {
        Animal animal = create(world, type);
        animal.setPos(x, 64, 6);
        world.addFreshEntity(animal);
        return animal;
    }

    /** Ticks the animal's own breeding goal with {@code mate} until it breeds, as its AI does once both are in love. */
    private static void runBreedGoal(Animal animal, Animal mate) throws Exception {
        var selectorField = net.minecraft.world.entity.Mob.class.getDeclaredField("goalSelector");
        selectorField.setAccessible(true);
        var selector = (net.minecraft.world.entity.ai.goal.GoalSelector) selectorField.get(animal);
        tickUntilBred(selector.getAvailableGoals().stream().map(wrapped -> wrapped.getGoal())
                .filter(BreedGoal.class::isInstance).map(BreedGoal.class::cast).findFirst().orElseThrow(), mate);
    }

    /** Stops at the tick that calls {@code breed()}, where the running goal ends too. */
    private static void tickUntilBred(BreedGoal goal, Animal mate) throws Exception {
        var partner = BreedGoal.class.getDeclaredField("partner");
        partner.setAccessible(true);
        partner.set(goal, mate);
        var loveTime = BreedGoal.class.getDeclaredField("loveTime");
        loveTime.setAccessible(true);
        loveTime.setInt(goal, 0);
        var delay = net.minecraft.world.entity.ai.goal.Goal.class.getDeclaredMethod("adjustedTickDelay", int.class);
        delay.setAccessible(true);
        int breedsAt = (int) delay.invoke(goal, 60);
        do goal.tick();
        while (loveTime.getInt(goal) < breedsAt);
    }

    /** Records a feeding by a player who has since logged off, because the smoke server has no players. */
    private static void fedBy(Animal animal, UUID player) throws Exception {
        var feeders = PetLifecycleListeners.class.getDeclaredField("FEEDERS");
        feeders.setAccessible(true);
        var feeder = Class.forName(PetLifecycleListeners.class.getName() + "$Feeder").getDeclaredConstructor(UUID.class, String.class);
        feeder.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<Animal, Object> fed = (Map<Animal, Object>) feeders.get(null);
        fed.put(animal, feeder.newInstance(player, "Breeder"));
    }

    private static Animal child(Animal parent, Animal mate, ServerLevel world) {
        Animal child = (Animal) parent.getBreedOffspring(world, mate);
        child.setPos(parent.getX(), parent.getY(), parent.getZ() + 2);
        return child;
    }

    private static boolean sameStats(HorseStats stats, Animal horse) {
        return stats != null
                && stats.speed() == horse.getAttributeBaseValue(Attributes.MOVEMENT_SPEED)
                && stats.jumpStrength() == horse.getAttributeBaseValue(Attributes.JUMP_STRENGTH)
                && stats.maxHealth() == horse.getAttributeBaseValue(Attributes.MAX_HEALTH);
    }

    // Reflection keeps this development-only runner usable across the supported game APIs.
    private static void tame(Animal horse, UUID owner) throws Exception {
        setTamed(horse);
        if (owner != null) own(horse, owner);
    }

    private static void setTamed(Animal horse) throws Exception {
        horse.getClass().getMethod("setTamed", boolean.class).invoke(horse, true);
    }

    private static void own(Animal horse, UUID owner) throws Exception {
        try {
            horse.getClass().getMethod("setOwnerUUID", UUID.class).invoke(horse, owner);
        } catch (NoSuchMethodException newerVersion) {
            Class<?> type = horse.getClass();
            while (!type.getSimpleName().equals("AbstractHorse")) type = type.getSuperclass();
            var field = type.getDeclaredField("owner");
            field.setAccessible(true);
            Class<?> reference = Class.forName("net.minecraft.world.entity.EntityReference");
            try {
                field.set(horse, reference.getMethod("of", UUID.class).invoke(null, owner));
            } catch (NoSuchMethodException before1_21_9) {
                field.set(horse, reference.getConstructor(UUID.class).newInstance(owner));
            }
        }
    }

    private static Animal create(ServerLevel world, String name) throws Exception {
        Class<?> types;
        try { types = Class.forName("net.minecraft.world.entity.EntityTypes"); }
        catch (ClassNotFoundException olderVersion) { types = Class.forName("net.minecraft.world.entity.EntityType"); }
        Object type = types.getField(name).get(null);
        for (var method : type.getClass().getMethods()) {
            if (!method.getName().equals("create")) continue;
            if (method.getParameterCount() == 1 && method.getParameterTypes()[0].isInstance(world))
                return (Animal) method.invoke(type, world);
            if (method.getParameterCount() == 2 && method.getParameterTypes()[0].isInstance(world)
                    && method.getParameterTypes()[1].isEnum()) {
                Object reason = java.util.Arrays.stream(method.getParameterTypes()[1].getEnumConstants())
                        .filter(value -> value.toString().equals("LOAD")).findFirst().orElseThrow();
                return (Animal) method.invoke(type, world, reason);
            }
        }
        throw new IllegalStateException("No entity factory");
    }

    private static void tame(Animal animal) throws Exception {
        for (var method : TamableAnimal.class.getMethods()) {
            if (!method.getName().equals("setTame")) continue;
            if (method.getParameterCount() == 2) method.invoke(animal, true, false);
            else if (method.getParameterCount() == 1) method.invoke(animal, true);
            else continue;
            return;
        }
        throw new IllegalStateException("No tame setter");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}

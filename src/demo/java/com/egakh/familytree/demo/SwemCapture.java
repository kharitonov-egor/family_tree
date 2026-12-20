package com.egakh.familytree.demo;

import com.egakh.familytree.client.FamilyTreeClient;
import com.egakh.familytree.client.screen.FamilyTreeBrowserScreen;
import com.egakh.familytree.client.screen.FamilyTreeViewScreen;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.data.FamilyTreeState;
import com.egakh.familytree.network.payloads.FamilyTreeSnapshotPayload;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A disposable scene for Star Worm Equestrian, whose jar and libraries go in the run directory's mods folder.
 * SWEM breeds through its own goal and a pregnancy, so the runner summons a stallion and a mare in love with
 * the mod's saved data, shortens the pregnancy, and waits for the mod to deliver the foal. It tames a third
 * horse through SWEM's own method. The screens are captured before the checks, so a failed run still shows them.
 * SWEM has no Fabric build, so only the NeoForge and Forge runs take {@code -Pswem}.
 */
public final class SwemCapture {
    private static final String OLD_HORSE = "swem:swem_horse", HORSE = "swem:horse";
    private static final String COMPONENTS = "\"neoforge:attachments\".\"swcore:components\"";
    private int tick, bornTick;
    private String species;
    private volatile UUID sire, dam, wild, foal;
    private volatile String failure;
    private volatile boolean tamedAtOnce;
    private FamilyTreeBrowserScreen browser;
    private long exportsBefore;

    public void tick(Minecraft client, DemoClient runner) throws Exception {
        if (client.level == null || client.player == null) return;
        tick++;
        MinecraftServer server = client.getSingleplayerServer();
        if (tick == 1) {
            species = registered(HORSE) ? HORSE : registered(OLD_HORSE) ? OLD_HORSE : null;
            if (species == null) throw new AssertionError("Star Worm Equestrian is not in the mods folder");
            exportsBefore = runner.exportCount(client);
            String owner = intArray(client.player.getUUID()), name = client.player.getName().getString();
            server.execute(() -> {
                FamilyTreeState.get(server).removeMatching(pet -> true);
                run(server, "gamemode creative @a", "time set day", "weather clear", "kill @e[type=!minecraft:player]",
                        "fill -14 100 -6 14 100 14 grass_block", "fill -9 101 0 9 102 0 oak_fence",
                        "fill -9 101 9 9 102 9 oak_fence", "fill -9 101 1 -9 102 8 oak_fence",
                        "fill 9 101 1 9 102 8 oak_fence", "fill -1 101 -5 1 103 -5 oak_planks", "tp @a 0 104 -5 0 30",
                        summon(-3.5, 4.5, "Onyx", true, "swem:black", owner, name),
                        summon(-0.5, 4.5, "Hazel", false, "swem:chestnut", owner, name),
                        "summon " + species + " 5.5 101 5.5");
                sire = named(server, "Onyx");
                dam = named(server, "Hazel");
                wild = other(server);
                if (sire == null || dam == null || wild == null) failure = "A summon command failed";
            });
        }
        if (tick == 40) server.execute(() -> {
            try {
                Entity horse = server.overworld().getEntity(wild);
                ServerPlayer player = server.getPlayerList().getPlayer(client.player.getUUID());
                horse.getClass().getMethod("tameWithName", GameProfile.class).invoke(horse, player.getGameProfile());
                tamedAtOnce = FamilyTreeState.get(server).contains(wild);
            } catch (ReflectiveOperationException | RuntimeException broken) { failure = "SWEM's taming method failed: " + broken; }
        });
        if (tick > 200 && foal == null && tick % 40 == 0) server.execute(() -> {
            run(server, HORSE.equals(species)
                    ? "execute as @e[name=Hazel,nbt={\"neoforge:attachments\":{\"swcore:components\":{\"swcore:breeding/pregnant\":1b}}}]"
                            + " run data modify entity @s " + COMPONENTS + ".\"swcore:breeding/gestation\" set value 40"
                    : "execute as @e[name=Hazel,nbt={Behaviors:[{Id:\"swem:breeding\",Pregnant:1b}]}]"
                            + " run data modify entity @s Behaviors[{Id:\"swem:breeding\"}].GestationTimer set value 40");
            foal = other(server);
        });
        if (foal == null) {
            if (tick > 2400) throw new AssertionError("SWEM did not deliver a foal in two minutes");
            return;
        }
        if (bornTick == 0) bornTick = tick;
        int step = tick - bornTick;
        if (step == 60) runner.capture(client, "swem-world.png");
        if (step == 70) {
            browser = new FamilyTreeBrowserScreen();
            runner.show(client, browser);
            FamilyTreeClient.requestSnapshot(false);
        }
        if (step == 100) runner.capture(client, "swem-browser.png");
        if (step == 110 && find(snapshot(), foal) != null) runner.show(client, new FamilyTreeViewScreen(browser, snapshot(), foal));
        if (step == 150 && find(snapshot(), foal) != null) {
            runner.capture(client, "swem-tree.png");
            runner.press(DemoClient.tr("familytree.export.button"));
        }
        if (step == 210) {
            runner.capture(client, "swem-export-status.png");
            if (failure != null) throw new AssertionError(failure);
            if (!tamedAtOnce) throw new AssertionError("SWEM's own taming did not record the horse");
            FamilyTreeSnapshotPayload snapshot = snapshot();
            AnimalRecord baby = find(snapshot, foal);
            if (baby == null) throw new AssertionError("The foal is missing from the history");
            if (!List.of(sire, dam).containsAll(parents(baby)) || parents(baby).size() != 2)
                throw new AssertionError("The foal's parents are " + parents(baby) + ", not its sire and dam");
            if (!client.player.getUUID().equals(baby.ownerId())) throw new AssertionError("The breeder does not own the foal");
            if (baby.variantId() == null || !baby.variantId().startsWith("swem:foal_"))
                throw new AssertionError("The foal's coat is " + baby.variantId());
            for (AnimalRecord pet : snapshot.records())
                if (pet.horseStats() != null) throw new AssertionError(pet.name() + " has stats that SWEM manages itself");
            if (find(snapshot, wild) == null) throw new AssertionError("The tamed horse did not arrive over the network");
            if (runner.exportCount(client) <= exportsBefore) throw new AssertionError("The family export is missing");
            Files.writeString(client.gameDirectory.toPath().resolve("demo-result.txt"), "PASS: " + species
                    + "; SWEM taming records the horse; SWEM breeding; foal with sire, dam, owner, and foal coat "
                    + baby.variantId() + " over the network; no stats; tree; PNG export\n");
            client.stop();
        }
    }

    /** SWEM 7 keeps gender and owner in Star Worm Core's attachment. Older builds keep a list of behaviors. */
    private String summon(double x, double z, String name, boolean male, String coat, String owner, String ownerName) {
        String shared = "Tame:1b,CustomName:'\"" + name + "\"',";
        String data = HORSE.equals(species)
                ? shared + "InLove:6000,\"neoforge:attachments\":{\"swcore:components\":{\"swcore:gender/male\":" + (male ? "1b" : "0b")
                        + ",\"swcore:owner/id\":[" + owner + "],\"swcore:owner/name\":\"" + ownerName + "\"}}"
                : shared + "Owner:" + owner + ",Behaviors:[{Id:\"swem:breeding\",Female:" + (male ? "0b" : "1b")
                        + ",InLoveTimer:6000},{Id:\"swem:coat\",Coat:\"" + coat + "\"}]";
        return "summon " + species + " " + x + " 101 " + z + " {" + data + "}";
    }

    private static void run(MinecraftServer server, String... commands) {
        for (String command : commands) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private UUID named(MinecraftServer server, String name) {
        for (Entity entity : server.overworld().getAllEntities())
            if (alive(entity) && entity.hasCustomName() && name.equals(entity.getCustomName().getString()))
                return entity.getUUID();
        return null;
    }

    /** The first SWEM horse that is none of the ones found so far. */
    private UUID other(MinecraftServer server) {
        for (Entity entity : server.overworld().getAllEntities()) {
            UUID id = entity.getUUID();
            if (alive(entity) && !id.equals(sire) && !id.equals(dam) && !id.equals(wild)) return id;
        }
        return null;
    }

    /** Horses that an earlier run left behind are still dying when this run summons its own. */
    private boolean alive(Entity entity) {
        return entity.isAlive() && species.equals(id(entity.getType()));
    }

    private static List<UUID> parents(AnimalRecord pet) {
        List<UUID> parents = new ArrayList<>();
        if (pet.parentA() != null) parents.add(pet.parentA());
        if (pet.parentB() != null) parents.add(pet.parentB());
        return parents;
    }

    private static boolean registered(String id) {
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) if (id.equals(id(type))) return true;
        return false;
    }

    private static String id(EntityType<?> type) {
        return String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(type));
    }

    private static String intArray(UUID id) {
        int[] parts = UUIDUtil.uuidToIntArray(id);
        return "[I;" + parts[0] + "," + parts[1] + "," + parts[2] + "," + parts[3] + "]";
    }

    private FamilyTreeSnapshotPayload snapshot() throws Exception {
        var field = FamilyTreeBrowserScreen.class.getDeclaredField("snapshot");
        field.setAccessible(true);
        return (FamilyTreeSnapshotPayload) field.get(browser);
    }

    private static AnimalRecord find(FamilyTreeSnapshotPayload snapshot, UUID id) {
        if (snapshot == null) return null;
        return snapshot.records().stream().filter(pet -> pet.id().equals(id)).findFirst().orElse(null);
    }
}

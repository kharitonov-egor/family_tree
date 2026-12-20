package com.egakh.familytree.client;

import com.egakh.familytree.client.keybind.FamilyTreeKeybinds;
import com.egakh.familytree.client.platform.ClientTransport;
import com.egakh.familytree.client.screen.BestPairsScreen;
import com.egakh.familytree.client.screen.BreedingPlannerScreen;
import com.egakh.familytree.client.screen.FamilyTreeBrowserScreen;
import com.egakh.familytree.client.screen.FamilyTreeViewScreen;
import com.egakh.familytree.client.screen.RenamePetScreen;
import com.egakh.familytree.client.settings.FamilyTreeClientSettings;
import com.egakh.familytree.network.payloads.FamilyTreeSnapshotPayload;
import com.egakh.familytree.network.payloads.OpenFamilyTreeRequest;
import com.egakh.familytree.network.payloads.RenamePetResult;
import com.egakh.familytree.naming.PetRenaming;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import com.egakh.familytree.network.payloads.SnapshotPagePayload;
import com.egakh.familytree.network.payloads.DiscoverPetsRequest;
import com.egakh.familytree.network.payloads.WaypointResult;
import com.egakh.familytree.network.payloads.RelativesResult;
import com.egakh.familytree.network.payloads.BreedingRulesPayload;
import com.egakh.familytree.network.payloads.FrameResult;
import com.egakh.familytree.breeding.DataRules;
import com.egakh.familytree.client.relatives.WorldRelatives;
import com.egakh.familytree.client.integration.MapWaypoints;
import com.egakh.familytree.data.AnimalRecord;
import com.egakh.familytree.integration.PetInsight;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class FamilyTreeClient {
    private int welcomeTicks;
    private static final SnapshotAssembler ASSEMBLER = new SnapshotAssembler();
    private static int requestTicks;
    private static boolean pending;
    private static volatile Map<UUID, AnimalRecord> latestRecords = Map.of();
    private static Screen returnScreen;
    public void initialize() { FamilyTreeClientSettings.load(); }

    public static void receive(FamilyTreeSnapshotPayload packet) {
        Map<UUID, AnimalRecord> records = new HashMap<>();
        for (AnimalRecord record : packet.records()) records.put(record.id(), record);
        latestRecords = records;
        FamilyTreeBrowserScreen.deliverSnapshot(packet);
    }

    /** Tooltip details from the last snapshot the server sent, which already holds only records this player may see. */
    public static PetInsight latestInsight(UUID petId) {
        return PetInsight.of(petId, latestRecords::get);
    }

    public static AnimalRecord latestRecord(UUID petId) {
        return latestRecords.get(petId);
    }

    public static void receive(WaypointResult packet) {
        MapWaypoints.receive(packet);
    }

    public static void receive(RelativesResult packet) {
        WorldRelatives.receive(packet);
    }

    public static void receive(com.egakh.familytree.network.payloads.AppraisalResult packet) {
        com.egakh.familytree.client.appraisal.MountAppraiser.receive(packet);
    }

    /** A server reload can change the rules while a planner is open. Screens opened from a planner recompute it on return. */
    public static void receive(BreedingRulesPayload packet) {
        DataRules.setSynced(DataRules.fromSyncJson(packet.rules()));
        Minecraft client = Minecraft.getInstance();
        if (client.screen instanceof BreedingPlannerScreen planner) planner.rulesChanged();
        else if (client.screen instanceof BestPairsScreen pairs) pairs.rulesChanged();
    }

    public static void receive(SnapshotPagePayload packet) {
        if (!ASSEMBLER.accepts(packet.requestId())) return;
        try {
            if (packet.pageCount() == 0) throw new IllegalArgumentException("Server refused snapshot");
            ASSEMBLER.accept(packet).ifPresent(snapshot -> {
                pending = false;
                receive(snapshot);
                var client = Minecraft.getInstance();
                if (client.screen instanceof FamilyTreeViewScreen tree) tree.applySnapshot(snapshot);
            });
        } catch (IllegalArgumentException failure) {
            pending = false;
            ASSEMBLER.clear();
            FamilyTreeBrowserScreen.loadingFailed();
        }
    }

    public static void receive(com.egakh.familytree.network.payloads.LinkParentsResult packet) {
        var client = Minecraft.getInstance();
        if (client.screen instanceof com.egakh.familytree.client.screen.ParentLinksScreen screen) screen.receive(packet);
    }

    public static void receive(FrameResult packet) {
        Minecraft client = Minecraft.getInstance();
        if (client.screen instanceof FamilyTreeViewScreen tree) tree.receive(packet);
    }

    public static void receive(RenamePetResult packet) {
        Minecraft client = Minecraft.getInstance();
        if (packet.status() == PetRenaming.Result.SUCCESS.ordinal()) {
            packet.record().ifPresent(updated -> {
                FamilyTreeBrowserScreen.deliverRename(updated);
                if (client.screen instanceof FamilyTreeViewScreen tree) tree.applyRename(updated);
            });
        }
        if (client.screen instanceof RenamePetScreen rename) rename.receiveResult(packet);
    }

    public void tick(Minecraft client) {
        if (client.level == null || client.player == null) {
            welcomeTicks = 0;
            com.egakh.familytree.client.screen.PetFaceRenderer.clearCache();
            pending = false;
            ASSEMBLER.clear();
            latestRecords = Map.of();
            returnScreen = null;
            MapWaypoints.clear();
            DataRules.clearSynced();
        } else if (pending && ++requestTicks >= 200) {
            pending = false;
            ASSEMBLER.clear();
            FamilyTreeBrowserScreen.loadingFailed();
        } else if (!FamilyTreeClientSettings.welcomeShown()
                && ClientTransport.canSend(OpenFamilyTreeRequest.TYPE) && ++welcomeTicks >= 60) {
            Component welcome = Component.translatable("familytree.welcome",
                    FamilyTreeKeybinds.OPEN_TREE.getTranslatedKeyMessage());
            //? if >=26.1 {
            client.player.sendSystemMessage(welcome);
            //?} else {
            /*client.player.displayClientMessage(welcome, false);
            *///?}
            FamilyTreeClientSettings.markWelcomeShown();
        }
        // Opening Family Tree another way replaces the tree that Locate pet left for the key.
        if (returnScreen != null && client.screen instanceof com.egakh.familytree.client.screen.FamilyTreeScreen open
                && open != returnScreen) returnScreen = null;
        while (FamilyTreeKeybinds.OPEN_TREE.consumeClick()) {
            if (client.level == null || client.player == null) continue;
            if (!ClientTransport.canSend(OpenFamilyTreeRequest.TYPE)) {
                client.gui.setOverlayMessage(Component.translatable("familytree.not_available"), false);
                continue;
            }
            if (returnScreen != null) {
                Screen previous = returnScreen;
                returnScreen = null;
                client.setScreen(previous);
                continue;
            }
            client.setScreen(new FamilyTreeBrowserScreen());
            requestSnapshot(true);
        }
        WorldRelatives.tick(client);
        com.egakh.familytree.client.appraisal.MountAppraiser.tick(client);
    }

    /** The next press of the open-tree key reopens this screen instead of the browser. */
    public static void returnLater(Screen screen) {
        returnScreen = screen;
    }

    public static void showReturnHint(Minecraft client) {
        if (client.player == null) return;
        Component hint = Component.translatable("familytree.screen.tree.return_hint",
                FamilyTreeKeybinds.OPEN_TREE.getTranslatedKeyMessage());
        //? if >=26.2 {
        /*client.player.sendOverlayMessage(hint);
        *///?} else {
        client.gui.setOverlayMessage(hint, false);
        //?}
    }

    public static void requestSnapshot(boolean requestAll) {
        UUID request = beginRequest();
        ClientTransport.send(new OpenFamilyTreeRequest(request, requestAll));
    }

    public static void discover(boolean requestAll) {
        UUID request = beginRequest();
        ClientTransport.send(new DiscoverPetsRequest(request, requestAll));
    }

    private static UUID beginRequest() {
        UUID id = UUID.randomUUID();
        ASSEMBLER.begin(id);
        pending = true;
        requestTicks = 0;
        return id;
    }
}

package com.egakh.familytree.neoforge;

import com.egakh.familytree.FamilyTreeMod;
import com.egakh.familytree.breeding.BreedingRuleLoader;
import com.egakh.familytree.command.FamilyTreeCommand;
import com.egakh.familytree.event.PetLifecycleListeners;
import com.egakh.familytree.frame.FramedTrees;
import com.egakh.familytree.interaction.LinkingTool;
import com.egakh.familytree.network.FamilyTreePackets;
import com.egakh.familytree.permissions.ServerPetAccess;
import com.egakh.familytree.network.payloads.*;
import com.egakh.familytree.platform.FamilyTreePaths;
import com.egakh.familytree.platform.ServerTransport;
import com.egakh.familytree.settings.FamilyTreeServerSettings;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@Mod(FamilyTreeMod.MOD_ID)
public final class NeoForgeEntrypoint {
    public NeoForgeEntrypoint(IEventBus modBus) {
        FamilyTreePaths.configure(FMLPaths.CONFIGDIR.get());
        ServerTransport.configure((player, type) -> net.neoforged.neoforge.network.registration.NetworkRegistry.hasChannel(player.connection, type.id()), PacketDistributor::sendToPlayer);
        modBus.addListener(this::registerPackets);
        NeoForgePermissions permissions = new NeoForgePermissions();
        NeoForge.EVENT_BUS.addListener(permissions::register);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) -> {
            permissions.loggedIn(event);
            if (event.getEntity() instanceof ServerPlayer player) com.egakh.familytree.data.SaveNotice.joined(player);
        });
        NeoForge.EVENT_BUS.addListener(permissions::loggedOut);
        ServerPetAccess.configure(permissions);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> FamilyTreeCommand.register(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((ServerStartingEvent event) -> {
            FamilyTreeServerSettings.load();
            BreedingRuleLoader.load(event.getServer());
        });
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            if (event.getPlayer() == null) BreedingRuleLoader.load(event.getPlayerList().getServer());
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (EntityJoinLevelEvent event) -> {
            if (event.getLevel() instanceof ServerLevel level) PetLifecycleListeners.onLoad(event.getEntity(), level);
        });
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent event) -> {
            if (event.getLevel() instanceof ServerLevel level) PetLifecycleListeners.onUnload(event.getEntity(), level);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingDeathEvent event) ->
                PetLifecycleListeners.onDeath(event.getEntity(), event.getSource()));
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract event) -> {
            InteractionResult result = LinkingTool.onUseEntity(event.getEntity(), event.getLevel(),
                    event.getHand(), event.getTarget(), null);
            if (result != InteractionResult.PASS) {
                event.setCancellationResult(result);
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) -> {
            FamilyTreePackets.disconnect(event.getEntity().getUUID()); LinkingTool.disconnect(event.getEntity().getUUID());
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) ->
                com.egakh.familytree.appraisal.MountAppraisals.tick(event.getServer()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent event) ->
                com.egakh.familytree.map.ServerMapMarkers.start(event.getServer()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent event) ->
                com.egakh.familytree.map.ServerMapMarkers.stop());
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event) -> { com.egakh.familytree.data.HistoryWriter.awaitAll(); FamilyTreePackets.stop(); LinkingTool.stop(); });
        FamilyTreeMod.LOGGER.info("Family Tree initialized on NeoForge");
    }

    private void registerPackets(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("4").optional();
        registrar.playToClient(SnapshotPagePayload.TYPE, SnapshotPagePayload.STREAM_CODEC, (packet, context) -> context.enqueueWork(() -> LegacyClientPackets.receive(packet)));
        registrar.playToClient(LinkParentsResult.TYPE, LinkParentsResult.STREAM_CODEC, (packet, context) -> context.enqueueWork(() -> LegacyClientPackets.receive(packet)));
        registrar.playToServer(LinkParentsRequest.TYPE, LinkParentsRequest.STREAM_CODEC, (packet, context) ->
                FamilyTreePackets.link(packet, (ServerPlayer) context.player()));
        registrar.playToClient(RenamePetResult.TYPE, RenamePetResult.STREAM_CODEC, (packet, context) -> context.enqueueWork(() -> LegacyClientPackets.receive(packet)));
        registrar.playToServer(OpenFamilyTreeRequest.TYPE, OpenFamilyTreeRequest.STREAM_CODEC, (packet, context) ->
                FamilyTreePackets.open(packet, (ServerPlayer) context.player()));
        registrar.playToServer(DiscoverPetsRequest.TYPE, DiscoverPetsRequest.STREAM_CODEC, (packet, context) ->
                FamilyTreePackets.discover(packet, (ServerPlayer) context.player()));
        registrar.playToServer(LocatePetRequest.TYPE, LocatePetRequest.STREAM_CODEC, (packet, context) ->
                FamilyTreePackets.locate(packet, (ServerPlayer) context.player()));
        registrar.playToServer(RenamePetRequest.TYPE, RenamePetRequest.STREAM_CODEC, (packet, context) ->
                FamilyTreePackets.rename(packet, (ServerPlayer) context.player()));
        registrar.playToClient(WaypointResult.TYPE, WaypointResult.STREAM_CODEC, (packet, context) -> context.enqueueWork(() -> LegacyClientPackets.receive(packet)));
        registrar.playToServer(WaypointRequest.TYPE, WaypointRequest.STREAM_CODEC, (packet, context) ->
                FamilyTreePackets.waypoint(packet, (ServerPlayer) context.player()));
        registrar.playToClient(RelativesResult.TYPE, RelativesResult.STREAM_CODEC, (packet, context) -> context.enqueueWork(() -> LegacyClientPackets.receive(packet)));
        registrar.playToClient(BreedingRulesPayload.TYPE, BreedingRulesPayload.STREAM_CODEC, (packet, context) -> context.enqueueWork(() -> LegacyClientPackets.receive(packet)));
        registrar.playToServer(RelativesRequest.TYPE, RelativesRequest.STREAM_CODEC, (packet, context) ->
                FamilyTreePackets.relatives(packet, (ServerPlayer) context.player()));
        registrar.playToClient(AppraisalResult.TYPE, AppraisalResult.STREAM_CODEC, (packet, context) -> context.enqueueWork(() -> LegacyClientPackets.receive(packet)));
        registrar.playToServer(AppraisalRequest.TYPE, AppraisalRequest.STREAM_CODEC, (packet, context) ->
                FamilyTreePackets.appraise(packet, (ServerPlayer) context.player()));
        registrar.playToClient(FrameResult.TYPE, FrameResult.STREAM_CODEC, (packet, context) -> context.enqueueWork(() -> LegacyClientPackets.receive(packet)));
        registrar.playToServer(FrameTileRequest.TYPE, FrameTileRequest.STREAM_CODEC, (packet, context) ->
                FramedTrees.upload(packet, (ServerPlayer) context.player()));
    }
}

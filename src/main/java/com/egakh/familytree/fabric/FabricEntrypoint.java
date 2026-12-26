package com.egakh.familytree.fabric;

import com.egakh.familytree.FamilyTreeMod;
import com.egakh.familytree.appraisal.MountAppraisals;
import com.egakh.familytree.breeding.BreedingRuleLoader;
import com.egakh.familytree.command.FamilyTreeCommand;
import com.egakh.familytree.data.HistoryWriter;
import com.egakh.familytree.data.SaveNotice;
import com.egakh.familytree.event.PetLifecycleListeners;
import com.egakh.familytree.interaction.LinkingTool;
import com.egakh.familytree.map.ServerMapMarkers;
import com.egakh.familytree.network.FamilyTreePackets;
import com.egakh.familytree.permissions.ServerPetAccess;
import com.egakh.familytree.network.payloads.*;
import com.egakh.familytree.frame.FramedTrees;
import com.egakh.familytree.platform.FamilyTreePaths;
import com.egakh.familytree.platform.ServerTransport;
import com.egakh.familytree.settings.FamilyTreeServerSettings;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
//? if >=1.21 {
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
//?} else {
/*import com.egakh.familytree.network.backport.PayloadCodecs;
*///?}
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import java.util.function.BiConsumer;

public final class FabricEntrypoint implements ModInitializer {
    @Override public void onInitialize() {
        FamilyTreePaths.configure(FabricLoader.getInstance().getConfigDir());
        if (FabricLoader.getInstance().isModLoaded(FabricPermissions.MOD_ID)) ServerPetAccess.configure(new FabricPermissions());
        //? if >=1.21 {
        ServerTransport.configure(ServerPlayNetworking::canSend, ServerPlayNetworking::send);
        PayloadTypeRegistry.clientboundPlay().register(SnapshotPagePayload.TYPE, SnapshotPagePayload.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RenamePetResult.TYPE, RenamePetResult.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(LinkParentsResult.TYPE, LinkParentsResult.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(WaypointResult.TYPE, WaypointResult.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RelativesResult.TYPE, RelativesResult.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(AppraisalResult.TYPE, AppraisalResult.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(BreedingRulesPayload.TYPE, BreedingRulesPayload.STREAM_CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FrameResult.TYPE, FrameResult.STREAM_CODEC);
        //?} else {
        /*ServerTransport.configure((player, type) -> ServerPlayNetworking.canSend(player, type.id()),
                (player, packet) -> ServerPlayNetworking.send(player, packet.type().id(), PayloadCodecs.encode(packet)));
        PayloadCodecs.register(SnapshotPagePayload.TYPE, SnapshotPagePayload.STREAM_CODEC);
        PayloadCodecs.register(RenamePetResult.TYPE, RenamePetResult.STREAM_CODEC);
        PayloadCodecs.register(LinkParentsResult.TYPE, LinkParentsResult.STREAM_CODEC);
        PayloadCodecs.register(WaypointResult.TYPE, WaypointResult.STREAM_CODEC);
        PayloadCodecs.register(RelativesResult.TYPE, RelativesResult.STREAM_CODEC);
        PayloadCodecs.register(AppraisalResult.TYPE, AppraisalResult.STREAM_CODEC);
        PayloadCodecs.register(BreedingRulesPayload.TYPE, BreedingRulesPayload.STREAM_CODEC);
        PayloadCodecs.register(FrameResult.TYPE, FrameResult.STREAM_CODEC);
        *///?}
        register(LinkParentsRequest.TYPE, LinkParentsRequest.STREAM_CODEC, FamilyTreePackets::link);
        register(OpenFamilyTreeRequest.TYPE, OpenFamilyTreeRequest.STREAM_CODEC, FamilyTreePackets::open);
        register(DiscoverPetsRequest.TYPE, DiscoverPetsRequest.STREAM_CODEC, FamilyTreePackets::discover);
        register(LocatePetRequest.TYPE, LocatePetRequest.STREAM_CODEC, FamilyTreePackets::locate);
        register(RenamePetRequest.TYPE, RenamePetRequest.STREAM_CODEC, FamilyTreePackets::rename);
        register(WaypointRequest.TYPE, WaypointRequest.STREAM_CODEC, FamilyTreePackets::waypoint);
        register(RelativesRequest.TYPE, RelativesRequest.STREAM_CODEC, FamilyTreePackets::relatives);
        register(AppraisalRequest.TYPE, AppraisalRequest.STREAM_CODEC, FamilyTreePackets::appraise);
        register(FrameTileRequest.TYPE, FrameTileRequest.STREAM_CODEC, FramedTrees::upload);
        ServerTickEvents.END_SERVER_TICK.register(MountAppraisals::tick);
        ServerEntityEvents.ENTITY_LOAD.register(PetLifecycleListeners::onLoad);
        ServerEntityEvents.ENTITY_UNLOAD.register(PetLifecycleListeners::onUnload);
        ServerLivingEntityEvents.AFTER_DEATH.register(PetLifecycleListeners::onDeath);
        UseEntityCallback.EVENT.register(LinkingTool::onUseEntity);
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            FamilyTreeServerSettings.load();
            BreedingRuleLoader.load(server);
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            if (success) BreedingRuleLoader.load(server);
        });
        //? if >26.3 {
        /*ServerPetAccess.configureCommandRequirements((permission, requirement) -> net.fabricmc.fabric.api.permission.v1.PermissionPredicates.custom(
                context -> commandSource(context) instanceof net.minecraft.commands.CommandSourceStack source && requirement.test(source),
                permission.fallback(FamilyTreeServerSettings.current(), false)));
        *///?}
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> FamilyTreeCommand.register(dispatcher));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> SaveNotice.joined(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            FamilyTreePackets.disconnect(handler.player.getUUID());
            LinkingTool.disconnect(handler.player.getUUID());
        });
        ServerLifecycleEvents.SERVER_STARTED.register(ServerMapMarkers::start);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> ServerMapMarkers.stop());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { HistoryWriter.awaitAll(); FamilyTreePackets.stop(); LinkingTool.stop(); });
        FamilyTreeMod.LOGGER.info("Family Tree initialized on Fabric");
    }

    //? if >26.3 {
    /*// The command tree sent at join checks a player's suggestion context, whose source key holds a plain CommandSource.
    private static Object commandSource(net.fabricmc.fabric.api.permission.v1.PermissionContext context) {
        net.fabricmc.fabric.api.permission.v1.PermissionContext.Key<?> sourceKey = net.fabricmc.fabric.api.permission.v1.PermissionContext.COMMAND_SOURCE_STACK;
        Object source = context.orElse(sourceKey, null);
        if (source instanceof net.minecraft.commands.CommandSourceStack) return source;
        net.minecraft.server.MinecraftServer server = context.orElse(net.fabricmc.fabric.api.permission.v1.PermissionContext.SERVER, null);
        ServerPlayer player = context.orElse(net.fabricmc.fabric.api.permission.v1.PermissionContext.ENTITY, null) instanceof ServerPlayer entity
                ? entity : server == null ? null : server.getPlayerList().getPlayer(context.uuid());
        return player == null ? null : player.createCommandSourceStack();
    }
    *///?}

    private static <T extends CustomPacketPayload> void register(CustomPacketPayload.Type<T> type,
            StreamCodec<? super RegistryFriendlyByteBuf, T> codec, BiConsumer<T, ServerPlayer> handler) {
        //? if >=1.21 {
        PayloadTypeRegistry.serverboundPlay().register(type, codec);
        ServerPlayNetworking.registerGlobalReceiver(type, (packet, context) ->
                context.server().execute(() -> handler.accept(packet, context.player())));
        //?} else {
        /*PayloadCodecs.register(type, codec);
        ServerPlayNetworking.registerGlobalReceiver(type.id(), (server, player, listener, buffer, sender) -> {
            T packet = codec.decode(new RegistryFriendlyByteBuf(buffer));
            server.execute(() -> handler.accept(packet, player));
        });
        *///?}
    }
}

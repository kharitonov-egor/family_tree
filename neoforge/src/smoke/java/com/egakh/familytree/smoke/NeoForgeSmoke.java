package com.egakh.familytree.smoke;

import com.egakh.familytree.permissions.FamilyTreePermission;
import com.egakh.familytree.permissions.ServerPetAccess;
import com.egakh.familytree.platform.PermissionBackend;
import com.egakh.familytree.platform.ServerTransport;
import com.mojang.authlib.GameProfile;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Mod("familytree_smoke")
public final class NeoForgeSmoke {
    private int ticks;
    public NeoForgeSmoke() {
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) ->
                event.getServer().getCommands().performPrefixedCommand(event.getServer().createCommandSourceStack(),
                        "forceload add 0 0"));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (++ticks == 40) SmokeChecks.run(event.getServer(), NeoForgeSmoke::commandChecks);
        });
    }

    /** Replaces the permission backend and the transport for good, so it must run last. */
    private static String commandChecks(MinecraftServer server) {
        ServerTransport.configure((player, type) -> false, (player, packet) -> {});
        List<String> allowed = listReplies(server);
        ServerPetAccess.configure(new PermissionBackend() {
            @Override public boolean check(CommandSourceStack source, ServerPlayer player, FamilyTreePermission permission, boolean fallback) {
                return fallback && permission != FamilyTreePermission.USE;
            }

            @Override public String name() {
                return "smoke checks";
            }
        });
        List<String> denied = listReplies(server);
        if (allowed.isEmpty() || denied.isEmpty() || denied.stream().anyMatch(allowed::contains))
            throw new AssertionError("A player denied familytree.use got " + denied + " and an allowed player " + allowed);
        return "; /familytree refused without familytree.use (" + denied.get(0) + ")";
    }

    /** Each call uses a new player, because a cooldown message would look like a refusal. */
    private static List<String> listReplies(MinecraftServer server) {
        List<String> replies = new ArrayList<>();
        ServerPlayer player = FakePlayerFactory.get(server.overworld(), new GameProfile(UUID.randomUUID(), "SmokePlayer"));
        server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withSource(new CommandSource() {
            @Override public void sendSystemMessage(Component message) { replies.add(message.getString()); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        }), "familytree list");
        return replies;
    }
}

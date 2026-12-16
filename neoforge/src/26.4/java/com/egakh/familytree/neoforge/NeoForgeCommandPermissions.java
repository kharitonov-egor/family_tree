package com.egakh.familytree.neoforge;

import com.egakh.familytree.FamilyTreeMod;
import com.egakh.familytree.permissions.FamilyTreePermission;
import com.egakh.familytree.permissions.ServerPetAccess;
import com.egakh.familytree.text.ServerText;
import com.mojang.brigadier.context.CommandContextBuilder;
import com.mojang.brigadier.context.ParsedCommandNode;
import com.mojang.serialization.MapCodec;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.server.permissions.PermissionSet;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.CommandEvent;

/**
 * Minecraft 26.4 rejects any {@code requires} other than its own {@link PermissionProviderCheck}, which is told a
 * permission level but never the player. NeoForge has no replacement like Fabric's PermissionPredicates, so commands
 * stay in every player's command tree and their nodes are checked here, after parsing and before the command runs.
 */
@Mod(FamilyTreeMod.MOD_ID)
public final class NeoForgeCommandPermissions {
    public NeoForgeCommandPermissions() {
        ServerPetAccess.configureCommandRequirements((permission, requirement) -> Commands.hasPermission(new NodeCheck(permission)));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, NeoForgeCommandPermissions::refuseDenied);
    }

    private static void refuseDenied(CommandEvent event) {
        CommandSourceStack source = event.getExecutionContext();
        CommandContextBuilder<ParseContext> context = event.getParseResults().getParseResults().getContext();
        for (; context != null; context = context.getChild()) {
            for (ParsedCommandNode<ParseContext> parsed : context.getNodes()) {
                if (parsed.getNode().getRequirement() instanceof PermissionProviderCheck(NodeCheck(var permission))
                        && !ServerPetAccess.allowed(source, permission)) {
                    ServerText.failure(source, Component.translatable("familytree.permission.denied", permission.node()));
                    event.setCanceled(true);
                    return;
                }
            }
        }
    }

    private record NodeCheck(FamilyTreePermission permission) implements PermissionCheck {
        @Override public boolean check(PermissionSet permissions) {
            return true;
        }

        /** Minecraft's command report can only write registered types. */
        @Override public MapCodec<? extends PermissionCheck> codec() {
            return AlwaysPass.MAP_CODEC;
        }
    }
}

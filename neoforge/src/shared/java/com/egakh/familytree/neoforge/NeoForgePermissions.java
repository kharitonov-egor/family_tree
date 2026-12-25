package com.egakh.familytree.neoforge;

import com.egakh.familytree.FamilyTreeMod;
import com.egakh.familytree.permissions.FamilyTreePermission;
import com.egakh.familytree.permissions.ServerPetAccess;
import com.egakh.familytree.platform.PermissionBackend;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.handler.DefaultPermissionHandler;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;

import java.lang.reflect.Proxy;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * NeoForge's PermissionAPI, which LuckPerms replaces with its own handler. With NeoForge's default handler,
 * Family Tree uses its own defaults directly so commands run as a player keep the level of whoever ran them.
 */
public final class NeoForgePermissions implements PermissionBackend {
    private final Map<FamilyTreePermission, PermissionNode<Boolean>> nodes = new EnumMap<>(FamilyTreePermission.class);
    private final Set<UUID> loggedIn = ConcurrentHashMap.newKeySet();

    public NeoForgePermissions() {
        for (FamilyTreePermission permission : FamilyTreePermission.values())
            nodes.put(permission, new PermissionNode<>(FamilyTreeMod.MOD_ID, permission.path(), PermissionTypes.BOOLEAN,
                    defaultResolver(permission)));
    }

    /**
     * NeoForge 26.4.1.4-beta changed the first parameter of {@code resolve} from ServerPlayer to PermissionSetSupplier,
     * which wraps the player. A lambda implements only the signature it was compiled against, and the 26.4 jar runs on
     * both. The second parameter is the player's UUID in either.
     */
    @SuppressWarnings("unchecked")
    private static PermissionNode.PermissionResolver<Boolean> defaultResolver(FamilyTreePermission permission) {
        return (PermissionNode.PermissionResolver<Boolean>) Proxy.newProxyInstance(
                NeoForgePermissions.class.getClassLoader(), new Class<?>[]{PermissionNode.PermissionResolver.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "resolve" -> {
                        ServerPlayer player = arguments[0] instanceof ServerPlayer direct ? direct : online((UUID) arguments[1]);
                        yield player != null && ServerPetAccess.fallback(player, permission);
                    }
                    case "equals" -> proxy == arguments[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    default -> "Family Tree default for " + permission.node();
                });
    }

    private static ServerPlayer online(UUID id) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return id == null || server == null ? null : server.getPlayerList().getPlayer(id);
    }

    public void register(PermissionGatherEvent.Nodes event) {
        event.addNodes(nodes.values().toArray(new PermissionNode<?>[0]));
    }

    /**
     * LuckPerms can't answer for a player until the login event, but Minecraft sends the command tree before it.
     * Until then a player gets the defaults, and the tree is sent again once the permission mod is ready.
     */
    public void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        loggedIn.add(player.getUUID());
        if (!DefaultPermissionHandler.IDENTIFIER.equals(PermissionAPI.getActivePermissionHandler()))
            player.level().getServer().getCommands().sendCommands(player);
    }

    public void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        loggedIn.remove(event.getEntity().getUUID());
    }

    @Override public boolean check(CommandSourceStack source, ServerPlayer player, FamilyTreePermission permission, boolean fallback) {
        if (DefaultPermissionHandler.IDENTIFIER.equals(PermissionAPI.getActivePermissionHandler())) return fallback;
        if (!loggedIn.contains(player.getUUID())) return fallback;
        return PermissionAPI.getPermission(player, nodes.get(permission));
    }

    @Override public String name() {
        Object handler = PermissionAPI.getActivePermissionHandler();
        return handler == null ? "NeoForge PermissionAPI" : "NeoForge PermissionAPI (" + handler + ")";
    }
}

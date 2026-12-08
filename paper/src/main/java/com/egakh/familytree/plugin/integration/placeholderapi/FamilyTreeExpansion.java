package com.egakh.familytree.plugin.integration.placeholderapi;

import com.egakh.familytree.permissions.FamilyTreePermission;
import com.egakh.familytree.plugin.Access;
import com.egakh.familytree.plugin.FamilyTreePlugin;
import com.egakh.familytree.plugin.placeholders.PetPlaceholders;
import com.egakh.familytree.plugin.storage.FamilyTreeStore;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.logging.Logger;

/** {@code %familytree_...%} for PlaceholderAPI. Offline players get nothing, because their nodes can't be checked. */
public final class FamilyTreeExpansion extends PlaceholderExpansion {
    private final FamilyTreePlugin plugin;

    private FamilyTreeExpansion(FamilyTreePlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Returns the action that removes the placeholders again, or null when PlaceholderAPI refused them, so the next
     * reload tries again. Call only when PlaceholderAPI is enabled.
     */
    public static Runnable register(FamilyTreePlugin plugin) {
        return register(new FamilyTreeExpansion(plugin), plugin.getLogger());
    }

    static Runnable register(PlaceholderExpansion expansion, Logger logger) {
        if (!expansion.register()) {
            logger.warning("PlaceholderAPI refused Family Tree's placeholders");
            return null;
        }
        return expansion::unregister;
    }

    @Override public String getIdentifier() { return "familytree"; }
    @Override public String getAuthor() { return "Egor Kharitonov"; }
    @Override public String getVersion() { return plugin.getDescription().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override public List<String> getPlaceholders() {
        return PetPlaceholders.NAMES.stream().map(name -> "%familytree_" + name + "%").toList();
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        Player online = player == null ? null : player.getPlayer();
        if (online == null) return PetPlaceholders.NOTHING;
        Access access = plugin.access();
        PetPlaceholders.Viewer viewer = new PetPlaceholders.Viewer(online.getUniqueId(),
                access.allowed(online, FamilyTreePermission.USE), access.allowed(online, FamilyTreePermission.LOCATE),
                access.viewAll(online), access.manageAll(online));
        FamilyTreeStore store = plugin.store();
        return PetPlaceholders.resolve(params, store.all(), !store.readOnly(), viewer, plugin.mapMarkers()::position);
    }
}

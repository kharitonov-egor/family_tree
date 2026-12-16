package com.egakh.familytree.plugin;

import com.egakh.familytree.permissions.FamilyTreePermission;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

class PluginManifestTest {
    /** A node declared without a default belongs to operators, and Bukkit then reports it as set for them. */
    @Test void everyNodeDefaultsToFalseSoTheSettingsDecide() throws Exception {
        Map<String, PermissionDefault> expected = new TreeMap<>(), declared = new TreeMap<>();
        for (FamilyTreePermission permission : FamilyTreePermission.values()) expected.put(permission.node(), PermissionDefault.FALSE);
        try (InputStream manifest = FamilyTreePlugin.class.getResourceAsStream("/plugin.yml")) {
            for (Permission permission : new PluginDescriptionFile(manifest).getPermissions())
                declared.put(permission.getName(), permission.getDefault());
        }
        assertEquals(expected, declared);
    }
}

package com.createaerotools;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Keep saved block palettes, block entities and item IDs readable after the rename. */
public final class LegacyRegistryAliases {
    private LegacyRegistryAliases() {}

    public static void register(RegisterEvent event) {
        String[] paths;
        if (event.getRegistryKey().equals(Registries.BLOCK)
                || event.getRegistryKey().equals(Registries.BLOCK_ENTITY_TYPE)) {
            paths = new String[]{"drive_port", "capsule_station"};
        } else if (event.getRegistryKey().equals(Registries.ITEM)) {
            paths = new String[]{"drive_port", "capsule_station", "drive_shaft",
                    "andesite_drive_shaft", "structure_capsule", "advanced_structure_capsule", "physics_tool_gun"};
        } else {
            return;
        }
        for (String path : paths) {
            event.getRegistry().addAlias(ResourceLocation.fromNamespaceAndPath("createstructurecoupling", path), CAT.id(path));
        }
    }
}

package com.pockyl.rustling_leaves.fabric;

import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.components.debug.DebugScreenEntryStatus;
import net.minecraft.client.gui.components.debug.DebugScreenProfile;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

import com.pockyl.rustling_leaves.RustlingLeaves;
import com.pockyl.rustling_leaves.client.LeafManager;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * The debug screen entry of the leaf counts, registered as NeoForge's RegisterEvent and AppendDebugScreenProfilesEvent
 * do: an entry of its own in the client registry (Fabric API keeps it open until the client is initialised) that the
 * default profile shows with the overlay ({@code mixin.DebugScreenEntriesMixin}).
 */
public final class LeafDebugEntry {
    static final ResourceKey<DebugScreenEntry> KEY = ResourceKey.create(ClientRegistries.DEBUG_SCREEN_ENTRY, RustlingLeaves.id("leaves"));

    private LeafDebugEntry() {
    }

    static void register() {
        Registry.register(BuiltInClientRegistries.DEBUG_SCREEN_ENTRY, KEY,
                (displayer, level, clientChunk, serverChunk) -> LeafManager.debugText(displayer));
    }

    /** The profiles with the entry added to the default one. */
    public static Map<DebugScreenProfile, Map<ResourceKey<DebugScreenEntry>, DebugScreenEntryStatus>> withEntry(
            Map<DebugScreenProfile, Map<ResourceKey<DebugScreenEntry>, DebugScreenEntryStatus>> profiles) {
        Map<DebugScreenProfile, Map<ResourceKey<DebugScreenEntry>, DebugScreenEntryStatus>> withEntry = new EnumMap<>(DebugScreenProfile.class);
        profiles.forEach((profile, statuses) -> {
            Map<ResourceKey<DebugScreenEntry>, DebugScreenEntryStatus> copy = new HashMap<>(statuses);
            if (profile == DebugScreenProfile.DEFAULT) {
                copy.put(KEY, DebugScreenEntryStatus.IN_OVERLAY);
            }
            withEntry.put(profile, Map.copyOf(copy));
        });
        return Map.copyOf(withEntry);
    }
}

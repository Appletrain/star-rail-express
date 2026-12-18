// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.harpymodloader.component;

import io.wifi.starrailexpress.api.RoundRules;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

import io.wifi.starrailexpress.util.SRETrackedMaps;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.*;

public class WorldModifierComponent implements AutoSyncedComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<WorldModifierComponent> KEY = ComponentRegistry
            .getOrCreate(ResourceLocation.fromNamespaceAndPath(Harpymodloader.MOD_ID, "modifier"), WorldModifierComponent.class);

    private final Level world;
    private final SRETrackedMaps.ModifierStore<SREModifier> modifierStore = new SRETrackedMaps.ModifierStore<>();
    public HashMap<UUID, HashSet<SREModifier>> modifiers = this.modifierStore.map();

    public WorldModifierComponent(Level world) {
        this.world = world;
    }

    @Override
    public void serverTick() {
    }

    public boolean isModifier(@NotNull Player player, SREModifier modifier) {
        return this.isModifier(player.getUUID(), modifier);
    }

    public boolean isModifier(@NotNull UUID uuid, SREModifier modifier) {
        return this.modifierStore.contains(this.modifiers, uuid, modifier);
    }

    public HashMap<UUID, HashSet<SREModifier>> getModifiers() {
        return this.modifiers;
    }

    public HashSet<SREModifier> getModifiers(Player player) {
        return this.getModifiers(player.getUUID());
    }

    public HashSet<SREModifier> getModifiers(UUID uuid) {
        return this.modifierStore.getOrCreateMutableSet(this.modifiers, uuid);
    }

    public List<UUID> getAllWithModifier(SREModifier modifier) {
        List<UUID> ret = new ArrayList<>();
        if (modifier == null) {
            return ret;
        }
        Map<UUID, Set<SREModifier>> snap = this.modifierStore.readSnapshot(this.modifiers);
        for (Map.Entry<UUID, Set<SREModifier>> entry : snap.entrySet()) {
            if (entry.getValue().contains(modifier)) {
                ret.add(entry.getKey());
            }
        }
        return ret;
    }

    public void setModifiers(List<UUID> players, SREModifier modifier) {
        if (players == null || players.isEmpty()) {
            return;
        }
        synchronized (this.modifiers) {
            for (UUID player : players) {
                if (player != null) {
                    getModifiers(player).add(modifier);
                }
            }
        }
        this.sync();
    }

    public void removeModifier(UUID player, SREModifier modifier, boolean sync) {
        synchronized (this.modifiers) {
            HashSet<SREModifier> pp = this.modifiers.get(player);
            if (pp != null && pp.remove(modifier)) {
                this.modifierStore.markMutated();
            }
        }
        if (sync) {
            this.sync();
        }
    }

    public void removeModifier(Player player, SREModifier modifier) {
        this.removeModifier(player.getUUID(), modifier);
    }

    public void removeModifier(UUID player, SREModifier modifier) {
        this.removeModifier(player, modifier, true);
    }

    public void addModifier(UUID player, SREModifier modifier, boolean sync) {
        synchronized (this.modifiers) {
            if (getModifiers(player).add(modifier)) {
                this.modifierStore.markMutated();
            }
        }
        if (sync) {
            this.sync();
        }
    }

    public void addModifier(UUID player, SREModifier modifier) {
        this.addModifier(player, modifier, true);
    }

    @Override
    public void readFromNbt(CompoundTag nbtCompound, HolderLookup.Provider wrapperLookup) {
        synchronized (this.modifiers) {
            this.modifiers.clear();
            for (SREModifier modifier : HMLModifiers.MODIFIERS) {
                ArrayList<UUID> uuids = this.uuidListFromNbt(nbtCompound, modifier.identifier().toString());
                for (int i = 0, n = uuids.size(); i < n; i++) {
                    UUID uuid = uuids.get(i);
                    if (uuid != null) {
                        getModifiers(uuid).add(modifier);
                    }
                }
            }
            this.modifierStore.markMutated();
        }
    }

    @Override
    public void writeToNbt(CompoundTag nbtCompound, HolderLookup.Provider wrapperLookup) {
        synchronized (this.modifiers) {
            for (SREModifier modifier : HMLModifiers.MODIFIERS) {
                List<UUID> uuidsWithModifier = new ArrayList<>();
                for (Map.Entry<UUID, HashSet<SREModifier>> entry : this.modifiers.entrySet()) {
                    if (entry.getValue().contains(modifier)) {
                        uuidsWithModifier.add(entry.getKey());
                    }
                }
                if (uuidsWithModifier.isEmpty()) {
                    continue;
                }
                nbtCompound.put(modifier.identifier().toString(), this.nbtFromUuidList(uuidsWithModifier));
            }
        }
    }

    @Override public void writeSyncPacket(RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        CompoundTag tag = new CompoundTag();
        writeToNbt(tag, buf.registryAccess());
        RoundRules.active().filterModifiers(tag, recipient);
        buf.writeNbt(tag);
    }

    public void sync() {
        if (this.world != null) {
            KEY.sync(this.world);
        }
    }

    @Override
    public void clientTick() {
    }

    private ArrayList<UUID> uuidListFromNbt(CompoundTag nbtCompound, String listName) {
        ArrayList<UUID> ret = new ArrayList<>();
        if (nbtCompound.contains(listName, Tag.TAG_LIST)) {
            for (Tag e : nbtCompound.getList(listName, 11)) {
                ret.add(NbtUtils.loadUUID(e));
            }
        }
        return ret;
    }

    private ListTag nbtFromUuidList(List<UUID> list) {
        ListTag ret = new ListTag();
        for (UUID player : list) {
            ret.add(NbtUtils.createUUID(player));
        }
        return ret;
    }

    public ArrayList<SREModifier> getDisplayableModifiers(Player player) {
        Set<SREModifier> set = this.modifierStore.readSnapshot(this.modifiers).get(player.getUUID());
        if (set == null || set.isEmpty()) {
            return new ArrayList<>(0);
        }
        ArrayList<SREModifier> result = new ArrayList<>(set.size());
        for (SREModifier mod : set) {
            if (!isHiddenModifier(mod)) {
                result.add(mod);
            }
        }
        return result;
    }

    public static boolean isHiddenModifier(SREModifier modifier) {
        if (modifier == null) {
            return false;
        }
        return modifier.isFlag("inner.hidden");
    }

    public static WorldModifierComponent getInstance(Player player) {
        return KEY.get(player.level());
    }

    public static WorldModifierComponent getInstance(Level level) {
        return KEY.get(level);
    }
}



// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.pelican;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import java.util.*;
public class PelicanPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<PelicanPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "pelican"), PelicanPlayerComponent.class, PelicanPlayerComponent::new);
    private static final double EAT_RANGE = 2.15D;
    public static final int INSTINCT_RANGE = 25;
    private final Player player;
    public int eatenCount = 0;
    public int requiredEaten = 1;
    public int cooldownTicks = 0;
    public List<String> bellyNames = new ArrayList<>();
    public List<UUID> bellyPlayerIds = new ArrayList<>();
    public Set<UUID> uniqueEaten = new HashSet<>();
    public long eatCooldownUntil = 0;
    public PelicanPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        eatenCount = 0;
        requiredEaten = 1;
        cooldownTicks = 0;
        bellyNames.clear();
        bellyPlayerIds.clear();
        uniqueEaten.clear();
        eatCooldownUntil = 0;
        if (player != null && player.level().isClientSide()) {
            PelicanManager.syncClientBelly(player.getUUID(), Collections.emptyList());
        } else {
            sync();
        }
    }
    @Override public void clear() { init(); }
    public void sync() {
        if (player != null && !player.level().isClientSide()) {
            KEY.sync(player);
        }
    }
    @Override public boolean shouldSyncWith(ServerPlayer target) { return true; }
    private int computeRequiredEaten(SREGameWorldComponent gameWorld) {
        int totalParticipants = gameWorld.getPlayerCount();
        double percent = org.agmas.noellesroles.config.NoellesRolesConfig.HANDLER.instance().pelicanEatPercentage;
        int required = (int) Math.ceil(totalParticipants * (percent / 100.0D)) - 1;
        if (player instanceof ServerPlayer sp) {
            for (ServerPlayer other : sp.serverLevel().players()) {
                if (!PlayerRuleEvents.WIN_POPULATION.invoker().counts(other)
                        && GameUtils.isPlayerAliveAndSurvival(other)) required--;
            }
        }
        return Math.max(1, required);
    }
    private void rebuildBellyNames(ServerPlayer sp) {
        bellyNames.clear();
        if (sp.getServer() == null) return;
        for (UUID id : bellyPlayerIds) {
            ServerPlayer p = sp.getServer().getPlayerList().getPlayer(id);
            if (p != null) { bellyNames.add(p.getName().getString()); }
        }
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.PELICAN)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            boolean released = PelicanManager.hasStashedForPelican(sp.getUUID());
            if (released && sp.getServer() != null) {
                PelicanManager.releaseAllForPelican(sp.getUUID(), sp.getServer());
            } else if (!bellyPlayerIds.isEmpty() || !bellyNames.isEmpty()) {
                bellyPlayerIds.clear();
                bellyNames.clear();
                sync();
            }
            return;
        }
        boolean dirty = false;
        if (bellyPlayerIds.removeIf(id -> !PelicanManager.isStashed(id))) {
            rebuildBellyNames(sp);
            dirty = true;
        }
        int newRequired = computeRequiredEaten(gameWorld);
        if (requiredEaten != newRequired) {
            requiredEaten = newRequired;
            dirty = true;
        }
        int prevCooldown = cooldownTicks;
        if (eatCooldownUntil > 0 && player.level().getGameTime() >= eatCooldownUntil) { eatCooldownUntil = 0; }
        if (eatCooldownUntil > 0) {
            cooldownTicks = Math.max(0, (int) (eatCooldownUntil - player.level().getGameTime()));
        } else { cooldownTicks = 0; }
        if (prevCooldown != cooldownTicks && cooldownTicks % 20 == 0) { dirty = true; }
        if (dirty) { sync(); }
    }
    public boolean tryEat(ServerPlayer target) {
        if (!(player instanceof ServerPlayer sp)) return false;
        if (target == null) return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.PELICAN)
                || !GameUtils.isPlayerAliveAndSurvival(sp) || PelicanManager.isStashed(sp)) return false;
        if (sp.hasEffect(ModEffects.SAFE_TIME) || sp.hasEffect(ModEffects.SKILL_BANED)
                || sp.hasEffect(ModEffects.SKILL_FREEZED)) return false;
        if (!GameUtils.isPlayerAliveAndSurvival(target)) return false;
        if (target.getUUID().equals(player.getUUID())) return false;
        if (!PlayerRuleEvents.ALLOW_TARGET.invoker().allow(sp, target, PlayerRuleEvents.Interaction.DEVOUR)) return false;
        requiredEaten = computeRequiredEaten(gameWorld);
        if (eatCooldownUntil > 0 && player.level().getGameTime() < eatCooldownUntil) {
            long remaining = Math.max(1, (eatCooldownUntil - player.level().getGameTime() + 19) / 20);
            sp.displayClientMessage(Component.translatable("message.noellesroles.pelican.cooldown", remaining)
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (bellyPlayerIds.contains(target.getUUID())) return false;
        if (PelicanManager.isStashed(target)) return false;
        if (gameWorld.isRole(target, ModRoles.PELICAN)) return false;
        if (gameWorld.isRole(target, ModRoles.RAVEN)) return false;
        if (gameWorld.isRole(target, ModRoles.MONOKUMA)) return false;
        if (gameWorld.isRole(target, TMMRoles.LOOSE_END)) return false;
        WorldModifierComponent worldModifier = WorldModifierComponent.KEY.get(target.level());
        if (worldModifier.isModifier(target, SEModifiers.SPLIT_PERSONALITY)) return false;
        if (gameWorld.isRole(target, ModRoles.PUPPETEER)) return false;
        var puppeteerComp = ModComponents.PUPPETEER.getNullable(target);
        if (puppeteerComp != null && puppeteerComp.isControllingPuppet) return false;
        if (!io.wifi.starrailexpress.event.AllowPlayerDevoured.EVENT.invoker().allowDevoured(sp, target)) return false;
        PelicanManager.stashPlayer(sp, target);
        long cooldownTicks = 35 * 20L;
        eatCooldownUntil = player.level().getGameTime() + cooldownTicks;
        bellyPlayerIds.add(target.getUUID());
        bellyNames.add(target.getName().getString());
        uniqueEaten.add(target.getUUID());
        eatenCount = uniqueEaten.size();
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_BURP, SoundSource.MASTER, 0.9F, 0.65F);
        sp.displayClientMessage(Component.translatable("message.noellesroles.pelican.swallowed",
                                target.getName().getString(), eatenCount, requiredEaten).withStyle(ChatFormatting.GOLD), true);
        sync();
        checkWinCondition();
        return true;
    }
    public boolean releaseLast() {
        if (!(player instanceof ServerPlayer sp)) return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.PELICAN)
                || !GameUtils.isPlayerAliveAndSurvival(sp)) return false;
        bellyPlayerIds.removeIf(id -> !PelicanManager.isStashed(id));
        rebuildBellyNames(sp);
        if (bellyPlayerIds.isEmpty()) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.pelican.belly_empty")
                            .withStyle(ChatFormatting.RED), true);
            sync();
            return false;
        }
        UUID targetId = bellyPlayerIds.remove(bellyPlayerIds.size() - 1);
        if (!bellyNames.isEmpty()) bellyNames.remove(bellyNames.size() - 1);
        ServerPlayer target = player.getServer().getPlayerList().getPlayer(targetId);
        if (target != null) { PelicanManager.releasePlayer(target); }
        sp.displayClientMessage(Component.translatable("message.noellesroles.pelican.released_one")
                        .withStyle(ChatFormatting.GREEN), true);
        sync();
        return true;
    }
    public void checkWinCondition() {
        if (eatenCount >= requiredEaten && requiredEaten > 0) {
            if (player.level() instanceof ServerLevel serverLevel) {
                RoleUtils.customWinnerWin(serverLevel, GameUtils.WinStatus.CUSTOM, ModRoles.PELICAN_ID.toString(),
                        OptionalInt.of(ModRoles.PELICAN.color()));
            }
        }
    }
    public static boolean checkPelicanVictory(ServerLevel serverLevel) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        for (ServerPlayer sp : serverLevel.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(sp)) continue;
            if (!gameWorld.isRole(sp, ModRoles.PELICAN)) continue;
            if (!KEY.isProvidedBy(sp)) continue;
            PelicanPlayerComponent comp = KEY.get(sp);
            if (comp.eatenCount >= comp.requiredEaten && comp.requiredEaten > 0) {
                RoleUtils.customWinnerWin(serverLevel, GameUtils.WinStatus.CUSTOM, ModRoles.PELICAN_ID.toString(),
                        OptionalInt.of(ModRoles.PELICAN.color()));
                return true;
            }
        }
        return false;
    }
    public static boolean isLocalVulture(Player player) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        return gameWorld.isRole(player, ModRoles.PELICAN);
    }
    @Override public void writeToSyncNbtWithPlayer(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup, ServerPlayer recipient) {
        ListTag idList = new ListTag();
        for (UUID id : bellyPlayerIds) { idList.add(StringTag.valueOf(id.toString())); }
        tag.put("BellyPlayerIds", idList);
        if (recipient == this.player) {
            writeOwnerFields(tag);
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        ListTag idList = new ListTag();
        for (UUID id : bellyPlayerIds) { idList.add(StringTag.valueOf(id.toString())); }
        tag.put("BellyPlayerIds", idList);
        writeOwnerFields(tag);
    }
    private void writeOwnerFields(@NotNull CompoundTag tag) {
        tag.putInt("EatenCount", eatenCount);
        tag.putInt("RequiredEaten", requiredEaten);
        tag.putInt("CooldownTicks", cooldownTicks);
        tag.putLong("EatCooldownUntil", eatCooldownUntil);
        ListTag nameList = new ListTag();
        for (String name : bellyNames) { nameList.add(StringTag.valueOf(name)); }
        tag.put("BellyNames", nameList);
        ListTag uniqueList = new ListTag();
        for (UUID id : uniqueEaten) { uniqueList.add(StringTag.valueOf(id.toString())); }
        tag.put("UniqueEaten", uniqueList);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        bellyPlayerIds.clear();
        if (tag.contains("BellyPlayerIds", Tag.TAG_LIST)) {
            ListTag list = tag.getList("BellyPlayerIds", Tag.TAG_STRING);
            for (Tag t : list) {
                try {
                    bellyPlayerIds.add(UUID.fromString(t.getAsString()));
                } catch (Exception e) {
                    Noellesroles.LOGGER.warn("Failed to parse BellyPlayerIds UUID '{}'", t.getAsString(), e);
                }
            }
        }
        if (player != null && player.level().isClientSide()) {
            PelicanManager.syncClientBelly(player.getUUID(), bellyPlayerIds);
        }
        if (tag.contains("EatenCount", Tag.TAG_INT)) {
            eatenCount = tag.getInt("EatenCount");
            requiredEaten = tag.getInt("RequiredEaten");
            cooldownTicks = tag.getInt("CooldownTicks");
            eatCooldownUntil = tag.getLong("EatCooldownUntil");
            bellyNames.clear();
            if (tag.contains("BellyNames", Tag.TAG_LIST)) {
                ListTag list = tag.getList("BellyNames", Tag.TAG_STRING);
                for (Tag t : list) { bellyNames.add(t.getAsString()); }
            }
            uniqueEaten.clear();
            if (tag.contains("UniqueEaten", Tag.TAG_LIST)) {
                ListTag list = tag.getList("UniqueEaten", Tag.TAG_STRING);
                for (Tag t : list) {
                    try {
                        uniqueEaten.add(UUID.fromString(t.getAsString()));
                    } catch (Exception e) {
                        Noellesroles.LOGGER.warn("Failed to parse UniqueEaten UUID '{}'", t.getAsString(), e);
                    }
                }
            }
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {}
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {}
}

// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.clock_maker;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.adventurer.AdventurerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.athlete.AthletePlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.boxer.BoxerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.builder.BuilderPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.cake_maker.CakeMakerComponent;
import org.agmas.noellesroles.game.roles.innocence.detective.AgentPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.fool.FoolPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.ghost.GhostPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.great_detective.GreatDetectivePlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.monitor.MonitorPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.mortician.MorticianPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.noise_maker.NoiseMakerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.psychologist.PsychologistPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.return_traveler.ReturnTravelerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.salted_fish.SaltedFishPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.super_star.SuperStarPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.ninja.NinjaPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.trapper.TrapperPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role_data.vigilante.HoanMeirinRoleData;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
public class ClockmakerPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<ClockmakerPlayerComponent> KEY = ModComponents.CLOCKMAKER;
    public static final int SKILL_COST = 125;
    public static final int TIME_REDUCTION_TICKS = 900;
    public static final int WORLD_TIME_BOOST_TICKS = 2000;
    public static final int MIN_GAME_TIME_TICKS = 1800;
    private static final int SKILL_LOCK_TICKS = 20;
    private final Player player;
    public boolean isUsingSkill = false;
    private int skillLockTicks = 0;
    public ClockmakerPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.isUsingSkill = false;
        this.skillLockTicks = 0;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public boolean useSkill() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isSkillAvailable) { return false; }
        if (!gameWorld.isRole(player, org.agmas.noellesroles.role.ModRoles.CLOCKMAKER)) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
        if (isUsingSkill) {
            player.displayClientMessage(Component.translatable("message.noellesroles.clockmaker.already_using").withStyle(ChatFormatting.RED), true);
            return false;
        }
        SREGameTimeComponent gameTime = SREGameTimeComponent.KEY.get(player.level());
        long currentTime = gameTime.getTime();
        if (currentTime <= MIN_GAME_TIME_TICKS) {
            player.displayClientMessage(Component.translatable("message.noellesroles.clockmaker.min_time_reached").withStyle(ChatFormatting.RED), true);
            return false;
        }
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
        if (shopComponent.balance < SKILL_COST) {
            player.displayClientMessage(Component.translatable("message.noellesroles.clockmaker.insufficient_funds", SKILL_COST).withStyle(ChatFormatting.RED), true);
            return false;
        }
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        shopComponent.mutateBalance(-SKILL_COST, LedgerCategory.ROLE_SKILL_COST,
                org.agmas.noellesroles.Noellesroles.id("skill"), null);
        executeTimeReduction();
        this.isUsingSkill = true;
        this.skillLockTicks = SKILL_LOCK_TICKS;
        this.sync();
        return true;
    }
    private void executeTimeReduction() {
        Level level = player.level();
        SREGameTimeComponent gameTime = SREGameTimeComponent.KEY.get(level);
        long currentTime = gameTime.getTime();
        long newTime = Math.max(MIN_GAME_TIME_TICKS, currentTime - TIME_REDUCTION_TICKS);
        int actualReducedTicks = (int) Math.max(0L, currentTime - newTime);
        gameTime.setTime((int) newTime);
        if (level instanceof ServerLevel serverLevel) {
            long currentDayTime = serverLevel.getDayTime();
            serverLevel.setDayTime(currentDayTime + WORLD_TIME_BOOST_TICKS);
            if (actualReducedTicks > 0) {
                accelerateAllCooldowns(serverLevel, actualReducedTicks);
            }
        }
        level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 1.0F, 1.5F);
        if (player instanceof ServerPlayer serverPlayer) {
            long reducedSeconds = actualReducedTicks / 20;
            long newTimeSeconds = newTime / 20;
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.clockmaker.time_reduced",
                            reducedSeconds, newTimeSeconds / 60, newTimeSeconds % 60)
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
        }
        this.sync();
    }
    private void accelerateAllCooldowns(ServerLevel serverLevel, int reduceTicks) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        long currentGameTick = serverLevel.getGameTime();
        for (ServerPlayer target : serverLevel.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(target) || target.hasEffect(ModEffects.SAFE_TIME)) {
                continue;
            }
            SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.getNullable(target);
            if (ability != null) {
                boolean abilityDirty = false;
                if (ability.cooldown > 0) {
                    ability.cooldown = Math.max(0, ability.cooldown - reduceTicks);
                    abilityDirty = true;
                }
                var role = gameWorld.getRole(target);
                if (role != null) {
                    for (RoleSkill.Definition def : RoleSkill.getDefinitions(role)) {
                        SREAbilityPlayerComponent.SkillState state = ability.getSkillState(def.id());
                        if (state.cooldown > 0) {
                            state.cooldown = Math.max(0, state.cooldown - reduceTicks);
                            abilityDirty = true;
                        }
                    }
                }
                if (abilityDirty) {
                    ability.sync();
                }
            }
            reduceRoleSpecificCooldowns(target, reduceTicks, currentGameTick);
            reduceItemCooldowns(target, reduceTicks);
        }
    }
    private static void reduceRoleSpecificCooldowns(ServerPlayer target, int reduceTicks, long currentGameTick) {
        SingerPlayerComponent singer = SingerPlayerComponent.KEY.getNullable(target);
        if (singer != null && singer.abilityCooldown > 0) {
            singer.abilityCooldown = Math.max(0, singer.abilityCooldown - reduceTicks);
            singer.sync();
        }
        SuperStarPlayerComponent star = SuperStarPlayerComponent.KEY.getNullable(target);
        if (star != null && star.abilityCooldown > 0) {
            star.abilityCooldown = Math.max(0, star.abilityCooldown - reduceTicks);
            star.sync();
        }
        BoxerPlayerComponent boxer = BoxerPlayerComponent.KEY.getNullable(target);
        if (boxer != null && boxer.cooldown > 0) {
            boxer.cooldown = Math.max(0, boxer.cooldown - reduceTicks);
            boxer.sync();
        }
        PsychologistPlayerComponent psychologist = PsychologistPlayerComponent.KEY.getNullable(target);
        if (psychologist != null && psychologist.cooldown > 0) {
            psychologist.cooldown = Math.max(0, psychologist.cooldown - reduceTicks);
            psychologist.sync();
        }
        BuilderPlayerComponent builder = BuilderPlayerComponent.KEY.getNullable(target);
        if (builder != null && builder.cooldown > 0) {
            builder.cooldown = Math.max(0, builder.cooldown - reduceTicks);
            builder.sync();
        }
        GhostPlayerComponent ghost = GhostPlayerComponent.KEY.getNullable(target);
        if (ghost != null && ghost.cooldown > 0) {
            ghost.cooldown = Math.max(0, ghost.cooldown - reduceTicks);
            ghost.sync();
        }
        MorticianPlayerComponent mortician = MorticianPlayerComponent.KEY.getNullable(target);
        if (mortician != null && mortician.cooldown > 0) {
            mortician.cooldown = Math.max(0, mortician.cooldown - reduceTicks);
            mortician.sync();
        }
        FoolPlayerComponent fool = FoolPlayerComponent.KEY.getNullable(target);
        if (fool != null) {
            boolean foolDirty = false;
            if (fool.tarotCooldownEndTick > currentGameTick) {
                fool.tarotCooldownEndTick = Math.max(currentGameTick, fool.tarotCooldownEndTick - reduceTicks);
                foolDirty = true;
            }
            if (fool.cloakCooldownEndTick > currentGameTick) {
                fool.cloakCooldownEndTick = Math.max(currentGameTick, fool.cloakCooldownEndTick - reduceTicks);
                foolDirty = true;
            }
            if (foolDirty) {
                fool.sync();
            }
        }
        AdventurerPlayerComponent adventurer = AdventurerPlayerComponent.KEY.getNullable(target);
        if (adventurer != null && adventurer.waypointCooldown > 0) {
            adventurer.waypointCooldown = Math.max(0, adventurer.waypointCooldown - reduceTicks);
            adventurer.sync();
        }
        AthletePlayerComponent athlete = AthletePlayerComponent.KEY.getNullable(target);
        if (athlete != null && athlete.cooldown > 0) {
            athlete.cooldown = Math.max(0, athlete.cooldown - reduceTicks);
            athlete.sync();
        }
        CakeMakerComponent cakeMaker = CakeMakerComponent.KEY.getNullable(target);
        if (cakeMaker != null && cakeMaker.cooldown > 0) {
            cakeMaker.cooldown = Math.max(0, cakeMaker.cooldown - reduceTicks);
            cakeMaker.sync();
        }
        AgentPlayerComponent detective = AgentPlayerComponent.KEY.getNullable(target);
        if (detective != null && detective.cooldown > 0) {
            detective.cooldown = Math.max(0, detective.cooldown - reduceTicks);
            detective.sync();
        }
        GreatDetectivePlayerComponent greatDetective = GreatDetectivePlayerComponent.KEY.getNullable(target);
        if (greatDetective != null && greatDetective.cooldown > currentGameTick) {
            greatDetective.cooldown = Math.max(currentGameTick, greatDetective.cooldown - reduceTicks);
            greatDetective.sync();
        }
        MonitorPlayerComponent monitor = MonitorPlayerComponent.KEY.getNullable(target);
        if (monitor != null && monitor.cooldown > 0) {
            monitor.cooldown = Math.max(0, monitor.cooldown - reduceTicks);
            monitor.sync();
        }
        NoiseMakerPlayerComponent noiseMaker = NoiseMakerPlayerComponent.KEY.getNullable(target);
        if (noiseMaker != null && noiseMaker.cooldown > 0) {
            noiseMaker.cooldown = Math.max(0, noiseMaker.cooldown - reduceTicks);
            noiseMaker.sync();
        }
        ReturnTravelerPlayerComponent returnTraveler = ReturnTravelerPlayerComponent.KEY.getNullable(target);
        if (returnTraveler != null && returnTraveler.oldFerryCooldown > 0) {
            returnTraveler.oldFerryCooldown = Math.max(0, returnTraveler.oldFerryCooldown - reduceTicks);
            returnTraveler.sync();
        }
        SaltedFishPlayerComponent saltedFish = SaltedFishPlayerComponent.KEY.getNullable(target);
        if (saltedFish != null && saltedFish.cooldownTicks > 0) {
            saltedFish.cooldownTicks = Math.max(0, saltedFish.cooldownTicks - reduceTicks);
            saltedFish.sync();
        }
        HoanMeirinRoleData hoanMeirin = RoleData.getNullable(HoanMeirinRoleData.class, target);
        if (hoanMeirin != null && hoanMeirin.cooldown > 0) {
            hoanMeirin.setCooldown(Math.max(0, hoanMeirin.cooldown - reduceTicks));
        }
        PuppeteerPlayerComponent puppeteer = PuppeteerPlayerComponent.KEY.getNullable(target);
        if (puppeteer != null && puppeteer.abilityCooldown > 0) {
            puppeteer.abilityCooldown = Math.max(0, puppeteer.abilityCooldown - reduceTicks);
            puppeteer.sync();
        }
        NinjaPlayerComponent ninja = NinjaPlayerComponent.KEY.getNullable(target);
        if (ninja != null && ninja.cooldown > 0) {
            ninja.cooldown = Math.max(0, ninja.cooldown - reduceTicks);
            ninja.sync();
        }
        InsaneKillerPlayerComponent insaneKiller = InsaneKillerPlayerComponent.KEY.getNullable(target);
        if (insaneKiller != null && insaneKiller.cooldown > 0) {
            insaneKiller.cooldown = Math.max(0, insaneKiller.cooldown - reduceTicks);
            insaneKiller.sync();
        }
        StalkerPlayerComponent stalker = StalkerPlayerComponent.KEY.getNullable(target);
        if (stalker != null && stalker.dashCooldown > 0) {
            stalker.dashCooldown = Math.max(0, stalker.dashCooldown - reduceTicks);
            stalker.sync();
        }
        TrapperPlayerComponent trapper = TrapperPlayerComponent.KEY.getNullable(target);
        if (trapper != null) {
            boolean trapperDirty = false;
            if (trapper.tripwireCooldownTicks > 0) {
                trapper.tripwireCooldownTicks = Math.max(0, trapper.tripwireCooldownTicks - reduceTicks);
                trapperDirty = true;
            }
            if (trapper.mudCooldownTicks > 0) {
                trapper.mudCooldownTicks = Math.max(0, trapper.mudCooldownTicks - reduceTicks);
                trapperDirty = true;
            }
            if (trapper.netGunCooldownTicks > 0) {
                trapper.netGunCooldownTicks = Math.max(0, trapper.netGunCooldownTicks - reduceTicks);
                trapperDirty = true;
            }
            if (trapperDirty) {
                trapper.sync();
            }
        }
        WraithAssassinPlayerComponent wraith = WraithAssassinPlayerComponent.KEY.getNullable(target);
        if (wraith != null && wraith.drainCooldownTicks > 0) {
            wraith.drainCooldownTicks = Math.max(0, wraith.drainCooldownTicks - reduceTicks);
            wraith.sync();
        }
        CuckooPlayerComponent cuckoo = CuckooPlayerComponent.KEY.getNullable(target);
        if (cuckoo != null && cuckoo.placeCooldown > 0) {
            cuckoo.placeCooldown = Math.max(0, cuckoo.placeCooldown - reduceTicks);
            cuckoo.sync();
        }
    }
    private static void reduceItemCooldowns(ServerPlayer target, int reduceTicks) {
        ItemCooldowns itemCooldowns = target.getCooldowns();
        if (itemCooldowns.cooldowns.isEmpty()) {
            return;
        }
        List<Map.Entry<Item, Integer>> updated = new ArrayList<>();
        for (Map.Entry<Item, ItemCooldowns.CooldownInstance> entry : itemCooldowns.cooldowns.entrySet()) {
            int remaining = entry.getValue().endTime - itemCooldowns.tickCount;
            if (remaining > 0) {
                updated.add(Map.entry(entry.getKey(), Math.max(0, remaining - reduceTicks)));
            }
        }
        for (Map.Entry<Item, Integer> entry : updated) {
            if (entry.getValue() <= 0) {
                itemCooldowns.removeCooldown(entry.getKey());
            } else {
                itemCooldowns.addCooldown(entry.getKey(), entry.getValue());
            }
        }
    }
    public long getCurrentGameTimeSeconds() {
        SREGameTimeComponent gameTime = SREGameTimeComponent.KEY.get(player.level());
        return gameTime.getTime() / 20;
    }
    public boolean canUseSkill() {
        if (isUsingSkill) { return false; }
        SREGameTimeComponent gameTime = SREGameTimeComponent.KEY.get(player.level());
        if (gameTime.getTime() <= MIN_GAME_TIME_TICKS) { return false; }
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
        return shopComponent.balance >= SKILL_COST;
    }
    public void sync() { ModComponents.CLOCKMAKER.sync(this.player); }
    @Override public void serverTick() {
        if (this.skillLockTicks > 0) {
            this.skillLockTicks--;
            if (this.skillLockTicks == 0) {
                this.isUsingSkill = false;
                this.sync();
            }
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRole(player, org.agmas.noellesroles.role.ModRoles.CLOCKMAKER)) {
            if (this.isUsingSkill || this.skillLockTicks > 0) {
                this.isUsingSkill = false;
                this.skillLockTicks = 0;
                this.sync();
            }
            return;
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("isUsingSkill", this.isUsingSkill);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.isUsingSkill = tag.contains("isUsingSkill") && tag.getBoolean("isUsingSkill");
        if (!this.isUsingSkill) { this.skillLockTicks = 0; }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("skillLockTicks", this.skillLockTicks);
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.skillLockTicks = Math.max(0, tag.getInt("skillLockTicks"));
    }
}

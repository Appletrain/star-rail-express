// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.gambler;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.SREGamblerGameMode;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.ArrayList;
import java.util.Collections;
public class GamblerHandler {
    public static void register() {
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
            if (!gameWorldComponent.isRunning() || !GameUtils.isPlayerAliveAndSurvival(victim)) {
                return true;
            }
            if (gameWorldComponent.isRole(victim, ModRoles.GAMBLER)) {
                if (!(victim instanceof ServerPlayer player)) return onGamblerDeath(victim, killer, deathReason);
                var observers = PlayerEliminationEvents.GAMBLER_DECISION.invoker();
                observers.before(player, deathReason);
                boolean died = onGamblerDeath(victim, killer, deathReason);
                observers.after(player, died);
                return died;
            }
            return true;
        });
        ModdedRoleRemoved.EVENT.register((player, oldRole) -> {
            if (oldRole != null && oldRole.equals(ModRoles.GAMBLER)) {
                SREGamblerGameMode.clearStarterRevolvers(player);
            }
        });
    }
    private static boolean onGamblerDeath(Player victim, Player killer, ResourceLocation identifier) {
        if (identifier != null && (identifier.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN)
                || identifier.equals(GameConstants.DeathReasons.DISCONNECT)
                || identifier.equals(GameConstants.DeathReasons.DEATH_AFK))) {
            return true;
        }
        if (killer == null)
            return true;
        if (!(victim instanceof ServerPlayer serverPlayer))
            return true;
        if (!SREGameWorldComponent.KEY.get(victim.level()).isSkillAvailable) { return true; }
        GamblerPlayerComponent gamblerPlayerComponent = GamblerPlayerComponent.KEY.get(serverPlayer);
        if (gamblerPlayerComponent.usedAbility) { return true; }
        SREGamblerGameMode.clearStarterRevolvers(serverPlayer);
        RoleUtils.dropAndClearAllSatisfiedItems(serverPlayer, TMMItemTags.GUNS);
        int chance = serverPlayer.getRandom().nextInt(100);
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        serverPlayer.level().players().forEach(player -> {
                    player.playNotifySound(NRSounds.GAMBER_DEATH, SoundSource.PLAYERS, 0.5F, 1.3F);
                    player.playNotifySound(SoundEvents.BAT_HURT, SoundSource.PLAYERS, 0.5F, 1.3F);
                });
        if (chance < 33) {
            gamblerPlayerComponent.usedAbility = true;
            gamblerPlayerComponent.sync();
            return true;
        } else if (chance < 66) {
            gamblerPlayerComponent.usedAbility = true;
            gamblerPlayerComponent.sync();
            ArrayList<SRERole> vigilanteRoles = new ArrayList<>();
            for (SRERole role : Noellesroles.getEnableAndAvailableRoles(true)) {
                if (role.isVigilanteTeam() && !HarpyModLoaderConfig.HANDLER.instance().getDisabled()
                        .contains(role.identifier().getPath())) { vigilanteRoles.add(role); }
            }
            if (vigilanteRoles.isEmpty()) { vigilanteRoles.add(ModRoles.SHERIFF); }
            Collections.shuffle(vigilanteRoles);
            SRERole selectedRole = vigilanteRoles.get(0);
            RoleUtils.changeRole(serverPlayer, selectedRole);
            RoleUtils.sendWelcomeAnnouncement(serverPlayer);
            teleport(serverPlayer);
            return false;
        } else if (chance < 99) {
            gamblerPlayerComponent.usedAbility = true;
            gamblerPlayerComponent.sync();
            ArrayList<SRERole> shuffledKillerRoles = new ArrayList<>(Noellesroles.getEnableKillerRoles());
            if (shuffledKillerRoles.isEmpty())
                shuffledKillerRoles.add(TMMRoles.KILLER);
            Collections.shuffle(shuffledKillerRoles);
            final var first = shuffledKillerRoles.getFirst();
            RoleUtils.changeRole(serverPlayer, first);
            RoleUtils.sendWelcomeAnnouncement(serverPlayer);
            SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(serverPlayer);
            playerShopComponent.replaceBalance(150, LedgerCategory.MODIFIER_EFFECT);
            teleport(serverPlayer);
            return false;
        } else {
            gamblerPlayerComponent.usedAbility = true;
            gamblerPlayerComponent.sync();
            triggerOnePercentMiracle(serverPlayer.serverLevel(), serverPlayer);
            return false;
        }
    }
    private static void teleport(Player player) {
        Integer room = GameUtils.roomToPlayer.get(player.getUUID());
        if (room == null) { return; }
        AreasWorldComponent areas = AreasWorldComponent.KEY.getNullable(player.level());
        if (areas == null) { return; }
        Vec3 pos = GameUtils.getSpawnPos(areas, room);
        if (pos != null) { player.teleportTo(pos.x(), pos.y() + 1, pos.z()); }
    }
    public static void triggerOnePercentMiracle(ServerLevel serverWorld, Player victim) {
        Vec3 victimPos = victim.position();
        for (int i = 0; i < 15; i++) {
            double offsetX = (serverWorld.random.nextDouble() - 0.5) * 15;
            double offsetZ = (serverWorld.random.nextDouble() - 0.5) * 15;
            spawnLightning(serverWorld, victimPos.add(offsetX, 0, offsetZ));
        }
        if (serverWorld.getServer() != null) {
            for (int i = 0; i < 5; i++) {
                serverWorld.getServer().execute(() -> {
                    double offsetX = (serverWorld.random.nextDouble() - 0.5) * 8;
                    double offsetZ = (serverWorld.random.nextDouble() - 0.5) * 8;
                    spawnLightning(serverWorld, victimPos.add(offsetX, 0, offsetZ));
                });
            }
        }
        serverWorld.players().forEach(player -> {
            if (GameUtils.isPlayerAliveAndSurvival(player) && player.distanceToSqr(victimPos) < 100) {
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120, 1, false, false));
                player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0, false, false));
                player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100, 1, false, false));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2, false, false));
            }
        });
        serverWorld.setWeatherParameters(0, 400, true, true);
        Component message = Component.translatable("message.noellesroles.gambler.miracle");
        serverWorld.players().forEach(player -> {
            player.displayClientMessage(message, true);
            BroadcastCommand.BroadcastMessage(player, message);
        });
        for (net.minecraft.server.level.ServerPlayer serverPlayer : serverWorld.players()) {
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(serverPlayer,
                    new org.agmas.noellesroles.packet.GamblerMiracleS2CPacket(victimPos));
        }
        RoleUtils.customWinnerWin(serverWorld, GameUtils.WinStatus.GAMBLER, ModRoles.GAMBLER.identifier().toString(), null);
    }
    private static void spawnLightning(ServerLevel level, Vec3 pos) {
        LightningBolt lightning = EntityType.LIGHTNING_BOLT.create(level);
        if (lightning == null) { return; }
        lightning.setVisualOnly(true);
        lightning.moveTo(pos.x(), pos.y(), pos.z());
        level.addFreshEntity(lightning);
    }
}

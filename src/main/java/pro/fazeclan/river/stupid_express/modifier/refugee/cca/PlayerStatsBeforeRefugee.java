// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.modifier.refugee.cca;

import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import io.wifi.starrailexpress.contract.match.MatchCheckpointApi;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import java.util.UUID;
import java.util.function.Consumer;
public record PlayerStatsBeforeRefugee(Vec3 pos, int money, ListTag inventory, Vec2 rotation, boolean isAlive,
        float mood, int shieldAmount, @Nullable UUID voodooTarget) {
    public PlayerStatsBeforeRefugee(Vec3 pos, int money, ListTag inventory, Vec2 rotation, boolean isAlive,
            float mood, int shieldAmount) {
        this(pos, money, inventory, rotation, isAlive, mood, shieldAmount, null);
    }
    public static Consumer<ServerPlayer> beforeLoadFunc = null;
    public static void RegisterDeathEvent() {
        (OnPlayerDeath.EVENT).register((victim, deathReason) -> {
            var level = victim.level();
            var worldModifierComponent = WorldModifierComponent.KEY.get(level);
            if (worldModifierComponent.isModifier(victim.getUUID(), SEModifiers.REFUGEE)) {
                var refugeeComponent = RefugeeComponent.KEY.get(level);
                Vec3 pos = GameUtils.getSpawnPos(AreasWorldComponent.KEY.get(level),
                        GameUtils.roomToPlayer.get(victim.getUUID()));
                if (pos != null) {
                    refugeeComponent.addPendingRevival(victim.getUUID(), pos.x(), pos.y() + 1, pos.z());
                } else { refugeeComponent.addPendingRevival(victim.getUUID(), victim.getX(), victim.getY(), victim.getZ()); }
            }
        });
    }
    public static void LoadToPlayer(ServerPlayer player, PlayerStatsBeforeRefugee playerStats, SRERole role,
            RefugeeComponent refugeeComponent, WorldModifierComponent worldModifierComponent) {
        if (playerStats == null)
            return;
        if (!playerStats.isAlive())
            return;
        PlayerEliminationEvents.BEFORE_REVIVE.invoker().revive(player);
        if (beforeLoadFunc != null) { beforeLoadFunc.accept(player); }
        MatchCheckpointApi.clearPlayerTransientSlots(player);
        player.getInventory().clearContent();
        player.getInventory().load(playerStats.inventory());
        if (!SREGameWorldComponent.KEY.get(player.level()).isRole(player, BounsRoles.BASEBALL_PLAYER)) {
            RoleUtils.clearAllSatisfiedItems(player, TMMItems.BAT);
        }
        player.setSwimming(false);
        player.stopRiding();
        player.stopFallFlying();
        player.stopSleeping();
        player.stopUsingItem();
        player.setShiftKeyDown(false);
        player.setCamera(player);
        player.clearFire();
        SREArmorPlayerComponent bartenderPlayerComponent = SREArmorPlayerComponent.KEY.get(player);
        player.teleportTo(playerStats.pos().x, playerStats.pos().y, playerStats.pos().z);
        player.setPos(playerStats.pos());
        bartenderPlayerComponent.armor = playerStats.shieldAmount;
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            SRE.REPLAY_MANAGER.recordPlayerRevival(player.getUUID(), role);
            player.setGameMode(GameType.ADVENTURE);
        }
        player.addEffect(ModEffects.of(ModEffects.SAFE_TIME, 20, 0, true, false, true));
        player.teleportTo(playerStats.pos().x, playerStats.pos().y, playerStats.pos().z);
        player.setPos(playerStats.pos());
        player.setXRot(playerStats.rotation().x);
        player.setYRot(playerStats.rotation().y);
        TrainVoicePlugin.resetPlayer(player.getUUID());
        var shopComponent = SREPlayerShopComponent.KEY.get(player);
        var moodComponent = SREPlayerMoodComponent.KEY.get(player);
        // Balance ledger is already rolled back by MatchCheckpointEvents.RESTORED; restore directly without a spurious delta.
        shopComponent.balance = playerStats.money();
        shopComponent.sync();
        moodComponent.setMood(playerStats.mood());
        moodComponent.sync();
        if (playerStats.voodooTarget() != null) {
            VoodooPlayerComponent voodoo = VoodooPlayerComponent.KEY.getNullable(player);
            if (voodoo != null) {
                voodoo.setTarget(playerStats.voodooTarget());
            }
        }
        PlayerEliminationEvents.AFTER_REVIVE.invoker().revive(player);
    }
    public static PlayerStatsBeforeRefugee SaveFromPlayer(ServerPlayer player, boolean isAlive) {
        var inventory = player.getInventory();
        ListTag listTag = new ListTag();
        inventory.save(listTag);
        var shopComponent = SREPlayerShopComponent.KEY.get(player);
        var moodComponent = SREPlayerMoodComponent.KEY.get(player);
        int armorAmount = SREArmorPlayerComponent.KEY.get(player).getArmor();
        Vec3 pos = player.position();
        Level level = player.level();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        var puppeteerBodyEntities = level.getEntitiesOfClass(PuppeteerBodyEntity.class, areas.getPlayArea());
        for (PuppeteerBodyEntity puppeteerBodyEntity : puppeteerBodyEntities) {
            if (puppeteerBodyEntity.getOwner() == player) {
                pos = puppeteerBodyEntity.position();
                break;
            }
        }
        VoodooPlayerComponent voodoo = VoodooPlayerComponent.KEY.getNullable(player);
        UUID voodooTarget = voodoo == null ? null : (voodoo.target != null ? voodoo.target : player.getUUID());
        var playerStats = new PlayerStatsBeforeRefugee(pos, shopComponent.balance, listTag.copy(), player.getRotationVector(),
                isAlive, moodComponent.getMood(), armorAmount, voodooTarget);
        return playerStats;
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.gambler;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.SREGamblerGameMode;
import io.wifi.starrailexpress.util.Scheduler;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.ArrayList;
import java.util.List;
import static io.wifi.starrailexpress.game.GameUtils.getSpawnPos;
import static io.wifi.starrailexpress.game.GameUtils.roomToPlayer;
public class GamblerRole extends SRERole {
    public GamblerRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }
    @Override public void onFinishQuest(Player player, String quest) {
        if (player.level().isClientSide())
            return;
        GamblerPlayerComponent.KEY.get(player).drawNewRole();
    }
    @Override public List<ShopEntry> getShopEntries() {
        List<ShopEntry> entries = new ArrayList<>();
        entries.add(new ShopEntry(ModItems.ONCE_REVOLVER.getDefaultInstance(), 500, ShopEntry.Type.WEAPON));
        return entries;
    }
    @Override public boolean onUseGun(Player player) {
        ItemStack mainHand = player.getMainHandItem();
        boolean isModeStarter = SREGamblerGameMode.isStarterRevolver(mainHand);
        if (!player.isShiftKeyDown()) {
            // Gambler Mode's starter one-shot revolver allows both direct shooting and sneak-transform.
            return isModeStarter;
        }
        if (player.level().isClientSide())
            return false;
        if (!(player instanceof ServerPlayer sp))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.GAMBLER)
                || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            return false;
        }
        GamblerPlayerComponent gamblerPlayerComponent = GamblerPlayerComponent.KEY.get(sp);
        if (gamblerPlayerComponent.usedAbility || gamblerPlayerComponent.selectedRole == null) {
            return false;
        }
        var catalog = io.wifi.starrailexpress.api.RoleCatalog.active();
        ResourceLocation canonicalId = catalog.canonicalizeRoleId(gamblerPlayerComponent.selectedRole);
        var rawRole = RoleUtils.getRole(canonicalId != null ? canonicalId : gamblerPlayerComponent.selectedRole);
        if (rawRole == null) { return false; }
        var role = catalog.resolveOrOriginal(rawRole);
        gamblerPlayerComponent.usedAbility = true;
        gamblerPlayerComponent.sync();
        ConfigWorldComponent.onPlayerUsedSkill(sp);
        SREGamblerGameMode.clearStarterRevolvers(sp);
        if (sp.getMainHandItem().is(ModItems.ONCE_REVOLVER)) {
            sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        if (sp.hasEffect(ModEffects.SAFE_TIME)) { sp.removeEffect(ModEffects.SAFE_TIME); }
        RoleUtils.dropAndClearAllGuns(sp);
        SRE.REPLAY_MANAGER.recordPlayerKill(null, sp.getUUID(), Noellesroles.id("gamble_self_kill"));
        teleport(sp);
        Scheduler.schedule(() -> {
            if (sp.isRemoved() || !GameUtils.isPlayerAliveAndSurvival(sp)) { return; }
            SREGameWorldComponent currentWorld = SREGameWorldComponent.KEY.get(sp.level());
            if (currentWorld == null || !currentWorld.isRunning() || !currentWorld.isRole(sp, ModRoles.GAMBLER)) {
                return;
            }
            RoleUtils.changeRole(sp, role);
            if (role.canUseKiller()) {
                SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(sp);
                if (playerShopComponent.balance < 100)
                    playerShopComponent.replaceBalance(100, LedgerCategory.MODIFIER_EFFECT);
            }
            RoleUtils.sendWelcomeAnnouncement(sp);
        }, 1);
        sp.level().players().forEach(p -> {
                    p.playNotifySound(NRSounds.GAMBER_DEATH, SoundSource.PLAYERS, 0.5F, 1.3F);
                    p.playNotifySound(SoundEvents.BAT_HURT, SoundSource.PLAYERS, 0.5F, 1.3F);
                });
        return false;
    }
    private static void teleport(Player player) {
        Integer room = roomToPlayer.get(player.getUUID());
        if (room == null) { return; }
        AreasWorldComponent areas = AreasWorldComponent.KEY.getNullable(player.level());
        if (areas == null) { return; }
        Vec3 pos = getSpawnPos(areas, room);
        if (pos != null) { player.teleportTo(pos.x(), pos.y() + 1, pos.z()); }
    }
}

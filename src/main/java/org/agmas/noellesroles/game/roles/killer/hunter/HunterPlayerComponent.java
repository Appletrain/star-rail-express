// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.hunter;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
public class HunterPlayerComponent implements RoleComponent {
    private final Player player;
    public int killCount = 0;
    private static final int KILLS_PER_BONUS = 3;
    public static final int BOW_COOLDOWN_TICKS = 100;
    static {
        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim == null || killer == null || victim == killer || victim.level().isClientSide())
                return;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(victim.level());
            if (!gameWorld.isRunning() || !gameWorld.isRole(killer, ModRoles.HUNTER)
                    || !GameUtils.isPlayerAliveAndSurvival(killer)) {
                return;
            }
            ModComponents.HUNTER.get(killer).recordKill();
        });
    }
    public HunterPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return this.player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    public void sync() { ModComponents.HUNTER.sync(this.player); }
    @Override public void init() {
        this.killCount = 0;
        if (this.player instanceof ServerPlayer sp) {
            sp.getCooldowns().removeCooldown(Items.BOW);
        }
        sync();
    }
    @Override public void clear() { init(); }
    public void onKill() {
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
        player.getCooldowns().addCooldown(Items.BOW, BOW_COOLDOWN_TICKS);
    }
    public void recordKill() {
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
        killCount++;
        sync();
        if (killCount % KILLS_PER_BONUS == 0) { givePoisonArrow(); }
    }
    private void givePoisonArrow() {
        ItemStack poisonArrow = Items.TIPPED_ARROW.getDefaultInstance();
        poisonArrow.set(DataComponents.ITEM_NAME, Component.translatable("item.poison_arrow.name"));
        poisonArrow.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.POISON));
        poisonArrow.set(DataComponents.MAX_STACK_SIZE, 1);
        RoleUtils.giveOrDropItem(player, poisonArrow);
        if (player instanceof ServerPlayer sp) {
            sp.sendSystemMessage(Component.translatable("message.noellesroles.hunter.bonus_arrow"), true);
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("killCount", this.killCount);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.killCount = tag.contains("killCount") ? tag.getInt("killCount") : 0;
    }
}

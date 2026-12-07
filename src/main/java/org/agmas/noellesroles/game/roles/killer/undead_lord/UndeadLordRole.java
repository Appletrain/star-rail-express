// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.undead_lord;
import io.wifi.starrailexpress.api.EggRole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.jetbrains.annotations.NotNull;
import java.util.ArrayList;
import java.util.List;
public class UndeadLordRole extends EggRole {
    public UndeadLordRole(ResourceLocation identifier, int color, boolean isInnocent,
            boolean canUseKiller, MoodType moodType, int maxSprintTime, boolean hideScoreboard) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, hideScoreboard);
    }
    private static NoellesRolesConfig config() { return NoellesRolesConfig.HANDLER.instance(); }
    @Override public List<ShopEntry> getShopEntries() {
        List<ShopEntry> entries = new ArrayList<>();
        entries.add(new ShopEntry(org.agmas.noellesroles.init.ModItems.BONE_STAFF.getDefaultInstance(),
                config().undeadLordBoneStaffPrice, ShopEntry.Type.WEAPON));
        entries.add(effectEntry(Items.FERMENTED_SPIDER_EYE, 120, "plague_fog", comp -> {
            comp.releasePlagueFog(config().undeadLordFogSeconds * 20);
        }));
        entries.add(conditionalEffectEntry(Items.WITHER_SKELETON_SKULL, config().undeadLordCharmPrice, "summon_charm", comp ->
                comp.trySummonCharm(2, config().undeadLordCharmLifetimeSeconds * 20)));
        entries.add(effectEntry(Items.BLAZE_POWDER, 100, "infection_amp", comp -> {
            comp.startInfectionAmp(config().undeadLordAmpSeconds * 20);
        }));
        entries.add(new ShopEntry(TMMItems.CROWBAR.getDefaultInstance(), 100, dev.doctor4t.wathe.util.ShopEntry.Type.TOOL));
        return entries;
    }
    private ShopEntry effectEntry(net.minecraft.world.item.Item icon, int price, String nameKey,
            java.util.function.Consumer<UndeadLordPlayerComponent> effect) {
        return conditionalEffectEntry(icon, price, nameKey, comp -> {
            effect.accept(comp);
            return true;
        });
    }
    private ShopEntry conditionalEffectEntry(net.minecraft.world.item.Item icon, int price, String nameKey,
            java.util.function.Predicate<UndeadLordPlayerComponent> effect) {
        ItemStack stack = new ItemStack(icon);
        stack.set(DataComponents.CUSTOM_NAME, Component.translatable("shop.noellesroles.undead_lord." + nameKey));
        stack.set(DataComponents.LORE, new ItemLore(
                List.of(Component.translatable("shop.noellesroles.undead_lord." + nameKey + ".desc")
                        .withStyle(ChatFormatting.GRAY))));
        return new ShopEntry(stack, price, ShopEntry.Type.TOOL) {
            @Override public boolean onBuy(@NotNull Player player) {
                if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
                SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
                if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                        || !gameWorldComponent.isRole(player, UndeadLordRole.this)
                        || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) { return false; }
                UndeadLordPlayerComponent comp = UndeadLordPlayerComponent.KEY.getNullable(serverPlayer);
                if (comp == null) { return false; }
                if (!effect.test(comp)) { return false; }
                player.level().playSound(null, player.blockPosition(), SoundEvents.SOUL_ESCAPE.value(),
                        SoundSource.PLAYERS, 0.8f, 0.8f);
                player.displayClientMessage(Component.translatable("message.noellesroles.undead_lord.shop_used")
                                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                return true;
            }
        };
    }
}

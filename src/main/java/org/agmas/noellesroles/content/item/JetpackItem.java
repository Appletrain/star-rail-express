// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
public class JetpackItem extends ArmorItem {
    public static final int MAX_DURABILITY = 60;
    private static final int LEVITATION_DURATION = 20 * 60 * 10;
    private static final Map<UUID, Boolean> wasSneaking = new HashMap<>();
    private static final Map<UUID, Boolean> wasWearingJetpack = new HashMap<>();
    public JetpackItem(Holder<ArmorMaterial> holder, Type type, Properties properties) { super(holder, type, properties); }
    @Override public Holder<SoundEvent> getEquipSound() { return SoundEvents.ARMOR_EQUIP_IRON; }
    @Override public ItemStack getDefaultInstance() {
        ItemStack stack = super.getDefaultInstance();
        stack.setDamageValue(0);
        return stack;
    }
    private static boolean isPilot(Player player) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(player.level());
        if (gameWorld == null) { return false; }
        return gameWorld.isRole(player, ModRoles.PILOT);
    }
    private static boolean isShadowFalcon(Player player) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(player.level());
        if (gameWorld == null) { return false; }
        return gameWorld.isRole(player, ModRoles.SHADOW_FALCON);
    }
    private static boolean isKillerTeam(Player player) {
        if (isShadowFalcon(player)) return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(player.level());
        if (gameWorld == null) return false;
        var role = gameWorld.getRole(player);
        return role != null && role.isKillerTeam();
    }
    public static void tickJetpackEffect(Player player) {
        if (player == null) { return; }
        if (player.isSpectator() || !player.isAlive()) {
            wasSneaking.remove(player.getUUID());
            wasWearingJetpack.remove(player.getUUID());
            return;
        }
        ItemStack chestplate = player.getInventory().getArmor(2);
        boolean isWearingJetpack = chestplate.is(ModItems.JETPACK);
        if (!isWearingJetpack) {
            boolean prevWearing = wasWearingJetpack.getOrDefault(player.getUUID(), false);
            if (prevWearing) {
                if (player.hasEffect(MobEffects.LEVITATION)) {
                    MobEffectInstance levitation = player.getEffect(MobEffects.LEVITATION);
                    if (levitation != null && levitation.getDuration() > 100) { player.removeEffect(MobEffects.LEVITATION); }
                }
            }
            wasWearingJetpack.put(player.getUUID(), false);
            return;
        }
        wasWearingJetpack.put(player.getUUID(), true);
        if (player.isShiftKeyDown()) {
            int currentDamage = chestplate.getDamageValue();
            int remainingDurability = MAX_DURABILITY - currentDamage;
            if (remainingDurability <= 0 && !isShadowFalcon(player)) {
                if (player.hasEffect(MobEffects.LEVITATION)) { player.removeEffect(MobEffects.LEVITATION); }
                if (player instanceof ServerPlayer) { chestplate.shrink(1); }
                return;
            }
            MobEffectInstance levitation = player.getEffect(MobEffects.LEVITATION);
            if (levitation == null || levitation.getDuration() < LEVITATION_DURATION / 2) {
                if (isShadowFalcon(player)) {
                    player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, LEVITATION_DURATION, 6, false, false, true));
                } else if (isPilot(player)) {
                    player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, LEVITATION_DURATION, 4, false, false, true));
                } else if (isKillerTeam(player)) {
                    player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, LEVITATION_DURATION, 2, false, false, true));
                } else {
                    player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, LEVITATION_DURATION, 0, false, false, true));
                }
            }
            if (!player.level().isClientSide() && !isShadowFalcon(player) && player.level().getGameTime() % 20 == 0) {
                chestplate.setDamageValue(currentDamage + 1);
                if (chestplate.getDamageValue() >= MAX_DURABILITY) {
                    player.removeEffect(MobEffects.LEVITATION);
                    chestplate.shrink(1);
                    if (player instanceof ServerPlayer sp) {
                        sp.displayClientMessage(
                                net.minecraft.network.chat.Component.translatable("message.noellesroles.jetpack_broken"), true);
                    }
                }
            }
        } else {
            Boolean prevSneaking = wasSneaking.getOrDefault(player.getUUID(), false);
            if (prevSneaking) {
                if (player.hasEffect(MobEffects.LEVITATION)) {
                    MobEffectInstance levitation = player.getEffect(MobEffects.LEVITATION);
                    if (levitation != null && levitation.getDuration() > 100) { player.removeEffect(MobEffects.LEVITATION); }
                }
                wasSneaking.put(player.getUUID(), false);
            }
        }
        wasSneaking.put(player.getUUID(), player.isShiftKeyDown());
    }
}

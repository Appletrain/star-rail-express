// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init.events;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.rules.*;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.game.roles.innocence.salted_fish.SaltedFishPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import java.util.ArrayList;
import java.util.List;
public class NRRulePredicateEvents {
    public static List<Item> canThrowItems = new ArrayList<>();
    public static final int TRACK_DISTANCE = 8;
    public static void register() {
        registerOnPlayerDeath();
        registerChatHudRules();
        registerRoleVisibilityRules();
        registerCollisionRules();
        registerDropRules();
        populateCanThrowItems();
    }
    private static void registerOnPlayerDeath() {
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            SREItemUtils.clearItem(victim, ModItems.BOMB);
            var gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
            if (victim.getVehicle() instanceof WheelchairEntity we) {
                if (gameWorldComponent.isRole(victim, ModRoles.OLDMAN)) { we.discard(); }
                victim.stopRiding();
            }
        });
    }
    private static void registerChatHudRules() {
        ChatHudRules.canUseChatHud.add((role -> role.getIdentifier().equals(ModRoles.INSANE_KILLER_ID)));
    }
    private static void registerRoleVisibilityRules() {
        RoleVisibilityRules.canUseOtherPerson.add((role -> role.getIdentifier()
                .equals(io.wifi.starrailexpress.api.TMMRoles.DISCOVERY_CIVILIAN.getIdentifier())));
        RoleVisibilityRules.canUseOtherPerson.add((role -> role.getIdentifier().equals(ModRoles.INSANE_KILLER_ID)));
        RoleVisibilityRules.canUseOtherPerson.add((role -> role.getIdentifier().equals(ModRoles.MONOKUMA_ID)));
        RoleVisibilityRules.canUseOtherPerson.add((role -> role.getIdentifier().equals(ModRoles.MANIPULATOR_ID)));
    }
    private static void registerCollisionRules() {
        CollisionRules.cantCollide.add(CollisionRules.cacheable(a -> {
            SRERole role = CollisionRuntimeCache.getPlayerRole(a);
            if (role == ModRoles.INSANE_KILLER) {
                var ik = InsaneKillerPlayerComponent.KEY.getNullable(a);
                if (ik != null && ik.isActive) { return true; }
            } else if (role == ModRoles.SALTED_FISH) {
                var sf = SaltedFishPlayerComponent.KEY.getNullable(a);
                if (sf != null && sf.isActive()) { return true; }
            }
            return false;
        }));
        CollisionRules.cantCollide.add(CollisionRules.cacheable(a ->
                a.hasEffect(MobEffects.INVISIBILITY)
                        || a.hasEffect(ModEffects.SAFE_TIME)
                        || a.hasEffect(ModEffects.NO_COLLIDE)));
        CollisionRules.cantPushableBy.add(CollisionRules.cacheable(entity -> entity instanceof PuppeteerBodyEntity));
        CollisionRules.cantPushableBy.add(CollisionRules.cacheable(entity -> {
            if (entity instanceof Player player) {
                if (player.isInvisible() || player.hasEffect(MobEffects.INVISIBILITY) || player.hasEffect(ModEffects.SAFE_TIME)
                        || player.hasEffect(ModEffects.NO_COLLIDE)) { return true; }
                WorldModifierComponent modifiers = CollisionRuntimeCache.getWorldModifiers(player);
                if (modifiers != null && modifiers.isModifier(player.getUUID(), SEModifiers.FEATHER)) { return true; }
                SRERole role = CollisionRuntimeCache.getPlayerRole(player);
                if (role == ModRoles.NOSTALGIST) { return true; }
                if (role == ModRoles.SALTED_FISH) {
                    var sf = SaltedFishPlayerComponent.KEY.getNullable(player);
                    if (sf != null && sf.isActive()) { return true; }
                } else if (role == ModRoles.INSANE_KILLER) {
                    InsaneKillerPlayerComponent insaneKiller = InsaneKillerPlayerComponent.KEY.getNullable(player);
                    if (insaneKiller != null && insaneKiller.isActive) { return true; }
                }
            }
            return false;
        }));
        CollisionRules.cantPushableBy.add(CollisionRules.cacheable(
                entity -> entity instanceof io.wifi.starrailexpress.content.entity.NoteEntity));
    }
    private static void registerDropRules() {
        DropRules.canDropItem.addAll(List.of("exposure:stacked_photographs", "exposure:album", "exposure:photograph",
                "noellesroles:mint_candies", "noellesroles:alchemist_buff_potion", "noellesroles:stalker_knife",
                "noellesroles:yinyang_sword", "noellesroles:stalker_knife_offhand", "noellesroles:pill",
                "noellesroles:pocket_watch", "noellesroles:throwing_knife", "supplementaries:key", "minecraft:emerald",
                "minecraft:glass_bottle", "noellesroles:shisiye", "noellesroles:signed_paper", "noellesroles:mercenary_contract",
                "noellesroles:diving_helmet", "noellesroles:night_vision_glasses", "noellesroles:life_and_death_shape",
                "noellesroles:noell_paperclip", "noellesroles:jetpack", "minecraft:clock", "minecraft:lantern",
                "noellesroles:passbook", "minecraft:written_book"));
    }
    private static void populateCanThrowItems() {
        BuiltInRegistries.ITEM.entrySet().stream()
                .filter(entry -> DropRules.canDropItem.contains(entry.getKey().location().toString()))
                .map(entry -> entry.getValue().getDefaultInstance().getItem()).forEach(item -> {
                    canThrowItems.add(item);
                });
    }
}

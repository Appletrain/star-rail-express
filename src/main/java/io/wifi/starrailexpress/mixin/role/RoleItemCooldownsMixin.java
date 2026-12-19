package io.wifi.starrailexpress.mixin.role;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.wifi.starrailexpress.api.registry.RolePacks;
import io.wifi.starrailexpress.contract.combat.ItemCooldownModifierApi;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ServerItemCooldowns;
import org.agmas.noellesroles.init.ModEffects;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ItemCooldowns.class)
public abstract class RoleItemCooldownsMixin {
    @WrapMethod(method = "addCooldown")
    private void sre$applyRoleCooldown(Item item, int ticks, Operation<Void> original) {
        if (ticks > 0 && (Object) this instanceof ServerItemCooldowns cooldowns
                && !ItemCooldownModifierApi.restoring() && !GameUtils.applyingSafeTimeCooldowns()
                && !cooldowns.player.hasEffect(ModEffects.SAFE_TIME)) {
            var player = cooldowns.player;
            int scaled = RolePacks.scaleCooldown(player, item, ticks);
            ticks = ItemCooldownModifierApi.AFTER_ROLE_RULES.invoker().ticks(player, item, ticks, scaled);
        }
        original.call(item, ticks);
    }
}

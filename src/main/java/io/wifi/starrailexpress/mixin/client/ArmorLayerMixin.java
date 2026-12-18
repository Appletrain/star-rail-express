package io.wifi.starrailexpress.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidArmorLayer.class)
public abstract class ArmorLayerMixin {
    @Unique
    private static final ThreadLocal<LivingEntity> sre$entity = new ThreadLocal<>();

    @WrapMethod(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V")
    private void sre$scopeEntity(PoseStack poses, MultiBufferSource buffers, int light,
            LivingEntity entity, float limbSwing, float limbSwingAmount, float partial,
            float age, float yaw, float pitch, Operation<Void> original) {
        LivingEntity previous = sre$entity.get();
        sre$entity.set(entity);
        try {
            original.call(poses, buffers, light, entity, limbSwing, limbSwingAmount, partial, age, yaw, pitch);
        } finally {
            if (previous == null) sre$entity.remove();
            else sre$entity.set(previous);
        }
    }

    @Inject(method = "setPartVisibility", at = @At("TAIL"))
    private void sre$hideArmArmor(HumanoidModel<?> model, EquipmentSlot slot, CallbackInfo ci) {
        if (slot == EquipmentSlot.CHEST
                && sre$entity.get() instanceof AbstractClientPlayer player
                && io.wifi.starrailexpress.contract.client.PlayerLayerEvents.HIDE_ARM_ARMOR.invoker().hide(player)) {
            model.rightArm.visible = false;
            model.leftArm.visible = false;
        }
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.client;

import io.wifi.starrailexpress.client.RoleClientAssets;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.audio.SoundBuffer;
import io.wifi.starrailexpress.client.audio.PositionalStereoSoundSupport;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

@Mixin(SoundBufferLibrary.class)
public abstract class PositionalStereoSoundBufferMixin {

    @Shadow @Final private ResourceProvider resourceManager;

    @WrapOperation(
            method = "getCompleteBuffer",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"
            )
    )
    @SuppressWarnings("unchecked")
    private Object sre$downmixPositionalStereoBuffer(
            Map<ResourceLocation, CompletableFuture<SoundBuffer>> map,
            Object key,
            Function<Object, Object> mappingFunction,
            Operation<Object> original
    ) {
        if (key instanceof ResourceLocation path && !RoleClientAssets.controllers().isEmpty()) {
            var resources = resourceManager;
            Function<Object, Object> loader = id -> {
                for (var controller : RoleClientAssets.controllers()) {
                    var buffer = controller.buffer(path, resources);
                    if (buffer != null) return buffer;
                }
                return mappingFunction.apply(id);
            };
            return sre$load(map, key, loader, original);
        }
        return sre$load(map, key, mappingFunction, original);
    }

    @Unique
    @SuppressWarnings("unchecked")
    private static Object sre$load(Map<ResourceLocation, CompletableFuture<SoundBuffer>> map,
            Object key, Function<Object, Object> mappingFunction, Operation<Object> original) {
        if (key instanceof ResourceLocation location && PositionalStereoSoundSupport.shouldDownmixToMono(location)) {
            Function<Object, Object> wrapped = k -> {
                CompletableFuture<SoundBuffer> future = (CompletableFuture<SoundBuffer>) mappingFunction.apply(k);
                return future == null ? null : future.thenApply(PositionalStereoSoundSupport::downmixToMonoIfStereo);
            };
            return original.call(map, key, wrapped);
        }
        return original.call(map, key, mappingFunction);
    }


}

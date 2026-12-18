// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.world;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.SRE;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(ChunkSerializer.class)
public class ChunkSerializerMixin {
    @WrapOperation(method = "read",at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/CompoundTag;getCompound(Ljava/lang/String;)Lnet/minecraft/nbt/CompoundTag;"))
    private static CompoundTag read(CompoundTag instance, String string, Operation<CompoundTag> original) {
        var blockStates = original.call(instance, string);
        if ("block_states".equals(string) && blockStates.contains("palette")) {
            var paletteList = blockStates.getList("palette", Tag.TAG_COMPOUND);
            for (int i = 0; i < paletteList.size(); i++) {
                var entry = paletteList.getCompound(i);
                if (entry.contains("Name")) {
                    var name = entry.getString("Name");
                    var newName = name.replaceFirst("^wathe:", SRE.TMM_MOD_ID + ":");
                    entry.putString("Name", newName);
                }
            }
        }
        return blockStates;
    }
}

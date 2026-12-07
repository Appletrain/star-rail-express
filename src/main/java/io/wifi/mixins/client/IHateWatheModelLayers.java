// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.mixins.client;
import dev.doctor4t.wathe.client.model.WatheModelLayers;
import io.wifi.starrailexpress.SRE;
import net.minecraft.client.model.geom.ModelLayerLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
@Mixin(WatheModelLayers.class)
public interface IHateWatheModelLayers {
    @Overwrite(remap = false)
    static void initialize() {
    }
    @Overwrite(remap = false)
    private static ModelLayerLocation layer(String id, String name) { return new ModelLayerLocation(SRE.id(id), name); }
    @Overwrite(remap = false)
    private static ModelLayerLocation layer(String id) { return new ModelLayerLocation(SRE.id(id), "main"); }
}

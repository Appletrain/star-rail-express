// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.model;
import io.wifi.starrailexpress.content.item.SkinableItem;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import java.util.HashMap;
public class GeneralModelLoadingPlugin implements ModelLoadingPlugin {
    public static final HashMap<String, ModelResourceLocation> MODEL_IDS = new HashMap<>();
    public GeneralModelLoadingPlugin() {
        for (Item skinnableitem : TMMItems.SkinableItem) {
            if (skinnableitem instanceof SkinableItem it) {
                MODEL_IDS.putIfAbsent(it.getItemSkinType(), ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(it)));
            }
        }
    }
    public static ResourceLocation getModelLocation(String itemType, String skin, Variant variant) {
        var modelId = MODEL_IDS.get(itemType);
        if (modelId == null) return null;
        if ("default".equals(skin)) return modelId.id().withPath("item/" + modelId.id().getPath());
        String variantPart = variant == Variant.DEFAULT ? "" : "_" + variant.getSerializedName();
        return ResourceLocation.fromNamespaceAndPath("starrailexpress", "item/skins/%s/%s%s".formatted(modelId.id().getPath(), skin, variantPart));
    }
    @Override public void onInitializeModelLoader(Context pluginContext) {
        pluginContext.modifyModelOnLoad().register((unbakedModel, context) -> {
            if (context.topLevelId() != null) {
                var item = BuiltInRegistries.ITEM.get(context.topLevelId().id());
                if (item instanceof SkinableItem it) {
                    return new GeneralModel(it.getItemSkinType(), context.topLevelId(), unbakedModel);
                }
            }
            return unbakedModel;
        });
    }
    public enum Variant implements StringRepresentable {
        DEFAULT("default"), IN_HAND("in_hand");
        private final String name;
        Variant(String name) { this.name = name; }
        @Override public String getSerializedName() { return name; }
    }
}

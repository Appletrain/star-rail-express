// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.model;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
public class GeneralModel implements UnbakedModel, BakedModel {
    private final UnbakedModel defaultUnbakedModel;
    private final ModelResourceLocation defaultModelLocation;
    private BakedModel defaultBakedModel = null;
    public GeneralModel(String itemType, ModelResourceLocation defaultLocation, UnbakedModel defaultUnbakedModel) {
        this.defaultUnbakedModel = defaultUnbakedModel;
        this.defaultModelLocation = defaultLocation;
    }
    @Override public Collection<ResourceLocation> getDependencies() { return defaultUnbakedModel.getDependencies(); }
    @Override public void resolveParents(Function<ResourceLocation, UnbakedModel> modelLoader) { defaultUnbakedModel.resolveParents(modelLoader); }
    @Override
    public @Nullable BakedModel bake(ModelBaker baker, Function<Material, TextureAtlasSprite> textureGetter, ModelState settings) {
        var itml = defaultModelLocation.id();
        defaultBakedModel = baker.bake(itml.withPath("item/" + itml.getPath()), settings);
        return this;
    }
    @Override public boolean isVanillaAdapter() { return false; }
    @Override public void emitItemQuads(ItemStack stack, Supplier<RandomSource> randomSupplier, RenderContext context) {
        defaultBakedModel.emitItemQuads(stack, randomSupplier, context);
    }
    @Override public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction face, RandomSource random) { return defaultBakedModel.getQuads(state, face, random); }
    @Override public boolean useAmbientOcclusion() { return defaultBakedModel.useAmbientOcclusion(); }
    @Override public boolean isGui3d() { return defaultBakedModel.isGui3d(); }
    @Override public boolean usesBlockLight() { return defaultBakedModel.usesBlockLight(); }
    @Override public boolean isCustomRenderer() { return defaultBakedModel.isCustomRenderer(); }
    @Override public TextureAtlasSprite getParticleIcon() { return defaultBakedModel.getParticleIcon(); }
    @Override public ItemTransforms getTransforms() { return defaultBakedModel.getTransforms(); }
    @Override public ItemOverrides getOverrides() { return defaultBakedModel.getOverrides(); }
}

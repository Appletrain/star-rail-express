// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.renderer;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.AbstractHorseRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.entity.SuperPigHorseEntity;
public class SuperPigHorseRenderer
        extends AbstractHorseRenderer<SuperPigHorseEntity, HorseModel<SuperPigHorseEntity>> {
    private static final ResourceLocation TEXTURE = ResourceLocation
            .fromNamespaceAndPath(Noellesroles.MOD_ID, "textures/entity/super_pig_horse.png");
    public SuperPigHorseRenderer(EntityRendererProvider.Context context) {
        super(context, new HorseModel<>(context.bakeLayer(ModelLayers.HORSE)), 1.3F);
    }
    @Override public ResourceLocation getTextureLocation(SuperPigHorseEntity entity) { return TEXTURE; }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.block;
import com.mojang.serialization.MapCodec;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.client.renderer.SREPlushBlockEntityRenderer;
import org.agmas.noellesroles.content.block_entity.SREPlushBlockEntity;
import org.jetbrains.annotations.Nullable;
import java.util.List;
public class CustomPlayerPlushBlock extends SREPlushBlock {
    private static final MapCodec<CustomPlayerPlushBlock> CODEC = simpleCodec(CustomPlayerPlushBlock::new);
    public CustomPlayerPlushBlock(BlockBehaviour.Properties settings) { super(settings); }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
    }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        if (stack.has(SREDataComponentTypes.TEXTURE)) {
            var texture = stack.get(SREDataComponentTypes.TEXTURE);
            if (texture != null) {
                tooltip.add(Component.translatable("tooltip.sre.custom_player_plush.texture", texture)
                        .withStyle(ChatFormatting.GRAY));
            }
        } else if (stack.has(DataComponents.PROFILE)) {
            ResolvableProfile resolvableProfile = stack.get(DataComponents.PROFILE);
            var name = resolvableProfile.name().orElse(null);
            if (name != null && !name.isBlank()) {
                tooltip.add(Component.translatable("tooltip.sre.custom_player_plush.player", name)
                        .withStyle(ChatFormatting.GRAY));
            }
        }
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import io.wifi.starrailexpress.client.gui.ClientPresentation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.util.TaskInstinctManager;
import io.wifi.starrailexpress.content.block.SecurityMonitorBlock;
import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.content.block.scene.DebrisPileBlock;
import org.agmas.noellesroles.content.block.scene.ReactorBlock;
import org.agmas.noellesroles.content.block.scene.WaterValveBlock;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
public class TaskBlockOverlayRenderer {
    public interface Overlay { void accept(WorldRenderContext context); }
    /** Runs once per eligible task overlay pass, even when there are only custom task points. */
    public static final net.fabricmc.fabric.api.event.Event<Overlay> AFTER =
            net.fabricmc.fabric.api.event.EventFactory.createArrayBacked(Overlay.class,
                    listeners -> context -> { for (var listener : listeners) listener.accept(context); });
    public static ArrayList<BlockPos> RoomDoorPositions = new ArrayList<>();
    private record QueuedFallbackOverlay(BlockPos pos, float red, float green, float blue, float alpha) {}
    private static final List<QueuedFallbackOverlay> FALLBACK_QUEUE = new ArrayList<>();
    private static RenderType postFinalThroughWallLines;
    private static ByteBufferBuilder fallbackBufferBuilder;
    private static MultiBufferSource.BufferSource fallbackBufferSource;
    public static final RenderType ALWAYS_VISIBLE_THICK_LINES = RenderType.create("always_visible_thick_lines",
            DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 256, false, false,
            RenderType.CompositeState.builder().setShaderState(RenderStateShard.RENDERTYPE_LINES_SHADER)
                    .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(4.0)))
                    .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setOutputState(RenderStateShard.ITEM_ENTITY_TARGET).setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL).setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                    .createCompositeState(false));
    private static RenderType getPostFinalThroughWallLines() {
        if (postFinalThroughWallLines == null) {
            RenderStateShard.DepthTestStateShard explicitAlwaysDepth = new RenderStateShard.DepthTestStateShard(
                    "sre_explicit_always", GL11.GL_ALWAYS) {
                @Override public void setupRenderState() { RenderSystem.depthFunc(GL11.GL_ALWAYS); }
                @Override public void clearRenderState() { RenderSystem.depthFunc(GL11.GL_LEQUAL); }
            };
            postFinalThroughWallLines = RenderType.create("sre_task_overlay_post_final_xray",
                    DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 256, false, false,
                    RenderType.CompositeState.builder().setShaderState(RenderStateShard.RENDERTYPE_LINES_SHADER)
                            .setLineState(new RenderStateShard.LineStateShard(OptionalDouble.of(4.0)))
                            .setOutputState(RenderStateShard.MAIN_TARGET)
                            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setDepthTestState(explicitAlwaysDepth)
                            .createCompositeState(false));
        }
        return postFinalThroughWallLines;
    }
    private static MultiBufferSource.BufferSource acquireFallbackBufferSource() {
        if (fallbackBufferSource == null) {
            fallbackBufferBuilder = new ByteBufferBuilder(16 * 1024);
            fallbackBufferSource = MultiBufferSource.immediate(fallbackBufferBuilder);
        }
        return fallbackBufferSource;
    }
    public static void beginFrame() {
        FALLBACK_QUEUE.clear();
    }
    public static void renderBlockOverlay(WorldRenderContext context,
            BlockPos blockPos, Color color, float alpha, boolean colorize, float textScale) {
        if (ClientPresentation.active().drawTaskOverlay(context, blockPos, color.getRGB(), alpha)) return;
        if (context == null || blockPos == null || color == null) return;
        FALLBACK_QUEUE.add(new QueuedFallbackOverlay(blockPos.immutable(),
                color.getRed() / 255f, color.getGreen() / 255f, color.getBlue() / 255f, alpha));
    }
    public static void flushFallbackOverlays(WorldRenderContext context) {
        if (FALLBACK_QUEUE.isEmpty()) return;
        List<QueuedFallbackOverlay> pending = new ArrayList<>(FALLBACK_QUEUE);
        FALLBACK_QUEUE.clear();
        if (context == null || context.camera() == null) return;
        Minecraft client = Minecraft.getInstance();
        Level world = client != null ? client.level : null;
        Matrix4f positionMatrix = context.positionMatrix();
        Matrix4f projectionMatrix = context.projectionMatrix();
        if (client == null || world == null || positionMatrix == null || projectionMatrix == null) return;
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        int srcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        int dstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int srcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        int dstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        float[] shaderColor = RenderSystem.getShaderColor().clone();
        client.getMainRenderTarget().bindWrite(true);
        RenderSystem.backupProjectionMatrix();
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();
        try {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.setProjectionMatrix(new Matrix4f(projectionMatrix), VertexSorting.DISTANCE_TO_ORIGIN);
            modelViewStack.set(positionMatrix);
            RenderSystem.applyModelViewMatrix();
            RenderType type = getPostFinalThroughWallLines();
            MultiBufferSource.BufferSource source = acquireFallbackBufferSource();
            VertexConsumer consumer = source.getBuffer(type);
            PoseStack matrices = new PoseStack();
            Vec3 cameraPos = context.camera().getPosition();
            for (QueuedFallbackOverlay item : pending) {
                BlockState state = world.getBlockState(item.pos());
                AABB localAABB = getCombinedAABB(world, item.pos(), state);
                matrices.pushPose();
                try {
                    matrices.translate(item.pos().getX() - cameraPos.x,
                            item.pos().getY() - cameraPos.y, item.pos().getZ() - cameraPos.z);
                    LevelRenderer.renderLineBox(matrices, consumer, localAABB,
                            item.red(), item.green(), item.blue(), item.alpha());
                } finally {
                    matrices.popPose();
                }
            }
            source.endBatch(type);
        } finally {
            modelViewStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            RenderSystem.depthMask(depthMask);
            RenderSystem.depthFunc(depthFunc);
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            RenderSystem.setShaderColor(shaderColor[0], shaderColor[1], shaderColor[2], shaderColor[3]);
            RenderSystem.lineWidth(1.0f);
        }
    }
    private static AABB getCombinedAABB(Level world, BlockPos blockPos, BlockState state) {
        VoxelShape shape = state.getCollisionShape(world, blockPos);
        if (shape.isEmpty())
            shape = state.getShape(world, blockPos);
        if (shape.isEmpty())
            return new AABB(0, 0, 0, 0, 0, 0);
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            DoubleBlockHalf half = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF);
            if (half == DoubleBlockHalf.LOWER) {
                var b = state.getCollisionShape(world, blockPos.above());
                if (b.isEmpty())
                    return shape.bounds().expandTowards(0, 1, 0);
                var a = b.bounds();
                a = a.move(0, 1, 0);
                var c = shape.bounds();
                return new AABB(Math.min(a.minX, c.minX), Math.min(a.minY, c.minY), Math.min(a.minZ, c.minZ),
                        Math.max(a.maxX, c.maxX), Math.max(a.maxY, c.maxY), Math.max(a.maxZ, c.maxZ));
            } else {
                var b = state.getCollisionShape(world, blockPos.above());
                if (b.isEmpty())
                    return shape.bounds().expandTowards(0, 1, 0);
                var a = b.bounds().move(0, -1, 0);
                var c = shape.bounds();
                return new AABB(Math.min(a.minX, c.minX), Math.min(a.minY, c.minY), Math.min(a.minZ, c.minZ),
                        Math.max(a.maxX, c.maxX), Math.max(a.maxY, c.maxY), Math.max(a.maxZ, c.maxZ));
            }
        }
        if (state.hasProperty(BlockStateProperties.BED_PART) && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            BedPart part = state.getValue(BlockStateProperties.BED_PART);
            Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            if (part == BedPart.FOOT) {
                return shape.bounds().expandTowards(facing.getStepX(), 0, facing.getStepZ());
            } else {
                Direction opp = facing.getOpposite();
                return shape.bounds().expandTowards(opp.getStepX(), 0, opp.getStepZ());
            }
        }
        return shape.bounds();
    }
    public static void renderTextAtAABBCenter(WorldRenderContext context, BlockPos blockPos,
            double localCX, double localCY, double localCZ, Component text, float scale, int color, boolean shadow) {
        Minecraft client = Minecraft.getInstance();
        PoseStack matrices = context.matrixStack();
        matrices.pushPose();
        matrices.translate(localCX, localCY, localCZ);
        Vec3 cameraPos = context.camera().getPosition();
        double dx = cameraPos.x - (blockPos.getX() + localCX);
        double dz = cameraPos.z - (blockPos.getZ() + localCZ);
        float yaw = (float) Math.toDegrees(Math.atan2(dx, dz));
        matrices.mulPose(com.mojang.math.Axis.YP.rotationDegrees(yaw));
        matrices.scale(scale, -scale, scale);
        Font font = client.font;
        matrices.translate(0, -((float) font.lineHeight) / 2f, 0);
        MultiBufferSource.BufferSource bufferSource = client.renderBuffers().bufferSource();
        font.drawInBatch(text, -font.width(text) / 2.0f, 0, color, shadow, matrices.last().pose(), bufferSource,
                Font.DisplayMode.SEE_THROUGH, 0, 15728880);
        bufferSource.endBatch();
        matrices.popPose();
    }
    public static void render(WorldRenderContext renderContext) {
        if (!NoellesrolesClient.isTaskInstinctEnabled)
            return;
        ClientPresentation.active().beginTaskOverlay();
        var instance = Minecraft.getInstance();
        if (instance == null)
            return;
        if (instance.player == null)
            return;
        if (instance.level == null)
            return;
        if (SREClient.gameComponent == null)
            return;
        if (!SREClient.gameComponent.isRunning())
            return;
        if (DeathPenaltyComponent.hasStrictPenalty(instance.player)) { return; }
        if (SecurityMonitorBlock.isInSecurityMode() && !SREClient.isKiller())
            return;
        boolean shouldDisplay[] = new boolean[64];
        for (int i = 0; i < shouldDisplay.length; i++) { shouldDisplay[i] = false; }
        if (SREClient.isPlayerSpectatingOrCreative()) {
            for (int i = 0; i < shouldDisplay.length; i++) { shouldDisplay[i] = true; }
        }
        Minecraft client = Minecraft.getInstance();
        var player = client.player;
        var world = client.level;
        if (SREClient.isPlayerAliveAndInSurvival()) {
            var item = player.getMainHandItem();
            if (TaskInstinctManager.isTaskInstinctTypeShowable(-1) && item.is(TMMItems.KEY)) {
                ItemLore lore = item.get(DataComponents.LORE);
                if (lore != null && !lore.lines().isEmpty()) {
                    NoellesrolesClient.myRoomNumber = lore.lines().getFirst().getString();
                    for (var ele : TaskBlockOverlayRenderer.RoomDoorPositions) {
                        if (world.getBlockEntity(ele) instanceof SmallDoorBlockEntity entity) {
                            if (entity.getKeyName().equals(NoellesrolesClient.myRoomNumber)) {
                                TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, ele, new Color(255, 247, 155), 1f,
                                        true, 0f);
                            }
                        }
                    }
                }
            }
        }
        {
            shouldDisplay[11] = true;
        }
        var playerMood = SREPlayerMoodComponent.KEY.get(client.player);
        if (playerMood != null) {
            for (var task : playerMood.getTasks().values()) {
                switch (task.getType()) {
                    case BATHE:
                        shouldDisplay[3] = true;
                        break;
                    case DRINK:
                        shouldDisplay[2] = true;
                        break;
                    case EAT:
                        shouldDisplay[1] = true;
                        break;
                    case EXERCISE:
                        shouldDisplay[5] = true;
                        break;
                    case MEDITATE:
                        break;
                    case OUTSIDE:
                        break;
                    case RAED_BOOK:
                        shouldDisplay[6] = true;
                        break;
                    case SLEEP:
                        shouldDisplay[4] = true;
                        break;
                    case TOILET:
                        shouldDisplay[8] = true;
                        break;
                    case CHAIR:
                        shouldDisplay[9] = true;
                        break;
                    case NOTE_BLOCK:
                        shouldDisplay[10] = true;
                        break;
                    case BREATHE:
                        break;
                    case LIGHT_STOVE:
                        shouldDisplay[16] = true;
                        break;
                    case CLEAN_DUST:
                        shouldDisplay[17] = true;
                        break;
                    case TRANSPORT:
                        shouldDisplay[18] = true;
                        shouldDisplay[19] = true;
                        break;
                    case PRAY:
                        shouldDisplay[20] = true;
                        break;
                    case PRUNE_BUSH:
                        shouldDisplay[21] = true;
                        break;
                    case HARVEST_CROP:
                        shouldDisplay[22] = true;
                        break;
                    default:
                        break;
                }
            }
        }
        for (int i = 0; i < shouldDisplay.length; i++) {
            shouldDisplay[i] = shouldDisplay[i] && TaskInstinctManager.isTaskInstinctTypeShowable(i);
        }
        for (var set : NoellesrolesClient.taskBlocks.entrySet()) {
            var pos = set.getKey();
            int type = set.getValue();
            BlockState block = renderContext.world().getBlockState(pos);
            if (isActiveSabotageRepairBlock(block)) {
                TaskInstinctShowableInterface it = (TaskInstinctShowableInterface) block.getBlock();
                java.awt.Color c = it.taskInstinctRenderColor(block, pos, player);
                float alpha = c.getAlpha() / 255f;
                TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, c, alpha, true, 0f);
                continue;
            }
            switch (type) {
                case 1:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, Color.GREEN, 1f, true, 0f);
                    break;
                case 2:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(234, 88, 88), 1f, true, 0f);
                    break;
                case 3:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(141, 234, 189), 1f, true, 0f);
                    break;
                case 4:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(0, 255, 220), 1f, true, 0f);
                    break;
                case 5:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(255, 242, 0), 1f, true, 0f);
                    break;
                case 6:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(255, 127, 39), 1f, true, 0f);
                    break;
                case 7:
                    break;
                case 8:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(255, 174, 201), 1f, true, 0f);
                    break;
                case 9:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(126, 255, 228), 1f, true, 0f);
                    break;
                case 10:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(121, 148, 255), 1f, true, 0f);
                    break;
                case 11:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(255, 174, 201), 1f, true, 0f);
                    break;
                case 16:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(255, 165, 0), 1f, true, 0f);
                    break;
                case 17:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(192, 192, 192), 1f, true, 0f);
                    break;
                case 18:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(0, 150, 50), 1f, true, 0f);
                    break;
                case 19:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(180, 40, 40), 1f, true, 0f);
                    break;
                case 20:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(255, 255, 180), 1f, true, 0f);
                    break;
                case 21:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(173, 255, 47), 1f, true, 0f);
                    break;
                case 22:
                    if (shouldDisplay[type])
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(218, 165, 32), 1f, true, 0f);
                    break;
                case 24:
                    if (isBellMeetingEnabled(renderContext)) {
                        TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, new Color(255, 215, 0), 1f, true, 0f);
                    }
                    break;
                default:
                    if (TaskInstinctManager.isTaskInstinctTypeShowable(type)) {
                        if (block.getBlock() instanceof TaskInstinctShowableInterface it) {
                            if (it.shouldRenderTaskInstinct(renderContext.world(), block, pos, player)) {
                                java.awt.Color c = it.taskInstinctRenderColor(block, pos, player);
                                float alpha = c.getAlpha() / 255f;
                                TaskBlockOverlayRenderer.renderBlockOverlay(renderContext, pos, c, alpha, true, 0f);
                            }
                        }
                    }
                    break;
            }
        }
        AFTER.invoker().accept(renderContext);
    }
    private static boolean isActiveSabotageRepairBlock(BlockState state) {
        if (state.getBlock() instanceof ReactorBlock) {
            return state.getValue(ReactorBlock.ACTIVE) && !state.getValue(ReactorBlock.CLOSED);
        }
        if (state.getBlock() instanceof WaterValveBlock) {
            return state.getValue(WaterValveBlock.ACTIVE) && !state.getValue(WaterValveBlock.CLOSED);
        }
        if (state.getBlock() instanceof DebrisPileBlock) {
            return state.getValue(DebrisPileBlock.ACTIVE) && !state.getValue(DebrisPileBlock.CLOSED);
        }
        return false;
    }
    private static boolean isBellMeetingEnabled(WorldRenderContext context) {
        var areas = AreasWorldComponent.KEY.get(context.world());
        if (areas == null)
            return false;
        return areas.areasSettings.bellMeetingEnabled && areas.areasSettings.meetingEnabled;
    }
}

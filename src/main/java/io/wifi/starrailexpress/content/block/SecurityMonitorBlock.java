// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.block;
import com.mojang.serialization.MapCodec;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.content.block.api.TaskInstinctShowableInterface;
import io.wifi.starrailexpress.content.block_entity.SecurityMonitorBlockEntity;
import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.SecurityCameraExitRequestPayload;
import io.wifi.starrailexpress.network.SecurityCameraModePayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import java.awt.*;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class SecurityMonitorBlock extends BaseEntityBlock implements TaskInstinctShowableInterface {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    protected static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 12.0D, 16.0D);
    private static final class ServerMonitorSession {
        BlockPos monitorPos, cameraOffset, cameraPos;
        float yaw;
    }
    private static final Map<UUID, ServerMonitorSession> SERVER_SESSIONS = new ConcurrentHashMap<>();
    public static void clearServerSessions() { SERVER_SESSIONS.clear(); }
    public static void clearServerSession(UUID id) { if (id != null) SERVER_SESSIONS.remove(id); }
    public static void resetClientState() {
        isInSecurityMode = false; currentCameraPos = null; currentCameraOffset = null; currentMonitorPos = null;
        currentYaw = 0.0f; preventShiftTillNextKeyUp = false; lastCameraId = -1;
    }
    private static BlockPos currentCameraPos = null;
    private static BlockPos currentCameraOffset = null;
    private static BlockPos currentMonitorPos = null;
    private static boolean isInSecurityMode = false;
    public static float lastCameraYaw;
    public static float lastCameraPitch;
    public static float yawIncrease;
    public static float pitchIncrease;
    public static float currentYaw = 0.0f;
    @Environment(EnvType.CLIENT)
    public static boolean onPlayerRotated(double pitchAdd) {
        if (isInSecurityMode()) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null)
                return false;
            return true;
        }
        return false;
    }
    private static boolean preventShiftTillNextKeyUp = false;
    public static int lastCameraId = -1;
    @Environment(EnvType.CLIENT)
    public static void onInputUpdate(Input input) {
        if (isInSecurityMode()) {
            input.down = false;
            input.up = false;
            input.left = false;
            input.right = false;
            input.forwardImpulse = 0;
            input.leftImpulse = 0;
        }
        input.shiftKeyDown = false;
        input.jumping = false;
    }
    @Environment(EnvType.CLIENT)
    public static void modifyInputUpdate(Input instance, LocalPlayer player) {
        if (isInSecurityMode()) {
            onInputUpdate(instance);
            preventShiftTillNextKeyUp = true;
        } else if (preventShiftTillNextKeyUp) {
            if (!instance.shiftKeyDown) {
                preventShiftTillNextKeyUp = false;
            } else { instance.shiftKeyDown = false; }
        }
    }
    @Environment(EnvType.CLIENT)
    public static boolean onEarlyKeyPress(int key, int scanCode, int action, int modifiers) {
        if (!isInSecurityMode())
            return false;
        if (action != GLFW.GLFW_PRESS)
            return false;
        var options = Minecraft.getInstance().options;
        if (key == 256) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player != null) {
                net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new SecurityCameraExitRequestPayload());
            }
            return true;
        } else if (options.keyInventory.matches(key, scanCode)) { return true; }
        if (options.keyJump.matches(key, scanCode)) { return true; }
        if (options.keyShift.matches(key, scanCode)) { return false; }
        return false;
    }
    public SecurityMonitorBlock(BlockBehaviour.Properties settings) {
        super(settings);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }
    private static final MapCodec<SecurityMonitorBlock> CODEC = simpleCodec(SecurityMonitorBlock::new);
    @Environment(EnvType.CLIENT)
    public static boolean setupCameraMod(Camera camera, BlockGetter level, Entity entity,
            boolean detached, boolean thirdPersonReverse, float partialTick) {
        if (!SecurityMonitorBlock.isInSecurityMode())
            return false;
        BlockPos cameraPos = SecurityMonitorBlock.getCurrentCameraPos();
        if (cameraPos == null) return false;
        float targetXRot;
        if (level != null) {
            BlockState monitorState = level.getBlockState(cameraPos);
            if (monitorState.getBlock() instanceof CameraBlock) {
                Direction monitorFacing = monitorState.getValue(FACING);
                float baseYaw = getBaseYawFromDirection(monitorFacing);
                targetXRot = baseYaw;
                currentYaw = baseYaw;
            } else { targetXRot = currentYaw; }
        } else { targetXRot = currentYaw; }
        camera.setRotation(targetXRot, 0);
        Vec3 targetCameraPos = cameraPos.getCenter().add(0, -1.2, 0);
        camera.setPosition(targetCameraPos);
        lastCameraYaw = camera.getYRot();
        lastCameraPitch = camera.getXRot();
        yawIncrease = 0;
        pitchIncrease = 0;
        return true;
    }
    private static float getBaseYawFromDirection(Direction direction) {
        switch (direction) {
            case SOUTH:
                return 180.0f;
            case NORTH:
                return 0.0f;
            case EAST:
                return 90.0f;
            case WEST:
                return -90.0f;
            default:
                return 0.0f;
        }
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
    @Nullable
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SecurityMonitorBlockEntity(pos, state);
    }
    @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override
    public InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (stack.is(ModItems.MONITORING_TERMINAL)) { return InteractionResult.PASS; }
        if (world.isClientSide) { return InteractionResult.SUCCESS; }
        if (player.isShiftKeyDown()) {
            exitSecurityMode((net.minecraft.server.level.ServerPlayer) player);
            return InteractionResult.SUCCESS;
        } else {
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                openMonitorRemotely(serverPlayer, pos);
            }
            return InteractionResult.SUCCESS;
        }
    }
    public static boolean openMonitorRemotely(ServerPlayer player, BlockPos monitorPos) {
        if (player == null || monitorPos == null) return false;
        Level world = player.level();
        if (!world.isLoaded(monitorPos)) {
            player.displayClientMessage(Component.literal("绑定的监控器所在区块未加载").withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!(world.getBlockEntity(monitorPos) instanceof SecurityMonitorBlockEntity monitorEntity)) {
            player.displayClientMessage(Component.literal("绑定的监控器不存在或已损坏").withStyle(ChatFormatting.RED), true);
            return false;
        }
        List<BlockPos> cameraPositions = monitorEntity.getCameraPositions();
        if (cameraPositions.isEmpty()) {
            player.displayClientMessage(Component.literal("此监控器未连接任何摄像头").withStyle(ChatFormatting.RED), true);
            return false;
        }
        ServerMonitorSession s = SERVER_SESSIONS.computeIfAbsent(player.getUUID(), k -> new ServerMonitorSession());
        if (s.monitorPos == null || !s.monitorPos.equals(monitorPos)) s.cameraOffset = null;
        s.monitorPos = monitorPos.immutable();
        cycleToNextCameraSession(player, s, cameraPositions);
        enterSecurityMode(player, s);
        return true;
    }
    private static void cycleToNextCameraSession(ServerPlayer player, ServerMonitorSession s, List<BlockPos> cps) {
        if (cps.isEmpty()) return;
        int cur = s.cameraOffset != null ? cps.indexOf(s.cameraOffset) : -1;
        int next = (cur + 1) % cps.size();
        s.cameraOffset = cps.get(next);
        s.cameraPos = AddBlockPosOffset(s.monitorPos, s.cameraOffset);
        s.yaw = 0.0f;
        if (player.level() != null && player.level().isLoaded(s.cameraPos)) {
            var bs = player.level().getBlockState(s.cameraPos);
            if (bs.getBlock() instanceof CameraBlock) {
                Direction cf = bs.getValue(CameraBlock.FACING);
                player.displayClientMessage(Component.literal("切换到摄像头 " + (next + 1) + ": X=" + s.cameraPos.getX() + ", Y=" + s.cameraPos.getY() + ", Z=" + s.cameraPos.getZ() + ", 方向=" + cf.getName()).withStyle(ChatFormatting.AQUA), true);
                s.yaw = getBaseYawFromDirection(cf);
                return;
            }
        }
        player.displayClientMessage(Component.literal("切换到摄像头 " + (next + 1) + ": X=" + s.cameraPos.getX() + ", Y=" + s.cameraPos.getY() + ", Z=" + s.cameraPos.getZ()).withStyle(ChatFormatting.AQUA), true);
    }
    public static void cycleToNextCamera(Player player, List<BlockPos> cameraPositions) {
        if (player instanceof ServerPlayer sp) {
            ServerMonitorSession s = SERVER_SESSIONS.computeIfAbsent(sp.getUUID(), k -> new ServerMonitorSession());
            if (s.monitorPos == null) s.monitorPos = sp.blockPosition();
            cycleToNextCameraSession(sp, s, cameraPositions);
        }
    }
    private static BlockPos AddBlockPosOffset(BlockPos pos, BlockPos add) {
        return new BlockPos(pos.getX() + add.getX(), pos.getY() + add.getY(), pos.getZ() + add.getZ());
    }
    private static void enterSecurityMode(ServerPlayer player, ServerMonitorSession s) {
        var level = player.level();
        if (level != null && s.cameraPos != null && level.isLoaded(s.cameraPos)) {
            BlockState ms = level.getBlockState(s.cameraPos);
            if (ms.getBlock() instanceof CameraBlock) s.yaw = getBaseYawFromDirection(ms.getValue(FACING));
        }
        player.displayClientMessage(Component.literal("已进入监控模式").withStyle(ChatFormatting.GREEN), true);
        if (s.cameraPos != null) ServerPlayNetworking.send(player, new SecurityCameraModePayload(true, s.cameraPos, s.yaw));
    }
    public static void exitSecurityMode(ServerPlayer player) {
        if (player == null) return;
        SERVER_SESSIONS.remove(player.getUUID());
        player.displayClientMessage(Component.literal("已退出监控模式").withStyle(ChatFormatting.RED), true);
        PacketTracker.sendToClient(player, new SecurityCameraModePayload(false, BlockPos.ZERO, 0.0f));
    }
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return null;
    }
    public static boolean isInSecurityMode() { return isInSecurityMode; }
    public static BlockPos getCurrentCameraPos() { return currentCameraPos; }
    public static BlockPos getCurrentMonitorPos() { return currentMonitorPos; }
    public static void setCurrentCameraPos(BlockPos pos) { currentCameraPos = pos; }
    public static void setSecurityMode(boolean mode) { isInSecurityMode = mode; }
    @Override public boolean shouldRenderTaskInstinct(Level level, BlockState state, BlockPos pos, Player player) {
        var roleCCA = SRERoleWorldComponent.KEY.get(level);
        return roleCCA.isRole(player, ModRoles.DELAYER);
    }
    @Override public Color taskInstinctRenderColor(BlockState state, BlockPos pos, Player player) {
        return java.awt.Color.WHITE;
    }
}

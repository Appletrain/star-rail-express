// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.camera;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;
import com.google.gson.JsonParseException;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.wifi.starrailexpress.network.PacketTracker;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
public final class AdvancedCameraCommand {
    public static final int DEFAULT_INTRO_DURATION = 100;
    public static final double DEFAULT_INTRO_DISTANCE = 65.0;
    public static final double DEFAULT_INTRO_HEIGHT = 24.0;
    private AdvancedCameraCommand() {
    }
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:camera").requires(source -> source.hasPermission(2))
                .then(Commands.literal("clear").then(Commands.argument("targets", EntityArgument.players())
                                .executes(AdvancedCameraCommand::executeClear))).then(Commands.literal("intro")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> executeIntro(ctx, DEFAULT_INTRO_DURATION, DEFAULT_INTRO_DISTANCE,
                                        DEFAULT_INTRO_HEIGHT))
                                .then(Commands.argument("durationTicks", IntegerArgumentType.integer(1, 12000))
                                        .executes(ctx -> executeIntro(ctx, IntegerArgumentType.getInteger(ctx, "durationTicks"),
                                                DEFAULT_INTRO_DISTANCE, DEFAULT_INTRO_HEIGHT))
                                        .then(Commands.argument("distance", DoubleArgumentType.doubleArg(0.0, 256.0))
                                                .executes(ctx -> executeIntro(ctx,
                                                        IntegerArgumentType.getInteger(ctx, "durationTicks"),
                                                        DoubleArgumentType.getDouble(ctx, "distance"), DEFAULT_INTRO_HEIGHT))
                                                .then(Commands.argument("height", DoubleArgumentType.doubleArg(-128.0, 256.0))
                                                        .executes(ctx -> executeIntro(ctx,
                                                                IntegerArgumentType.getInteger(ctx, "durationTicks"),
                                                                DoubleArgumentType.getDouble(ctx, "distance"),
                                                                DoubleArgumentType.getDouble(ctx, "height"))))))))
                .then(Commands.literal("path").then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("json", StringArgumentType.greedyString())
                                        .executes(AdvancedCameraCommand::executePath)))));
    }
    private static int executeClear(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
        AdvancedCameraPayload payload = AdvancedCameraPayload.clearPayload();
        for (ServerPlayer player : targets) { PacketTracker.sendToClient(player, payload); }
        ctx.getSource().sendSuccess(() -> Component.literal("已清除 " + targets.size() + " 名玩家的高级相机轨道。"), true);
        return targets.size();
    }
    private static int executeIntro(CommandContext<CommandSourceStack> ctx, int durationTicks, double distance,
                                    double height) throws CommandSyntaxException {
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
        for (ServerPlayer player : targets) { sendIntro(player, durationTicks, distance, height); }
        ctx.getSource().sendSuccess(() -> Component.literal("已向 " + targets.size() + " 名玩家播放开场镜头。"), true);
        return targets.size();
    }
    private static int executePath(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
        String json = StringArgumentType.getString(ctx, "json");
        AdvancedCameraSequence sequence;
        try {
            sequence = AdvancedCameraSequence.fromJson(json);
        } catch (JsonParseException e) {
            ctx.getSource().sendFailure(Component.literal("轨道 JSON 非法：" + e.getMessage()));
            return 0;
        }
        AdvancedCameraPayload payload = AdvancedCameraPayload.play(sequence.toJson());
        for (ServerPlayer player : targets) { PacketTracker.sendToClient(player, payload); }
        ctx.getSource().sendSuccess(() -> Component.literal("已向 " + targets.size() + " 名玩家播放自定义轨道。"), true);
        return targets.size();
    }
    public static AdvancedCameraSequence buildIntro(ServerPlayer player, int durationTicks, double distance, double height) {
        Vec3 eye = player.getEyePosition(1.0f);
        float yaw = player.getYRot();
        float pitch = player.getXRot();
        double yawRad = Math.toRadians(yaw);
        double backX = Math.sin(yawRad);
        double backZ = -Math.cos(yawRad);
        Vec3 farPos = eye.add(backX * distance, height, backZ * distance);
        List<AdvancedCameraNode> nodes = new ArrayList<>();
        nodes.add(new AdvancedCameraNode(0, 0, farPos, eye, null, null, 0f));
        nodes.add(new AdvancedCameraNode(durationTicks, 0, eye, null, yaw, pitch, 0f));
        return new AdvancedCameraSequence(nodes, true, true, false);
    }
    public static void sendIntro(ServerPlayer player, int durationTicks, double distance, double height) {
        if (GameLifecycleEvents.KEEP_START_POSITION.invoker().test(player)) return;
        AdvancedCameraSequence sequence = buildIntro(player, durationTicks, distance, height);
        PacketTracker.sendToClient(player, AdvancedCameraPayload.play(sequence.toJson()));
    }
}

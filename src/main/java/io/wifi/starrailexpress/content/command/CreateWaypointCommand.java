// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import io.wifi.starrailexpress.game.data.WaypointManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import java.util.Arrays;
import java.util.Random;
public class CreateWaypointCommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tmm:createpoint").requires(ctx -> ctx.hasPermission(2))
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .then(Commands.argument("path", StringArgumentType.greedyString()).executes(context -> createWaypoint(
                                        context, BlockPosArgument.getLoadedBlockPos(context, "pos"),
                                        StringArgumentType.getString(context, "path"))))));
    }
    private static int createWaypoint(CommandContext<CommandSourceStack> context, BlockPos pos, String pathName) {
        CommandSourceStack source = context.getSource();
        try {
            String[] parts = pathName.split("/");
            if (parts.length < 2) {
                source.sendFailure(Component.literal("路径格式错误，请使用格式: path/name 或 更深层级的路径"));
                return 0;
            }
            String name = parts[parts.length - 1];
            String path = String.join("/", Arrays.copyOf(parts, parts.length - 1));
            int color = generateRandomColor();
            WaypointManager manager = WaypointManager.get(source.getServer());
            manager.addWaypoint(path, name, pos, color);
            source.sendSuccess(() -> Component.literal("成功创建路径点: " + path + "/" + name + " 在位置 " + pos), false);
            io.wifi.starrailexpress.util.WaypointSync.syncToAll(source.getServer());
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.literal("创建路径点时出错: " + e.getMessage()));
            return 0;
        }
    }
    private static int generateRandomColor() {
        Random random = new Random();
        return 0xFF000000 | random.nextInt(0xFFFFFF);
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.ParticipationComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.command.argument.GameModeArgumentType;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import java.util.List;
import java.util.UUID;
public class StartCommand {
  public static LiteralCommandNode<CommandSourceStack> START_COMMAND_NODE;
  public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
    START_COMMAND_NODE = dispatcher.register(Commands.literal("tmm:start")
            .requires(source -> source.hasPermission(SREConfig.instance().startGameRequiredPermission))
            .then(Commands.argument("gameMode", GameModeArgumentType.gameMode())
                .then(Commands.argument("startTimeInMinutes", IntegerArgumentType.integer(1))
                    .executes(context -> execute(context.getSource(),
                        GameModeArgumentType.getGameModeArgument(context, "gameMode"),
                        IntegerArgumentType.getInteger(context, "startTimeInMinutes"), false)))
                .then(Commands.literal("force_all_players")
                    .then(Commands.argument("startTimeInMinutes", IntegerArgumentType.integer(1))
                        .executes(context -> execute(context.getSource(),
                            GameModeArgumentType.getGameModeArgument(context, "gameMode"),
                            IntegerArgumentType.getInteger(context, "startTimeInMinutes"), true))).executes(context -> {
                      GameMode gameMode = GameModeArgumentType.getGameModeArgument(context, "gameMode");
                      return execute(context.getSource(), gameMode, -1, true);
                    })).executes(context -> {
                  GameMode gameMode = GameModeArgumentType.getGameModeArgument(context, "gameMode");
                  return execute(context.getSource(), gameMode, -1, false);
                })));
  }
  private static int execute(CommandSourceStack source, GameMode gameMode, int minutes, boolean forceAll) {
    if (GameUtils.isStartingGame || SREGameWorldComponent.KEY.get(source.getLevel()).getGameStatus()
        != SREGameWorldComponent.GameStatus.INACTIVE) {
      source.sendFailure(Component.translatable("game.start_error.game_running"));
      return -1;
    }
    AreasWorldComponent areas = AreasWorldComponent.KEY.get(source.getLevel());
    if (areas.gameModes != null && !areas.gameModes.isEmpty()) {
      String modeId = gameMode.identifier.getPath();
      boolean isSupported = areas.gameModes.contains(modeId)
          || areas.gameModes.contains(gameMode.identifier.toString())
          || areas.gameModes.contains("murder")
          || areas.gameModes.contains("sre:murder");
      if (!isSupported) {
        source.sendFailure(Component.translatable("commands.sre.start.error.map_not_supported",
            gameMode.getName(), areas.mapName != null ? areas.mapName : "unknown"));
        return -1;
      }
    }
    if (gameMode != SREGameModes.MURDER && !Harpymodloader.officialVerify) {
      source.sendFailure(Component.translatable("game.start_error.credit"));
      return 0;
    }
    if (forceAll) {
      ParticipationComponent participation = ParticipationComponent.KEY.get(source.getLevel());
      List<ServerPlayer> allPlayers = source.getLevel().getServer().getPlayerList().getPlayers();
      List<UUID> forcedReady = allPlayers.stream().filter(participation::isParticipating).map(ServerPlayer::getUUID).toList();
      GameUtils.setForcedReadyPlayers(forcedReady);
    }
    final int resolvedStartMinutes = minutes >= 0 ? minutes : gameMode.defaultStartTime;
    GameUtils.startGame(source.getLevel(), gameMode, GameConstants.getInTicks(resolvedStartMinutes, 0));
    if (!GameUtils.isStartingGame) {
      GameUtils.clearForcedReadyPlayers();
      source.sendFailure(Component.translatable("commands.sre.start.error.rejected"));
      return 0;
    }
    source.sendSuccess(() -> Component.translatable("commands.sre.start", gameMode.toString(), resolvedStartMinutes)
            .withStyle(style -> style.withColor(0x00FF00)), true);
    return 1;
  }
}

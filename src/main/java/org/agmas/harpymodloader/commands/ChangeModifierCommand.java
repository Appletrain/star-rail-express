// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.harpymodloader.commands;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.commands.argument.ModifierArgumentType;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.ModifierRemoved;
import org.agmas.harpymodloader.modifiers.SREModifier;
public class ChangeModifierCommand {
  public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
    dispatcher.register(Commands.literal("changeModifier")
        .requires(serverCommandSource -> serverCommandSource.hasPermission(SREConfig.instance().changeModifierRequiredPermission))
        .then(Commands.argument("player", EntityArgument.player())
            .then(Commands.argument("modifier", ModifierArgumentType.create()).executes((ctx) -> execute(ctx, -1))
                .then(Commands.literal("add").executes((ctx) -> execute(ctx, 1))).then(Commands.literal("remove")
                    .executes((ctx) -> execute(ctx, 0))).then(Commands.literal("toggle").executes((ctx) -> execute(ctx, -1))))));
  }
  private static int execute(CommandContext<CommandSourceStack> context, int type) throws CommandSyntaxException {
    if (!Harpymodloader.officialVerify) { return 1; }
    ServerPlayer targetPlayer = EntityArgument.getPlayer(context, "player");
    SREModifier modifier = ModifierArgumentType.getModifier(context, "modifier");
    SREGameWorldComponent game = SREGameWorldComponent.KEY.get(targetPlayer.level());
    WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(targetPlayer.level());
    if (!game.isRunning()) {
      context.getSource().sendFailure(Component.translatable("commands.changemodifier.player.notification.failed.nostart"));
    }
    var uuid = targetPlayer.getUUID();
    boolean tracked = WorldModifierComponent.tracked(modifier);
    boolean granted = worldModifierComponent.hasAdminModifier(uuid, modifier);
    final MutableComponent feedbackText;
    if (granted && type == -1 || type == 0) {
      if (!tracked) ModifierRemoved.EVENT.invoker().removeModifier(targetPlayer, modifier);
      worldModifierComponent.setAdminModifier(uuid, modifier, false);
      if (tracked && granted && !worldModifierComponent.isModifier(uuid, modifier)) {
        ModifierRemoved.EVENT.invoker().removeModifier(targetPlayer, modifier);
      }
      feedbackText = Component.translatable("commands.changemodifier.player.notification.remove",
          targetPlayer.getName(), modifier.getName());
    } else if (!granted && type == -1 || type == 1) {
      boolean present = worldModifierComponent.isModifier(uuid, modifier);
      worldModifierComponent.setAdminModifier(uuid, modifier, true);
      if (!tracked || !present) ModifierAssigned.EVENT.invoker().assignModifier(targetPlayer, modifier);
      feedbackText = Component.translatable("commands.changemodifier.player.notification.add",
          targetPlayer.getName(), modifier.getName());
    } else {
      ModifierAssigned.EVENT.invoker().assignModifier(targetPlayer, modifier);
      feedbackText = Component.translatable("commands.changemodifier.player.notification.nothing_change",
          targetPlayer.getName(), modifier.getName());
      context.getSource().sendFailure(feedbackText);
      return 0;
    }
    context.getSource().sendSuccess(() -> feedbackText, true);
    return 1;
  }
}

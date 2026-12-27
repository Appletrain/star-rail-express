// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import java.text.CollationKey;
import java.text.Collator;
import java.util.ArrayList;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
public class ListRoleInRoundCommand {
    public static void register(@NotNull CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("listGameRoles").requires(source -> source.hasPermission(2))
                .executes(ListRoleInRoundCommand::execute));
    }
    public static Component generateRoleInRoundText(ServerLevel level) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(level);
        WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(level);
        boolean first = true;
        var texts = Component.literal("");
        var rolecca = SRERoleWorldComponent.KEY.get(level);
        Collator collator = Collator.getInstance();
        // This also runs on the safe-time transition tick. Evaluate the sort keys
        // once per player and never retain role or participation data across calls.
        record Row(ServerPlayer player, boolean alive, int type, CollationKey name) {}
        var players = new ArrayList<Row>(level.players().size());
        for (ServerPlayer player : level.players()) {
            players.add(new Row(player, GameUtils.isPlayerAliveAndSurvival(player),
                    RoleUtils.getRoleType(rolecca.getRole(player.getUUID())),
                    collator.getCollationKey(player.getScoreboardName())));
        }
        players.sort((a, b) -> {
            if (a.alive() != b.alive()) return a.alive() ? -1 : 1;
            if (a.type() != b.type()) return Integer.compare(b.type(), a.type());
            return a.name().compareTo(b.name());
        });
        for (Row row : players) {
            ServerPlayer player = row.player();
            boolean alive = row.alive();
            var role = gameWorldComponent.getRole(player);
            var name = RoleUtils.getRoleOrModifierNameWithColor(role);
            var modifierTexts = Component.literal("");
            var modifiers = worldModifierComponent.getModifiers(player);
            if (!modifiers.isEmpty()) {
                modifierTexts = (ComponentUtils.formatList(modifiers,
                        modifier -> Component.translatable("[%s]", modifier.getName(false)).withColor(modifier.color))).copy();
            }
            texts = texts.append(Component.translatable((first ? "" : "\n") + "%s %s: %s%s",
                                    (alive ? Component.literal("[Alive]").withStyle(ChatFormatting.GREEN)
                                            : Component.literal("[Dead]").withStyle(ChatFormatting.RED)),
                                    player.getName().copy().withStyle(ChatFormatting.WHITE), name, modifierTexts)
                            .withStyle(ChatFormatting.GRAY));
            first = false;
        }
        return texts;
    }
    private static int execute(CommandContext<CommandSourceStack> ctx) {
        var source = ctx.getSource();
        var level = source.getLevel();
        if (level == null)
            level = source.getServer().overworld();
        final var resultTexts = Component.literal("")
                .append(Component.literal("Roles:\n").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
                .append(generateRoleInRoundText(level));
        source.sendSuccess(() -> resultTexts, false);
        return 1;
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.command;
import com.google.common.collect.ImmutableList;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import java.util.Collection;
public class PoisonCommand {
    private static final String TYPE_NORMAL = "normal";
    private static final String TYPE_FAKE = "fake";
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:poison").requires(source -> source.hasPermission(2))
                .then(buildType(TYPE_NORMAL, false)).then(buildType(TYPE_FAKE, true)));
    }
    private static LiteralArgumentBuilder<CommandSourceStack> buildType(String type, boolean fake) {
        LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set")
                .then(Commands.argument("ticks", IntegerArgumentType.integer(1))
                        .executes(ctx -> doSet(ctx, fake, ImmutableList.of(ctx.getSource().getPlayerOrException()),
                                ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> doSet(ctx, fake, EntityArgument.getPlayers(ctx, "targets"),
                                        ctx.getSource().getPlayerOrException()))
                                .then(Commands.argument("poisoner", EntityArgument.player())
                                        .executes(ctx -> doSet(ctx, fake, EntityArgument.getPlayers(ctx, "targets"),
                                                EntityArgument.getPlayer(ctx, "poisoner")))))
                );
        LiteralArgumentBuilder<CommandSourceStack> get = Commands.literal("get")
                .executes(ctx -> doGet(ctx, fake, ImmutableList.of(ctx.getSource().getPlayerOrException())))
                .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> doGet(ctx, fake, EntityArgument.getPlayers(ctx, "targets"))));
        LiteralArgumentBuilder<CommandSourceStack> clear = Commands.literal("clear")
                .executes(ctx -> doClear(ctx, fake, ImmutableList.of(ctx.getSource().getPlayerOrException())))
                .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> doClear(ctx, fake, EntityArgument.getPlayers(ctx, "targets"))));
        LiteralArgumentBuilder<CommandSourceStack> trigger = Commands.literal("trigger")
                .executes(ctx -> doTrigger(ctx, fake, ImmutableList.of(ctx.getSource().getPlayerOrException())))
                .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> doTrigger(ctx, fake, EntityArgument.getPlayers(ctx, "targets"))));
        return Commands.literal(type).then(set).then(get).then(clear).then(trigger);
    }
    private static int doSet(CommandContext<CommandSourceStack> ctx, boolean fake, Collection<ServerPlayer> targets,
            ServerPlayer poisoner) {
        int ticks = IntegerArgumentType.getInteger(ctx, "ticks");
        int applied = 0;
        for (ServerPlayer e : targets) {
            SREPlayerPoisonComponent c = SREPlayerPoisonComponent.KEY.get(e);
            if (fake) {
                c.setFakePoisonTicks(ticks, poisoner.getUUID());
            } else { c.setPoisonTicks(ticks, poisoner.getUUID()); }
            applied++;
        }
        feedback(ctx, Component.translatable(
                fake ? "commands.sre.poison.fake.set" : "commands.sre.poison.normal.set", applied, ticks));
        return applied;
    }
    private static int doGet(CommandContext<CommandSourceStack> ctx, boolean fake, Collection<ServerPlayer> targets) {
        MutableComponent out = Component.translatable(
                fake ? "commands.sre.poison.fake.get.header" : "commands.sre.poison.normal.get.header")
                .withStyle(ChatFormatting.GREEN);
        for (ServerPlayer e : targets) {
            SREPlayerPoisonComponent c = SREPlayerPoisonComponent.KEY.get(e);
            boolean isFake = c.fakePoison;
            String kind = isFake ? "commands.sre.poison.fake.label" : "commands.sre.poison.normal.label";
            out.append(Component.translatable("commands.sre.poison.get.entry", e.getName().getString(),
                    Component.translatable(kind), c.poisonTicks));
        }
        ctx.getSource().sendSuccess(() -> out, true);
        return 1;
    }
    private static int doClear(CommandContext<CommandSourceStack> ctx, boolean fake, Collection<ServerPlayer> targets) {
        int cleared = 0;
        for (ServerPlayer e : targets) {
            SREPlayerPoisonComponent c = SREPlayerPoisonComponent.KEY.get(e);
            if (fake == c.fakePoison && c.poisonTicks > 0) {
                c.init();
                cleared++;
            }
        }
        feedback(ctx, Component.translatable(
                fake ? "commands.sre.poison.fake.clear" : "commands.sre.poison.normal.clear", cleared));
        return 1;
    }
    private static int doTrigger(CommandContext<CommandSourceStack> ctx, boolean fake, Collection<ServerPlayer> targets) {
        int triggered = 0;
        for (ServerPlayer e : targets) {
            SREPlayerPoisonComponent c = SREPlayerPoisonComponent.KEY.get(e);
            if (fake == c.fakePoison && c.poisonTicks > 0) {
                c.fakePoison = false;
                c.poisonTicks = 1;
                c.sync();
                triggered++;
            }
        }
        feedback(ctx, Component.translatable(
                fake ? "commands.sre.poison.fake.trigger" : "commands.sre.poison.normal.trigger", triggered));
        return 1;
    }
    private static void feedback(CommandContext<CommandSourceStack> ctx, Component msg) {
        ctx.getSource().sendSuccess(() -> Component.empty().append(msg).withStyle(ChatFormatting.GREEN), true);
    }
}

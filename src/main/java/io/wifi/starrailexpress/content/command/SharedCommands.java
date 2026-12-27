// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import java.util.function.Predicate;

/** Brigadier merges equal names without replacing the first node's requirement.
 * Keep each branch's original requirements on its descendants, including redirects. */
public final class SharedCommands {
    private SharedCommands() {}

    public static <S> void register(CommandDispatcher<S> dispatcher, LiteralArgumentBuilder<S> branch) {
        dispatcher.getRoot().addChild(protect(branch.build(), source -> true));
    }

    private static <S> CommandNode<S> protect(CommandNode<S> node, Predicate<S> parent) {
        Predicate<S> access = parent.and(node.getRequirement());
        ArgumentBuilder<S, ?> copy = node.createBuilder().requires(access);
        if (node.getCommand() != null) {
            copy.executes(context -> access.test(context.getSource()) ? node.getCommand().run(context) : 0);
        }
        for (var child : node.getChildren()) copy.then(protect(child, access));
        return copy.build();
    }
}

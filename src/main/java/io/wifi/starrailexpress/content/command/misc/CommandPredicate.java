// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.command.misc;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
@FunctionalInterface
public interface CommandPredicate {
    boolean test(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException;
}

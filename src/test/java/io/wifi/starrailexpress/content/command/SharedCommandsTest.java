package io.wifi.starrailexpress.content.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SharedCommandsTest {
    @Test void mergedRemoveRetainsIndependentMapAndSettingPermissions() throws Exception {
        var commands = new CommandDispatcher<Integer>();
        SharedCommands.register(commands, literal("area").requires(level -> level >= 2)
                .then(literal("remove").then(literal("setting").executes(ctx -> 1))));
        SharedCommands.register(commands, literal("area").requires(level -> level >= 2)
                .then(literal("remove").requires(level -> level >= 3).then(literal("map").executes(ctx -> 2))));
        assertEquals(1, commands.execute("area remove setting", 2));
        assertThrows(CommandSyntaxException.class, () -> commands.execute("area remove map", 2));
        assertEquals(2, commands.execute("area remove map", 3));
    }

    private static LiteralArgumentBuilder<Integer> literal(String name) { return LiteralArgumentBuilder.literal(name); }
}

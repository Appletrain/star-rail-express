// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.register;
import org.agmas.noellesroles.commands.*;
public class NRCommandRegister {
    public static void registerCommands() {
        BroadcastCommand.register();
        NewspaperCommand.register();
        AdminFreeCamCommand.register();
        SetRoleMaxCommand.register();
        NoellesrolesConfigCommand.register();
        VTCommand.register();
        org.agmas.noellesroles.commands.HeliumCommand.register();
        ExtraItemsManagerCommand.register();
        RoomCommand.register();
        StuckCommand.register();
        DisplayItemCommand.register();
        GoodsManagerCommand.register();
        DynamicShopCommand.register();
        WheelchairFieldItemCommand.register();
        GamblerMiracleCommand.register();
        EggClearCommand.register();
        MurderTimeCommand.register();
        org.agmas.noellesroles.commands.InfectedCommand.register();
    }
}

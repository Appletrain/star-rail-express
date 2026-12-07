// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.utils;
import io.wifi.starrailexpress.util.CantRightClickBlocks;
public class RightClickBlockManager {
    public static void init() {
        CantRightClickBlocks.CANNOT_INTERACT_IDS.add("supplementaries:doormat");
        CantRightClickBlocks.CANNOT_INTERACT_IDS.add("handcrafted:oven");
    }
}

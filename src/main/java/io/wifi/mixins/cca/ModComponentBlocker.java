// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.mixins.cca;
import org.ladysnake.cca.api.v3.entity.EntityComponentFactoryRegistry;
import org.ladysnake.cca.api.v3.scoreboard.ScoreboardComponentFactoryRegistry;
import org.ladysnake.cca.api.v3.world.WorldComponentFactoryRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
@Mixin(targets = "dev.doctor4t.wathe.cca.WatheComponents", remap = false)
public class ModComponentBlocker {
    @Overwrite(remap = false)
    public void registerWorldComponentFactories(WorldComponentFactoryRegistry registry) {
    }
    @Overwrite(remap = false)
    public void registerEntityComponentFactories(EntityComponentFactoryRegistry registry) {
    }
    @Overwrite(remap = false)
    public void registerScoreboardComponentFactories(ScoreboardComponentFactoryRegistry registry) {
    }
}

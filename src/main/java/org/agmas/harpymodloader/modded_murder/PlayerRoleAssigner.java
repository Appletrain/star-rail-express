// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.harpymodloader.modded_murder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import java.util.Collections;
import java.util.List;
public class PlayerRoleAssigner {
    public static Player pickByInverseWeightAndRemove(List<ServerPlayer> candidates, int roleType) {
        Collections.shuffle(candidates);
        Player selected = pickByInverseWeight(candidates, roleType);
        candidates.remove(selected);
        return selected;
    }
    public static Player pickByInverseWeight(List<ServerPlayer> candidates, int roleType) {
        if (candidates.isEmpty())
            return null;
        Collections.shuffle(candidates);
        double[] inverseWeights = new double[candidates.size()];
        double total = 0.0;
        for (int i = 0; i < candidates.size(); i++) {
            double w = PlayerRoleWeightManager.getRoleWeightPercent(candidates.get(i), roleType) * 100;
            if (w <= 0.5)
                w = 0;
            inverseWeights[i] = w;
            total += w;
        }
        double rand = Math.random() * total;
        double cumulative = 0.0;
        for (int i = 0; i < candidates.size(); i++) {
            cumulative += inverseWeights[i];
            if (rand < cumulative) { return candidates.get(i); }
        }
        return candidates.get(candidates.size() - 1);
    }
}

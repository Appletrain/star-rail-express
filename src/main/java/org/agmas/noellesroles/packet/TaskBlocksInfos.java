// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.packet;
import com.google.gson.Gson;
import net.minecraft.core.BlockPos;
import org.agmas.noellesroles.Noellesroles;
import java.util.ArrayList;
import java.util.HashMap;
public class TaskBlocksInfos {
    public ArrayList<TaskBlocksInfo> infos;
    public static final Gson gson = new Gson();
    public TaskBlocksInfos(HashMap<BlockPos, Integer> taskBlocks) {
        ArrayList<TaskBlocksInfo> arrs = new ArrayList<>();
        for (var set : taskBlocks.entrySet()) {
            BlockPos pos = set.getKey();
            int type = set.getValue();
            var blockInfo = new TaskBlocksInfo(pos, type);
            arrs.add(blockInfo);
        }
        this.infos = arrs;
    }
    public TaskBlocksInfos(String jsonData) {
        this.infos = new ArrayList<>();
        try {
            var result = gson.fromJson(jsonData, this.getClass());
            if (result != null && result.infos != null) {
                this.infos = result.infos;
            }
        } catch (Exception e) {
            Noellesroles.LOGGER.error("Failed to parse TaskBlocksInfos", e);
        }
    }
    public TaskBlocksInfos(ArrayList<TaskBlocksInfo> infos) { this.infos = infos != null ? infos : new ArrayList<>(); }
    public HashMap<BlockPos, Integer> getTaskBlockInfosMap() {
        HashMap<BlockPos, Integer> taskBlocks = new HashMap<>();
        if (this.infos == null) return taskBlocks;
        for (var info : this.infos) {
            if (info != null && info.pos != null) {
                taskBlocks.put(new BlockPos(info.pos), info.type);
            }
        }
        return taskBlocks;
    }
    public String getStringBuf() {
        String resultStr = "";
        resultStr = gson.toJson(this);
        return resultStr;
    }
}

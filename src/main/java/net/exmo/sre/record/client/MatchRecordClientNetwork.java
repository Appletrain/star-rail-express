// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.record.client;
import net.exmo.sre.record.MatchRecord;
import net.exmo.sre.record.network.RecordListRequestC2SPayload;
import net.exmo.sre.record.network.RecordListS2CPayload;
import net.exmo.sre.record.network.RecordReplayRequestC2SPayload;
import net.exmo.sre.record.network.RecordReplayS2CPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import java.util.List;
public final class MatchRecordClientNetwork {
    private MatchRecordClientNetwork() {
    }
    public static void registerClientReceivers() {
        ClientPlayNetworking.registerGlobalReceiver(RecordListS2CPayload.ID, (payload, context) -> {
            List<MatchRecord.Summary> summaries = MatchRecord.summaryListFromJson(payload.json());
            context.client().execute(() -> {
                ClientMatchRecordCache.applyWindow(payload.offset(), payload.total(), summaries);
                Minecraft client = context.client();
                if (client.screen instanceof MatchRecordsScreen recordsScreen) {
                    recordsScreen.onWindowUpdated();
                } else { client.setScreen(MatchRecordsScreen.open(null)); }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(RecordReplayS2CPayload.ID, (payload, context) -> {
            String json = payload.json();
            context.client().execute(() -> {
                Minecraft client = context.client();
                if (json == null || json.isEmpty()) {
                    if (client.player != null) {
                        client.player.displayClientMessage(Component.translatable("screen.sre.records.replay_missing"), false);
                    }
                    return;
                }
                MatchRecord record = MatchRecord.fromJson(json);
                if (record == null) { return; }
                ClientMatchRecordCache.putRecord(record);
                if (client.screen instanceof MatchRecordsScreen recordsScreen) {
                    recordsScreen.showRecord(record);
                } else {
                    ClientMatchRecordCache.resetWindows();
                    client.setScreen(MatchRecordsScreen.openRecord(record));
                    requestWindow(0, MatchRecordsScreen.PAGE_SIZE);
                }
            });
        });
    }
    public static void requestWindow(int offset, int limit) {
        if (ClientPlayNetworking.canSend(RecordListRequestC2SPayload.ID)) {
            ClientPlayNetworking.send(new RecordListRequestC2SPayload(offset, limit));
        }
    }
    public static void requestReplay(String matchId) {
        if (matchId != null && ClientPlayNetworking.canSend(RecordReplayRequestC2SPayload.ID)) {
            ClientPlayNetworking.send(new RecordReplayRequestC2SPayload(matchId));
        }
    }
}

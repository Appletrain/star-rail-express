// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.sponsor;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.PlushApi;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.syncrequests.SyncRequests;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
public final class SponsorManager {
    private static final char SUPPORTER_ICON = (char) 0xE780;
    private static volatile List<String> sponsorPlushNames = List.of();
    private SponsorManager() {
    }
    public static boolean hasSponsors() { return !sponsorPlushNames.isEmpty(); }
    public static List<String> getSponsorPlushNames() { return new ArrayList<>(sponsorPlushNames); }
    public static void fetchAsync(MinecraftServer server) {
        String url = SREConfig.instance().sponsorListUrl;
        if (url == null || url.isBlank()) {
            apply(server, List.of());
            return;
        }
        String trimmedUrl = url.trim();
        CompletableFuture.supplyAsync(() -> {
            try {
                return SyncRequests.sendGet(trimmedUrl);
            } catch (Exception e) {
                SRE.LOGGER.warn("[Sponsor] 拉取赞助者名单失败：{}", trimmedUrl, e);
                return null;
            }
        }).thenAccept(body -> {
            if (body == null) { return; }
            List<String> parsed = parse(body);
            server.execute(() -> apply(server, parsed));
        });
    }
    private static void apply(MinecraftServer server, List<String> rawNames) {
        List<String> withPlush = new ArrayList<>();
        for (String raw : rawNames) {
            String name = normalize(raw);
            if (name.isEmpty() || withPlush.contains(name)) { continue; }
            if (PlushApi.hasPlush(name)) { withPlush.add(name); }
        }
        sponsorPlushNames = List.copyOf(withPlush);
        if(rawNames.isEmpty()){ return; }
        SRE.LOGGER.info("[Sponsor] 赞助者名单已更新：{} 个原始条目，{} 个有对应 plush。", rawNames.size(), withPlush.size());
        if (server != null) { syncToAll(server); }
    }
    private static List<String> parse(String body) {
        List<String> result = new ArrayList<>();
        for (String line : body.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) { continue; }
            result.add(trimmed);
        }
        return result;
    }
    private static String normalize(String name) {
        if (name == null) { return ""; }
        return name.trim().toLowerCase(Locale.ROOT);
    }
    private static String cleanPlayerName(String name) {
        if (name == null) { return ""; }
        if (!name.isEmpty() && name.charAt(name.length() - 1) == SUPPORTER_ICON) {
            name = name.substring(0, name.length() - 1);
        }
        return normalize(name);
    }
    private static String pickPlushNameForPlayer(ServerPlayer player) {
        List<String> names = sponsorPlushNames;
        if (names.isEmpty()) { return null; }
        String self = cleanPlayerName(player.getName().getString());
        for (String s : names) {
            if (s.equals(self)) { return s; }
        }
        return names.get(player.getRandom().nextInt(names.size()));
    }
    public static ItemStack decorateIntroStack(ItemStack letter, ServerPlayer player) {
        String name = pickPlushNameForPlayer(player);
        if (name == null) { return letter; }
        Optional<Item> plush = PlushApi.getPlushForSkin(name);
        if (plush.isEmpty()) { return letter; }
        ItemStack stack = new ItemStack(plush.get());
        Component itemName = letter.get(DataComponents.ITEM_NAME);
        if (itemName != null) { stack.set(DataComponents.ITEM_NAME, itemName); }
        ItemLore lore = letter.get(DataComponents.LORE);
        if (lore != null) { stack.set(DataComponents.LORE, lore); }
        stack.set(SREDataComponentTypes.SPONSOR_INTRO, true);
        return stack;
    }
    public static void syncTo(ServerPlayer player) {
        ServerPlayNetworking.send(player, new SponsorListPayload(getSponsorPlushNames()));
    }
    public static void syncToAll(MinecraftServer server) {
        SponsorListPayload payload = new SponsorListPayload(getSponsorPlushNames());
        for (ServerPlayer p : server.getPlayerList().getPlayers()) { ServerPlayNetworking.send(p, payload); }
    }
}

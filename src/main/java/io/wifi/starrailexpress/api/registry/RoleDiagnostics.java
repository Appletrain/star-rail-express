package io.wifi.starrailexpress.api.registry;

import com.google.gson.*;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.wifi.starrailexpress.api.registry.RoleDataPackReloadListener.Entry;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import static net.minecraft.commands.Commands.*;

public final class RoleDiagnostics {
    private RoleDiagnostics() {}
    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) ->
            dispatcher.register(literal("sre").then(literal("role")
                .requires(s -> s.hasPermission(2) || s.getServer().isSingleplayer())
                .then(literal("inspect").then(argument("id", ResourceLocationArgument.id())
                    .executes(c -> inspect(c.getSource(), ResourceLocationArgument.getId(c, "id")))))
                .then(listCommand())
                .then(literal("dump").executes(c -> dump(c.getSource()))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> listCommand() {
        var root = literal("list");
        filters(root, Set.of());
        return root;
    }

    private static void filters(ArgumentBuilder<CommandSourceStack, ?> node, Set<String> used) {
        node.executes(c -> list(c.getSource(),
                used.contains("mod") ? StringArgumentType.getString(c, "mod") : "",
                used.contains("status") ? StringArgumentType.getString(c, "status") : "",
                used.contains("faction") ? ResourceLocationArgument.getId(c, "faction") : null));
        for (String key : List.of("mod", "status", "faction")) {
            if (used.contains(key)) continue;
            var next = new HashSet<>(used);
            next.add(key);
            var value = key.equals("faction") ? argument(key, ResourceLocationArgument.id())
                    : argument(key, StringArgumentType.word());
            filters(value, next);
            node.then(literal("--" + key).then(value));
        }
    }

    private static JsonObject describe(Entry row, boolean pending) {
        JsonObject out = new JsonObject();
        out.addProperty("roleId", row.id().toString());
        out.addProperty("status", pending && row.definition() != null ? "PENDING_RELOAD" : row.status());
        out.addProperty("codeProvider", row.codeProvider());
        out.addProperty("errorDetail", row.errorDetail());
        var lineage = new JsonArray();
        row.lineage().forEach(lineage::add);
        out.add("sourcePackId", lineage);
        var asset = RoleAssets.get(row.id());
        var warnings = RoleAssets.audit(row.id());
        if (asset != null || !warnings.isEmpty()) {
            var client = new JsonObject();
            if (asset != null) client.addProperty("sourcePackId", asset.sourcePack());
            client.addProperty("path", "assets/" + row.id().getNamespace() + "/sre_roles/" + row.id().getPath() + ".json");
            var issues = new JsonArray();
            warnings.forEach(issues::add);
            client.add("warnings", issues);
            out.add("clientAssets", client);
        }
        if (row.definition() != null) {
            out.add("definition", row.data());
            var handlers = new JsonObject();
            row.definition().skills().forEach(skill -> handlers.addProperty(skill.handler().toString(),
                    SreRoleRegistries.provenanceOf(SreRoleRegistries.ROLE_SKILL_HANDLER, skill.handler())));
            out.add("handlers", handlers);
            row.definition().winPredicate().ifPresent(id -> out.addProperty("winPredicateProvider",
                    SreRoleRegistries.provenanceOf(SreRoleRegistries.WIN_PREDICATE, id)));
            var componentProviders = new JsonObject();
            var types = SreRoleRegistries.ROLE_COMPONENT_TYPE;
            var ids = new TreeSet<ResourceLocation>();
            for (var component : row.definition().components()) {
                var id = types.getKey(component.type());
                if (id != null) ids.add(id);
            }
            ids.forEach(id -> componentProviders.addProperty(id.toString(), SreRoleRegistries.provenanceOf(types, id)));
            out.add("componentProviders", componentProviders);
        }
        return out;
    }
    private static void say(CommandSourceStack s, String text) {
        s.sendSuccess(() -> Component.literal(text), false);
    }
    private static int inspect(CommandSourceStack s, ResourceLocation id) {
        var canonical = RolePacks.canonical(id);
        var row = RolePacks.active().entries().get(canonical);
        var pending = RolePacks.pending() == null ? null : RolePacks.pending().get(canonical);
        if (row == null && pending == null) {
            s.sendFailure(Component.literal("Unknown role " + id));
            return 0;
        }
        if (row != null) say(s, describe(row, false).toString());
        if (pending != null) say(s, describe(pending, true).toString());
        say(s, "sha256 " + snapshotHash());
        return 1;
    }
    /** Digest of the gameplay data shared by both sides, independent of local pack names and assets. */
    public static String snapshotHash() {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            RolePacks.active().entries().forEach((id, row) -> {
                if (row.data() != null) digest.update((id + "=" + row.data() + "\n").getBytes(StandardCharsets.UTF_8));
            });
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static int list(CommandSourceStack s, String mod, String status, ResourceLocation faction) {
        int count = 0;
        for (var row : report()) {
            if (!mod.isEmpty() && !row.get("codeProvider").getAsString().startsWith(mod + "@")
                    && !row.get("roleId").getAsString().startsWith(mod + ":")) continue;
            if (!status.isEmpty() && !status.equalsIgnoreCase(row.get("status").getAsString())) continue;
            if (faction != null && (!row.has("definition") ||
                    !row.getAsJsonObject("definition").get("faction").getAsString().equals(faction.toString()))) continue;
            say(s, summary(row));
            count++;
        }
        return count;
    }
    private static String summary(JsonObject row) {
        return row.get("roleId").getAsString() + " " + row.get("status").getAsString() + " "
                + row.get("codeProvider").getAsString() + " " + row.get("errorDetail").getAsString();
    }
    private static List<JsonObject> report() {
        List<JsonObject> rows = new ArrayList<>();
        RolePacks.active().entries().values().forEach(row -> rows.add(describe(row, false)));
        if (RolePacks.pending() != null) RolePacks.pending().values().forEach(row -> rows.add(describe(row, true)));
        return rows;
    }
    private static int dump(CommandSourceStack source) {
        try {
            var rows = report();
            var path = Files.createDirectories(source.getServer().getServerDirectory().resolve("logs"));
            var json = new GsonBuilder().setPrettyPrinting().create();
            String hash = snapshotHash();
            Files.writeString(path.resolve("sre-role-registry-report.json"), json.toJson(Map.of("sha256", hash, "roles", rows)));
            StringBuilder md = new StringBuilder("# Role registry\n\nSHA-256 ").append(hash).append("\n");
            for (var row : rows) md.append("\n## ").append(summary(row)).append("\n\n```json\n")
                    .append(json.toJson(row)).append("\n```\n");
            Files.writeString(path.resolve("sre-role-registry-report.md"), md);
            say(source, "logs/sre-role-registry-report.{json,md} (" + rows.size() + ")");
            return rows.size();
        } catch (IOException error) {
            source.sendFailure(Component.literal(error.toString()));
            return 0;
        }
    }
}

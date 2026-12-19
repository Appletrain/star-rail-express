package io.wifi.starrailexpress.client;

import com.google.gson.*;
import io.wifi.starrailexpress.api.RoleMethodDispatcher;
import io.wifi.starrailexpress.api.registry.*;
import io.wifi.starrailexpress.client.gui.RoleAnnouncementTexts;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.resource.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.sounds.SoundEvent;
import org.slf4j.LoggerFactory;
import java.util.*;

public final class RoleClientAssets implements SimpleSynchronousResourceReloadListener {
    private static final Map<ResourceLocation, RoleClientBootstrap.HudWidget> HUD = new HashMap<>();

    private static final Map<ResourceLocation, ClientRoleController> CONTROLLERS = new LinkedHashMap<>();
    private static volatile List<ClientRoleController> controllers = List.of();
    public static List<ClientRoleController> controllers() { return controllers; }

    public interface Session {
        Object service();
        void commit();
        void rollback();
    }

    private static boolean bootstrapped;

    /** The same Fabric discovery pass runs with or without the optional Core services. */
    public static synchronized void bootstrapExtensions(java.util.function.Function<String, Session> open) {
        if (bootstrapped) return;
        bootstrapped = true;
        var entries = new ArrayList<>(FabricLoader.getInstance()
                .getEntrypointContainers(RoleClientBootstrap.KEY, RoleClientBootstrap.class));
        entries.sort(Comparator.comparing((net.fabricmc.loader.api.entrypoint.EntrypointContainer<RoleClientBootstrap> e) ->
                e.getProvider().getMetadata().getId()).thenComparing(e -> String.valueOf(e.getDefinition())));
        for (var entry : entries) {
            var id = entry.getProvider().getMetadata().getId();
            try {
                var bootstrap = entry.getEntrypoint();
                register(bootstrap, open == null ? null : open.apply(id));
            } catch (RuntimeException | LinkageError | AssertionError failure) {
                LoggerFactory.getLogger("sre/roles").error("Client role provider {} {}", id, entry.getDefinition(), failure);
            }
        }
    }

    static void register(RoleClientBootstrap bootstrap, Session session) {
        var pendingControllers = new LinkedHashMap<ResourceLocation, ClientRoleController>();
        var pendingHud = new LinkedHashMap<ResourceLocation, RoleClientBootstrap.HudWidget>();
        var context = new RoleClientBootstrap.Context() {
            boolean closed;
            private void check() {
                if (closed) throw new IllegalStateException("Client role bootstrap scope closed");
            }
            @Override public <T> T service(Class<T> type) {
                check();
                return type.cast(Objects.requireNonNull(session, "Missing role service " + type).service());
            }
            @Override public void registerController(ResourceLocation id, ClientRoleController controller) {
                check();
                if (CONTROLLERS.containsKey(id) || pendingControllers.putIfAbsent(
                        Objects.requireNonNull(id), Objects.requireNonNull(controller)) != null)
                    throw new IllegalArgumentException("Duplicate role controller " + id);
            }
            @Override public void hud(ResourceLocation id, RoleClientBootstrap.HudWidget widget) {
                check();
                if (HUD.containsKey(id) || pendingHud.putIfAbsent(
                        Objects.requireNonNull(id), Objects.requireNonNull(widget)) != null)
                    throw new IllegalArgumentException("Duplicate role HUD " + id);
            }
        };
        try {
            bootstrap.register(context);
            context.closed = true;
            if (session != null) session.commit();
        } catch (RuntimeException | Error failure) {
            if (session != null) {
                try {
                    session.rollback();
                } catch (RuntimeException | LinkageError | AssertionError secondary) {
                    if (secondary != failure) failure.addSuppressed(secondary);
                }
            }
            throw failure;
        } finally {
            context.closed = true;
        }
        HUD.putAll(pendingHud);
        if (!pendingControllers.isEmpty()) {
            CONTROLLERS.putAll(pendingControllers);
            controllers = List.copyOf(CONTROLLERS.values());
            try {
                net.minecraft.client.KeyMapping.resetMapping();
            } catch (RuntimeException | LinkageError | AssertionError failure) {
                LoggerFactory.getLogger("sre/roles").error("Client role controllers committed, key mapping refresh failed", failure);
            }
        }
    }

    public static void initialize() {
        if (!RolePacks.hasExtensionHost()) bootstrapExtensions(null);
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new RoleClientAssets());
        ClientPlayNetworking.registerGlobalReceiver(RoleCatalogSync.TYPE, (payload, ctx) -> {
            var connection = ctx.player().connection;
            ctx.client().execute(() -> {
                if (ctx.client().getConnection() != connection) return;
                payload.apply();
                RoleAnnouncementTexts.initialize();
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(RoleSkillCue.TYPE, (payload, ctx) -> {
            var player = ctx.player();
            ctx.client().execute(() -> {
                if (ctx.client().player != player) return;
                var asset = RoleAssets.get(payload.role());
                if (asset == null) return;
                var sound = sound(asset.skillActivate());
                if (sound != null) ctx.client().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1.0F));
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> RolePacks.disconnect());
        HudRenderCallback.EVENT.register((graphics, time) -> {
            var client = Minecraft.getInstance();
            if (client.player == null || client.options.hideGui || HUD.isEmpty()) return;
            var role = RoleMethodDispatcher.getCurrentRole(client.player);
            if (role == null) return;
            var asset = RoleAssets.get(role.identifier());
            if (asset == null || asset.hud() == null) return;
            var widget = HUD.get(asset.hud());
            if (widget != null) widget.draw(graphics, time.getGameTimeDeltaPartialTick(false));
        });
    }

    @Override public ResourceLocation getFabricId() { return ResourceLocation.parse("starrailexpress:role_assets"); }

    @Override public void onResourceManagerReload(ResourceManager manager) {
        Map<ResourceLocation, RoleAssets> values = new HashMap<>();
        Map<ResourceLocation, List<String>> issues = new HashMap<>();
        Set<String> chinese = chineseTranslations(manager);
        manager.listResources("sre_roles", key -> key.getPath().endsWith(".json")).forEach((path, resource) -> {
            var id = RoleDataPackReloadListener.key(path);
            try (var reader = resource.openAsReader()) {
                var asset = RoleAssets.decode(id, JsonParser.parseReader(reader).getAsJsonObject(), resource.sourcePackId());
                var warnings = new ArrayList<String>();
                for (String key : List.of(asset.name(), asset.intro(), asset.announcement())) {
                    if (!chinese.contains(key)) warnings.add("Missing zh_cn translation " + key);
                }
                if (asset.hud() != null && !HUD.containsKey(asset.hud())) warnings.add("Unknown hud_widget " + asset.hud());
                checkTexture(manager, asset.badge(), "badge_icon", warnings);
                checkTexture(manager, asset.portrait(), "portrait", warnings);
                checkSound(asset.revealStinger(), "reveal_stinger", warnings);
                checkSound(asset.skillActivate(), "skill_activate", warnings);
                if (!warnings.isEmpty()) issues.put(id, warnings);
                values.put(id, asset);
            } catch (Exception error) {
                issues.put(id, List.of("Invalid " + path + " in " + resource.sourcePackId() + " (" + error + ")"));
                LoggerFactory.getLogger("sre/roles").warn("Invalid role asset {} in {}", path, resource.sourcePackId(), error);
            }
        });
        RoleAssets.apply(values, issues);
        RoleAnnouncementTexts.initialize();
    }

    private static Set<String> chineseTranslations(ResourceManager manager) {
        var keys = new HashSet<String>();
        manager.listResourceStacks("lang", path -> path.getPath().equals("lang/zh_cn.json")).forEach((path, stack) -> {
            for (var resource : stack) {
                try (var reader = resource.openAsReader()) {
                    var data = JsonParser.parseReader(reader).getAsJsonObject();
                    data.entrySet().forEach(entry -> {
                        var value = entry.getValue();
                        if (value.isJsonPrimitive() && !value.getAsString().isBlank()) keys.add(entry.getKey());
                    });
                } catch (Exception error) {
                    LoggerFactory.getLogger("sre/roles").warn("Could not audit {} in {}", path, resource.sourcePackId(), error);
                }
            }
        });
        return keys;
    }

    private static void checkTexture(ResourceManager manager, ResourceLocation id, String field, List<String> warnings) {
        if (id != null && manager.getResource(id).isEmpty()) warnings.add("Missing texture " + field + "=" + id);
    }

    private static void checkSound(ResourceLocation id, String field, List<String> warnings) {
        if (id != null && sound(id) == null) warnings.add("Missing sound " + field + "=" + id);
    }

    private static SoundEvent sound(ResourceLocation id) {
        if (id == null || Minecraft.getInstance().getSoundManager().getSoundEvent(id) == null) return null;
        return SoundEvent.createVariableRangeEvent(id);
    }

    public static SoundEvent revealSound(ResourceLocation role, SoundEvent fallback) {
        var asset = RoleAssets.get(role);
        var sound = asset == null ? null : sound(asset.revealStinger());
        return sound == null ? fallback : sound;
    }
}

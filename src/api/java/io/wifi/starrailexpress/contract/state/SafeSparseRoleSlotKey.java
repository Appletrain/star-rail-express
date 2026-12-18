package io.wifi.starrailexpress.contract.state;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * 读写严格物理分离的第二代/第三代安全稀疏槽位键（根治客户端只读渲染隐式分配脏状态 Bug）。
 *
 * <p>问题背景：旧版 {@code SparseRoleSlotKey#get(player)} / {@code maybeGet(player)} 在槽位不存在时会隐式构造默认实例并塞入组件 Map，
 * 当客户端 HUD 或 {@code PlayerRenderer} 在每帧渲染中调用时，会在客户端凭空制造未同步的脏槽位，且在单机 IntegratedServer 下存在跨线程并发写风险。
 *
 * <p>安全设计：
 * <ul>
 *   <li>{@link #peek(Player)} / {@link #getOrDefault(Player)}：100% 纯只读查询，绝不修改底层 Map，客户端渲染线程任意高频调用零副作用。</li>
 *   <li>{@link #getOrCreate(ServerPlayer)}：签名级限定仅服务端 {@link ServerPlayer} 可调，且强制校验位于服务端主线程。</li>
 * </ul>
 */
public final class SafeSparseRoleSlotKey<T> {

    public interface SlotStorageBackend {
        <V> @Nullable V peekSlot(Player player, ResourceLocation slotId, Class<V> type);

        <V> V getOrCreateServerSlot(ServerPlayer player, ResourceLocation slotId, Supplier<V> factory);

        void removeServerSlot(ServerPlayer player, ResourceLocation slotId);
    }

    private static volatile @Nullable SlotStorageBackend backend;

    private final ResourceLocation slotId;
    private final Class<T> valueType;
    private final Supplier<T> defaultFactory;
    private final @Nullable T immutableFallbackSnapshot;

    private SafeSparseRoleSlotKey(
            ResourceLocation slotId,
            Class<T> valueType,
            Supplier<T> defaultFactory,
            @Nullable T immutableFallbackSnapshot
    ) {
        this.slotId = Objects.requireNonNull(slotId, "slotId");
        this.valueType = Objects.requireNonNull(valueType, "valueType");
        this.defaultFactory = Objects.requireNonNull(defaultFactory, "defaultFactory");
        this.immutableFallbackSnapshot = immutableFallbackSnapshot;
    }

    public static <T> SafeSparseRoleSlotKey<T> create(
            ResourceLocation slotId,
            Class<T> valueType,
            Supplier<T> defaultFactory,
            T immutableFallbackSnapshot
    ) {
        return new SafeSparseRoleSlotKey<>(slotId, valueType, defaultFactory,
                Objects.requireNonNull(immutableFallbackSnapshot, "immutableFallbackSnapshot"));
    }

    /** A player-bound slot uses its registered factory and has no shared default player. */
    public static <T> SafeSparseRoleSlotKey<T> forRegistered(ResourceLocation slotId, Class<T> valueType) {
        return new SafeSparseRoleSlotKey<>(slotId, valueType, () -> {
            throw new IllegalStateException("Missing registered slot " + slotId);
        }, null);
    }

    public static void installBackend(SlotStorageBackend storageBackend) {
        backend = Objects.requireNonNull(storageBackend, "storageBackend");
    }

    public ResourceLocation slotId() {
        return slotId;
    }

    /** 纯只读探针：缺失时直接返回 null，绝不分配槽位、绝不触发脏标记（HUD / Renderer 首选） */
    public @Nullable T peek(Player player) {
        SlotStorageBackend active = backend;
        return active == null ? null : active.peekSlot(player, slotId, valueType);
    }

    public Optional<T> peekOptional(Player player) {
        return Optional.ofNullable(peek(player));
    }

    /** 纯只读安全回退：缺失时返回预构建的不可变默认快照，不写入底层容器 */
    public T getOrDefault(Player player) {
        T existing = peek(player);
        if (existing != null) return existing;
        if (immutableFallbackSnapshot == null) {
            throw new IllegalStateException("Player-bound slot has no shared fallback, use peek: " + slotId);
        }
        return immutableFallbackSnapshot;
    }

    void requireServerThread(@Nullable BlockableEventLoop<?> server, String operation) {
        if (server == null || !server.isSameThread()) {
            throw new IllegalStateException(
                    "SafeSparseRoleSlotKey#" + operation + "(" + slotId + ") must only be invoked on the Server thread, "
                            + "current thread: " + Thread.currentThread().getName()
            );
        }
    }

    /** 服务端主线程权威写入/分配入口：在渲染线程误调时立即抛出 IllegalStateException 快速暴露线程越界 */
    public T getOrCreate(ServerPlayer serverPlayer) {
        requireServerThread(serverPlayer.getServer(), "getOrCreate");
        SlotStorageBackend active = Objects.requireNonNull(backend, "SlotStorageBackend not initialized");
        return valueType.cast(active.getOrCreateServerSlot(serverPlayer, slotId, defaultFactory));
    }

    public void clear(ServerPlayer serverPlayer) {
        requireServerThread(serverPlayer.getServer(), "clear");
        SlotStorageBackend active = backend;
        if (active != null) {
            active.removeServerSlot(serverPlayer, slotId);
        }
    }
}

package io.wifi.starrailexpress.contract.world;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * L1 餐盘与托盘容器通用附着物注册中心（置于 sourceSets.api）。
 *
 * <p>在 L1 {@code PlateTrayBlockEntity} 与 {@code PlatterBlock} 内部维护
 * {@code Map<ResourceLocation, CompoundTag> attachedSubstances}，原生驱动服务端下药/食用与客户端孢子/烟雾粒子，
 * 一次性删除 L1 调酒师硬编码及 L4 fengliang 的全部 6 个餐盘 Mixin：
 * {@code PlateTraySedativeMixin}, {@code PlatterBlockSedativeMixin},
 * {@code PlateTrayMushroomMixin}, {@code PlatterBlockMushroomMixin},
 * {@code SilentHunterPlatePoisonMixin}, {@code PlateTrayMushroomClientMixin}。
 */
public final class PlatterSubstanceRegistry {

    private static final Map<ResourceLocation, SubstanceSpec> REGISTRY = new ConcurrentHashMap<>();

    private PlatterSubstanceRegistry() {}

    public interface PlatterSubstanceAccess {
        boolean hasSubstance(ResourceLocation substanceId);

        @Nullable CompoundTag getSubstanceData(ResourceLocation substanceId);

        void attachSubstance(ResourceLocation substanceId, CompoundTag payload);

        void removeSubstance(ResourceLocation substanceId);

        Collection<ResourceLocation> activeSubstances();
    }

    public record SubstanceSpec(
            ResourceLocation substanceId,
            ApplyPredicate canApplyOnInteract,
            ApplyHandler onAppliedToPlatter,
            ConsumeHandler onPlatterConsumed,
            @Nullable ClientTickParticleHandler clientParticleHandler
    ) {}

    @FunctionalInterface
    public interface ApplyPredicate {
        boolean canApply(ServerPlayer actor, ItemStack heldStack, PlatterSubstanceAccess platter);
    }

    @FunctionalInterface
    public interface ApplyHandler {
        /** 返回写入餐盘该槽位的 NBT 数据（例如下毒者 UUID、致幻持续 Tick 数） */
        /** Null handles a rejected interaction without attaching data or falling through to vanilla. */
        @Nullable CompoundTag apply(ServerPlayer actor, ItemStack heldStack, PlatterSubstanceAccess platter);
    }

    @FunctionalInterface
    public interface ConsumeHandler {
        void onConsumed(ServerPlayer eater, ItemStack foodStack, CompoundTag substanceData);
    }

    @FunctionalInterface
    public interface ClientTickParticleHandler {
        void onClientTick(Level clientLevel, BlockPos pos, CompoundTag syncedData, RandomSource random);
    }

    public static void register(SubstanceSpec spec) {
        Objects.requireNonNull(spec, "spec");
        if (REGISTRY.putIfAbsent(spec.substanceId(), spec) != null) {
            throw new IllegalStateException("Duplicate PlatterSubstance registered: " + spec.substanceId());
        }
    }

    public static @Nullable SubstanceSpec get(ResourceLocation substanceId) {
        return REGISTRY.get(substanceId);
    }

    public static Collection<SubstanceSpec> allSpecs() {
        return Collections.unmodifiableCollection(REGISTRY.values());
    }
}

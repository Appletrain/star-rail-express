// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.constants;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.entity.EntityComponentFactoryRegistry;
import org.ladysnake.cca.api.v3.entity.EntityComponentInitializer;
import org.ladysnake.cca.api.v3.world.WorldComponentFactoryRegistry;
import org.ladysnake.cca.api.v3.world.WorldComponentInitializer;
import pro.fazeclan.river.stupid_express.modifier.allergist.cca.AllergistComponent;
import pro.fazeclan.river.stupid_express.modifier.cursed.cca.CursedComponent;
import pro.fazeclan.river.stupid_express.modifier.knight.cca.KnightComponent;
import pro.fazeclan.river.stupid_express.modifier.lovers.cca.LoversComponent;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import pro.fazeclan.river.stupid_express.modifier.secretive.cca.SecretiveComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.role.arsonist.cca.DousedPlayerComponent;
import pro.fazeclan.river.stupid_express.role.necromancer.cca.NecromancerComponent;
import java.util.Objects;
public class SEComponents implements EntityComponentInitializer, WorldComponentInitializer {
    public static final SparseRoleSlotKey<AllergistComponent> ALLERGIST = AllergistComponent.KEY;
    public static final SparseRoleSlotKey<CursedComponent> CURSED = CursedComponent.KEY;
    public static final SparseRoleSlotKey<KnightComponent> KNIGHT = KnightComponent.KEY;
    public static final SparseRoleSlotKey<LoversComponent> LOVERS = LoversComponent.KEY;
    public static final SparseRoleSlotKey<SecretiveComponent> SECRETIVE = SecretiveComponent.KEY;
    public static final SparseRoleSlotKey<SplitPersonalityComponent> SPLIT_PERSONALITY = SplitPersonalityComponent.KEY;
    public static final SparseRoleSlotKey<SkinSplitPersonalityComponent> SKIN_SPLIT_PERSONALITY = SkinSplitPersonalityComponent.KEY;
    public static final SparseRoleSlotKey<DousedPlayerComponent> DOUSED = DousedPlayerComponent.KEY;
    static {
        Objects.requireNonNull(ALLERGIST);
        Objects.requireNonNull(CURSED);
        Objects.requireNonNull(KNIGHT);
        Objects.requireNonNull(LOVERS);
        Objects.requireNonNull(SECRETIVE);
        Objects.requireNonNull(SPLIT_PERSONALITY);
        Objects.requireNonNull(SKIN_SPLIT_PERSONALITY);
        Objects.requireNonNull(DOUSED);
    }
    @Override public void registerEntityComponentFactories(EntityComponentFactoryRegistry registry) {}
    @Override public void registerWorldComponentFactories(WorldComponentFactoryRegistry registry) {
        registry.register(NecromancerComponent.KEY, NecromancerComponent::new);
        registry.register(RefugeeComponent.KEY, RefugeeComponent::new);
    }
}

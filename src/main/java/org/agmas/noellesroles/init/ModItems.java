// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;
import dev.doctor4t.ratatouille.util.registrar.ItemRegistrar;
import io.wifi.starrailexpress.api.ChargeableItemRegistry;
import io.wifi.starrailexpress.api.impl.KnifeChargeableItem;
import io.wifi.starrailexpress.index.DevItems;
import io.wifi.starrailexpress.index.TMMDescItems;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.item.*;
import org.agmas.noellesroles.content.item.charge_item.*;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static io.wifi.starrailexpress.game.GameConstants.getInTicks;
import static io.wifi.starrailexpress.index.TMMItems.*;
@SuppressWarnings("unchecked")
public class ModItems {
    public static final ItemRegistrar registrar = new ItemRegistrar(Noellesroles.MOD_ID);
    public static final Item ANTIDOTE = register(new AntidoteItem((new Item.Properties()).stacksTo(1)), "antidote",
            CONSUMABLES_GROUP);
    public static final Item REPAIR_TOOLBOX = register(new Item(new Item.Properties().stacksTo(4)),
            "repair_toolbox", REPAIR_MODE_GROUP);
    public static final Item SPARE_PARTS = register(new Item(new Item.Properties().stacksTo(16)),
            "spare_parts", REPAIR_MODE_GROUP);
    public static final Item RESCUE_FLARE = register(new Item(new Item.Properties().stacksTo(4)),
            "rescue_flare", ROLE_ITEMS_GROUP);
    public static final Item VENGEANCE_DERRINGER = register(new Item(new Item.Properties().stacksTo(1)),
            "vengeance_derringer", REPAIR_MODE_GROUP);
    public static final Item SANITY_MEDS = register(new Item(new Item.Properties().stacksTo(4)),
            "sanity_meds", REPAIR_MODE_GROUP);
    public static final Item EMF_READER = register(new Item(new Item.Properties().stacksTo(1)), "emf_reader", REPAIR_MODE_GROUP);
    public static final Item CRUCIFIX = register(new Item(new Item.Properties().stacksTo(2)), "crucifix", REPAIR_MODE_GROUP);
    public static final Item DEDUCTION_BOOK = register(new DeductionBookItem(new Item.Properties().stacksTo(1)),
            "deduction_book", ROLE_ITEMS_GROUP);
    public static final Item REASONER_COMPASS = register(new ReasonerCompassItem(new Item.Properties().stacksTo(1)),
            "reasoner_compass", ROLE_ITEMS_GROUP);
    public static final Item AREA_MAP = register(new AreaMapItem(new Item.Properties().stacksTo(1)), "area_map", TOOLS_GROUP);
    public static final Item FLARE = register(new FlareItem(new Item.Properties().stacksTo(8)), "flare", ROLE_ITEMS_GROUP);
    public static final Item REPAIR_MEDKIT = register(new Item(new Item.Properties().stacksTo(4)),
            "repair_medkit", REPAIR_MODE_GROUP);
    public static final Item HUNTER_CHAIN = register(new Item(new Item.Properties().stacksTo(1).durability(6)),
            "hunter_chain", REPAIR_MODE_GROUP);
    public static final Item HUNTER_WEAPON = register(new Item(new Item.Properties().stacksTo(1).durability(96)),
            "hunter_weapon", REPAIR_MODE_GROUP);
    public static final Item HUNTER_HAMMER = register(new Item(new Item.Properties().stacksTo(1).durability(84)),
            "hunter_hammer", REPAIR_MODE_GROUP);
    public static final Item HUNTER_HOOK = register(new Item(new Item.Properties().stacksTo(1).durability(88)),
            "hunter_hook", REPAIR_MODE_GROUP);
    public static final Item HUNTER_PLUGIN_LACERATION = register(new Item(new Item.Properties().stacksTo(4)),
            "hunter_plugin_laceration", REPAIR_MODE_GROUP);
    public static final Item HUNTER_PLUGIN_CONCUSSION = register(new Item(new Item.Properties().stacksTo(4)),
            "hunter_plugin_concussion", REPAIR_MODE_GROUP);
    public static final Item HUNTER_PLUGIN_TRACKING = register(new Item(new Item.Properties().stacksTo(4)),
            "hunter_plugin_tracking", REPAIR_MODE_GROUP);
    public static final Item HUNTER_PLUGIN_SUPPRESSION = register(new Item(new Item.Properties().stacksTo(4)),
            "hunter_plugin_suppression", REPAIR_MODE_GROUP);
    public static final Item HUNTER_PULSE = register(new Item(new Item.Properties().stacksTo(1)),
            "hunter_pulse", REPAIR_MODE_GROUP);
    public static final Item HUNTER_BLINK = register(new Item(new Item.Properties().stacksTo(1).durability(4)),
            "hunter_blink", REPAIR_MODE_GROUP);
    public static final Item HUNTER_JAMMER = register(new Item(new Item.Properties().stacksTo(1).durability(3)),
            "hunter_jammer", REPAIR_MODE_GROUP);
    public static final Item SMOKE_PELLET = register(new Item(new Item.Properties().stacksTo(8)),
            "smoke_pellet", REPAIR_MODE_GROUP);
    public static final Item DECOY_BEACON = register(new Item(new Item.Properties().stacksTo(4)),
            "decoy_beacon", REPAIR_MODE_GROUP);
    public static final Item ESCAPE_GRAPPLE = register(new Item(new Item.Properties().stacksTo(1).durability(3)),
            "escape_grapple", REPAIR_MODE_GROUP);
    public static final Item REPAIR_AREA_KEY = register(new Item(new Item.Properties().stacksTo(8)),
            "repair_area_key", REPAIR_MODE_GROUP);
    public static final Item REPAIR_OLD_KEY = register(new Item(new Item.Properties().stacksTo(4)),
            "repair_old_key", REPAIR_MODE_GROUP);
    public static final Item REPAIR_FUSE = register(new Item(new Item.Properties().stacksTo(4)),
            "repair_fuse", REPAIR_MODE_GROUP);
    public static final Item REPAIR_GEAR_HANDLE = register(new Item(new Item.Properties().stacksTo(4)),
            "repair_gear_handle", REPAIR_MODE_GROUP);
    public static final Item REPAIR_CROWBAR = register(new Item(new Item.Properties().stacksTo(1).durability(24)),
            "repair_crowbar", REPAIR_MODE_GROUP);
    public static final Item REPAIR_LOCKPICK = register(new Item(new Item.Properties().stacksTo(8)),
            "repair_lockpick", REPAIR_MODE_GROUP);
    public static final Item REPAIR_BATTERY = register(new Item(new Item.Properties().stacksTo(4)),
            "repair_battery", REPAIR_MODE_GROUP);
    public static final Item REPAIR_VALVE_HANDLE = register(new Item(new Item.Properties().stacksTo(4)),
            "repair_valve_handle", REPAIR_MODE_GROUP);
    public static final Item REPAIR_BOLT_CUTTER = register(new Item(new Item.Properties().stacksTo(1).durability(18)),
            "repair_bolt_cutter", REPAIR_MODE_GROUP);
    public static final Item REPAIR_PRESET_WAND = register(new Item(new Item.Properties().stacksTo(1)),
            "repair_preset_wand", REPAIR_MODE_GROUP);
    public static final Item PILL = register(new PillItem((new Item.Properties()).stacksTo(16)
                    .food((new FoodProperties.Builder()).nutrition(1).saturationModifier(0.1F).alwaysEdible().build())),
            "pill", CONSUMABLES_GROUP);
    public static final Item TOXIN = register(
            new ToxinItem((new Item.Properties()).durability(ToxinDurability.MAX_DURABILITY)), "toxin", CONSUMABLES_GROUP);
    public static final Item CATALYST = register(new CatalystItem((new Item.Properties()).stacksTo(1)), "catalyst",
            CONSUMABLES_GROUP);
    public static final Item BANDIT_REVOLVER = register(new BanditRevolverItem((new Item.Properties()).stacksTo(1)),
            "bandit_revolver", WEAPONS_GROUP);
    public static final String PILL_POISONOUS_KEY = "poisonous";
    public static final Item COOKED_FOOD = register(new ChefFoodItem(new Item.Properties().stacksTo(1)), "cooked_food",
            CONSUMABLES_GROUP);
    public static final Item A_BOTTLE_OF_WATER = register(
            new ChefWaterItem((new Item.Properties()).stacksTo(1).food(Foods.HONEY_BOTTLE)),
            "a_bottle_of_water", CONSUMABLES_GROUP);
    public static final Item LINGSHI = register(new ChefFoodItem((new Item.Properties()).stacksTo(1)), "lingshi",
            CONSUMABLES_GROUP);
    public static final Item FOOD_STUFF = register(new FoodStuffItem((new Item.Properties()).stacksTo(16)), "foodstuff",
            CONSUMABLES_GROUP);
    public static final Item CAKE_INGREDIENTS = register(new CakeIngredientsItem(new Item.Properties().stacksTo(16)),
            "cake_ingredients", CONSUMABLES_GROUP);
    public static final Item CAKE_EGG = register(new Item(new Item.Properties().stacksTo(16)), "cake_egg", CONSUMABLES_GROUP);
    public static final Item CAKE_MILK_BUCKET = register(new Item(new Item.Properties().stacksTo(16)),
            "cake_milk_bucket", CONSUMABLES_GROUP);
    public static final Item PAN = register(new PanItem((new Item.Properties()).stacksTo(1)), "pan", CONSUMABLES_GROUP);
    public static final Item BUCKET_OF_H2SO4 = register(
            new H2SO4AcidItem((new Item.Properties()).stacksTo(1)), "bucket_of_h2so4", CONSUMABLES_GROUP);
    public static final Item LETTER_ITEM = TMMItems.LETTER;
    public static final Item NINJA_KNIFE = register(new NinjaKnifeItem(new Item.Properties().stacksTo(1)),
            "ninja_knife", WEAPONS_GROUP);
    public static final Item NINJA_SHURIKEN = register(new NinjaShurikenItem(new Item.Properties().stacksTo(1)),
            "ninja_shuriken", WEAPONS_GROUP);
    public static final Item BENEVOLENCE_SWORD = register(new BenevolenceSwordItem(new Item.Properties().stacksTo(1)),
            "benevolence_sword", WEAPONS_GROUP);
    public static final Item ONCE_REVOLVER = register(
            new OnceRevolverItem((new Item.Properties()).stacksTo(1).durability(1)), "once_revolver", WEAPONS_GROUP);
    public static final Item HANDCUFFS = register(new HandCuffsItem((new Item.Properties()).stacksTo(1)), "handcuffs",
            TOOLS_GROUP);
    public static final Item PATROLLER_REVOLVER = register(
            new PatrollerRevolverItem((new Item.Properties()).stacksTo(1)), "patroller_revolver", WEAPONS_GROUP);
    public static final Item SHERIFF_REVOLVER = register(
            new SheriffRevolverItem((new Item.Properties()).stacksTo(1)), "sheriff_revolver", WEAPONS_GROUP);
    public static final Item SINGER_MUSIC_DISC = register(new Item(new Item.Properties().stacksTo(1).rarity(Rarity.RARE)),
            "singer_music_disc", MISC_ITEMS_GROUP);
    public static final Item NIGHT_VISION_GLASSES = register(
            new NightGlassesItem(ArmorMaterials.TURTLE, net.minecraft.world.item.ArmorItem.Type.HELMET,
                    (new Item.Properties()).durability(60)), "night_vision_glasses", EQUIPMENT_GROUP);
    public static final Item DIVING_HELMET = register(
            new DivingHelmetItem(ArmorMaterials.DIAMOND, net.minecraft.world.item.ArmorItem.Type.HELMET,
                    (new Item.Properties()).stacksTo(1)), "diving_helmet", EQUIPMENT_GROUP);
    public static final Item DIVING_BOOTS = register(
            new DivingBootsItem(ArmorMaterials.GOLD, net.minecraft.world.item.ArmorItem.Type.BOOTS,
                    (new Item.Properties()).stacksTo(1)), "diving_boots", EQUIPMENT_GROUP);
    public static final Item JETPACK = register(
            new JetpackItem(ArmorMaterials.IRON, net.minecraft.world.item.ArmorItem.Type.CHESTPLATE,
                    (new Item.Properties()).stacksTo(1).durability(60)), "jetpack", EQUIPMENT_GROUP);
    public static final Item FAKE_KNIFE = register(new FakeKnifeItem(new Item.Properties().stacksTo(1)),
            "fake_knife", WEAPONS_GROUP);
    public static final Item SP_KNIFE = register(new SPKnifeItem(new Item.Properties().stacksTo(1)), "sp_knife", WEAPONS_GROUP);
    public static final Item STALKER_KNIFE = register(new StalkerKnifeItem(new Item.Properties().stacksTo(1)),
            "stalker_knife", WEAPONS_GROUP);
    public static final Item STALKER_KNIFE_OFFHAND = register(new StalkerKnifeItem(new Item.Properties().stacksTo(1)),
            "stalker_knife_offhand", WEAPONS_GROUP);
    public static final Item FAKE_REVOLVER = register(new FakeRevolverItem(new Item.Properties().stacksTo(1).durability(4)),
            "fake_revolver", WEAPONS_GROUP);
    public static final Item FAKE_BAT = register(new FakeBatItem(new Item.Properties().stacksTo(1)), "fake_bat", WEAPONS_GROUP);
    public static final Item YINYANG_SWORD = register(new org.agmas.noellesroles.game.roles.neutral.monokuma.YinYangSwordItem(
                    new Item.Properties().stacksTo(1)), "yinyang_sword", WEAPONS_GROUP);
    public static final Item FAKE_PSYCHO_MODE = register(new Item(new Item.Properties().stacksTo(1)),
            "fake_psycho_mode", WEAPONS_GROUP);
    public static final Item FAKE_GRENADE = register(new FakeGrenadeItem(new Item.Properties().stacksTo(1)),
            "fake_grenade", WEAPONS_GROUP);
    public static final Item FAKE_LOCKPICK = register(new FakeLockpickItem(new Item.Properties().stacksTo(1)),
            "fake_lockpick", TOOLS_GROUP);
    public static final Item INFERIOR_LOCKPICK = register(new InferiorLockpickItem(new Item.Properties().stacksTo(1)),
            "inferior_lockpick", TOOLS_GROUP);
    public static final Item FAKE_CROWBAR = register(new FakeCrowbarItem(new Item.Properties().stacksTo(1)),
            "fake_crowbar", TOOLS_GROUP);
    public static final Item FAKE_BODY_BAG = register(new FakeBodyBagItem(new Item.Properties().stacksTo(1)),
            "fake_body_bag", TOOLS_GROUP);
    public static final Item MASTER_KEY = register(new Item(new Item.Properties().stacksTo(1)), "master_key", TOOLS_GROUP);
    public static final Item MASTER_KEY_P = register(new MasterKeyItem(new Item.Properties().stacksTo(1).durability(5)),
            "master_key_p", TOOLS_GROUP);
    public static final Item NOELL_ARTISAN_KEY = register(new ArtisanKeyItem(new Item.Properties().stacksTo(1)),
            "noell_artisan_key", TOOLS_GROUP);
    public static final Item NOELL_KEY_BLANK = register(new KeyBlankItem(new Item.Properties().stacksTo(16)),
            "noell_key_blank", TOOLS_GROUP);
    public static final Item NOELL_PAPERCLIP = register(new PaperclipItem(new Item.Properties().stacksTo(16)),
            "noell_paperclip", TOOLS_GROUP);
    public static final Item DELUSION_VIAL = register(new Item(new Item.Properties().stacksTo(1)),
            "delusion_vial", ROLE_ITEMS_GROUP);
    public static final Item TOILET_POISON = register(
            new io.wifi.starrailexpress.content.item.ToiletPoisonItem(new Item.Properties().stacksTo(1)),
            "toilet_poison", ROLE_ITEMS_GROUP);
    public static final Item ROLE_MINE = register(new Item(new Item.Properties().stacksTo(1)), "role_mine", ROLE_ITEMS_GROUP);
    public static final Item DEFIBRILLATOR = register(new DefibrillatorItem(new Item.Properties().stacksTo(1)),
            "defibrillator", REPAIR_MODE_GROUP);
    public static final Item BOXING_GLOVE = register(new BoxingGloveItem(new Item.Properties().stacksTo(1)),
            "boxing_glove", WEAPONS_GROUP);
    public static final Item ANTIDOTE_REAGENT = register(
            new AntidoteReagentItem(new Item.Properties().stacksTo(16).durability(5)), "antidote_reagent", CONSUMABLES_GROUP);
    public static final Item CONSPIRACY_PAGE = register(new ConspiracyPageItem(new Item.Properties().stacksTo(1)),
            "conspiracy_page", ROLE_ITEMS_GROUP);
    public static final Item BLANK_CARTRIDGE = register(new BlankCartridgeItem(new Item.Properties().stacksTo(16)),
            "blank_cartridge", ROLE_ITEMS_GROUP);
    public static final Item SMOKE_GRENADE = register(new SmokeGrenadeItem(new Item.Properties().stacksTo(8)),
            "smoke_grenade", WEAPONS_GROUP);
    public static final Item INCENDIARY_GRENADE = register(
            new org.agmas.noellesroles.content.item.IncendiaryGrenadeItem(new Item.Properties().stacksTo(8)),
            "incendiary_grenade", WEAPONS_GROUP);
    public static final Item SLIME_GRENADE = register(
            new org.agmas.noellesroles.content.item.SlimeGrenadeItem(new Item.Properties().stacksTo(8)),
            "slime_grenade", WEAPONS_GROUP);
    public static final Item WALL_BREAK_GRENADE = register(
            new org.agmas.noellesroles.content.item.WallBreakGrenadeItem(new Item.Properties().stacksTo(8)),
            "wall_break_grenade", WEAPONS_GROUP);
    public static final Item CHLORINE_BOMB = register(new ChlorineBombItem(new Item.Properties().stacksTo(8)),
            "chlorine_bomb", WEAPONS_GROUP);
    public static final Item POISON_GAS_TANK = register(new PoisonGasTankItem(new Item.Properties().stacksTo(16)),
            "poison_gas_tank", WEAPONS_GROUP);
    public static final Item PURIFY_BOMB = register(new PurifyBombItem(new Item.Properties().stacksTo(8)),
            "purify_bomb", WEAPONS_GROUP);
    public static final Item BLOOD_BOTTLE = register(new BloodBottleItem(new Item.Properties().stacksTo(16)),
            "blood_bottle", ROLE_ITEMS_GROUP);
    public static final Item FLASH_GRENADE = register(new FlashGrenadeItem(new Item.Properties().stacksTo(8)),
            "flash_grenade", WEAPONS_GROUP);
    public static final Item DECOY_GRENADE = register(new DecoyGrenadeItem(new Item.Properties().stacksTo(8)),
            "decoy_grenade", WEAPONS_GROUP);
    public static final Item SPELLBREAKER_POTION = register(new SpellbreakerPotionItem(new Item.Properties().stacksTo(1)),
            "spellbreaker_potion", ROLE_ITEMS_GROUP);
    public static final Item SILENCE_TOTEM = register(new SilenceTotemItem(new Item.Properties().stacksTo(8)),
            "silence_totem", ROLE_ITEMS_GROUP);
    public static final Item REINFORCEMENT = register(new ReinforcementItem(new Item.Properties().stacksTo(16)),
            "reinforcement", ROLE_ITEMS_GROUP);
    public static final Item SCREWDRIVER = register(new ScrewdriverItem(new Item.Properties().stacksTo(16)),
            "screwdriver", ROLE_ITEMS_GROUP);
    public static final Item ALARM_TRAP = register(new AlarmTrapItem(new Item.Properties().stacksTo(16)),
            "alarm_trap", ROLE_ITEMS_GROUP);
    public static final Item DELIVERY_BOX = register(new DeliveryBoxItem(new Item.Properties().stacksTo(8)),
            "delivery_box", ROLE_ITEMS_GROUP);
    public static final Item NEWSPAPER = register(new NewspaperItem(new Item.Properties().stacksTo(8)),
            "newspaper", ROLE_ITEMS_GROUP);
    public static final Item HALLUCINATION_BOTTLE = register(
            new HallucinationBottleItem(new Item.Properties().stacksTo(1).durability(2)),
            "hallucination_bottle", ROLE_ITEMS_GROUP);
    public static final Item MINT_CANDIES = register(new MintCandiesItem(new Item.Properties().stacksTo(16)),
            "mint_candies", SANITY_GROUP);
    public static final Item SHILIJIA = register(new ShilijiaItem(new Item.Properties().stacksTo(16)),
            "shilijia", CONSUMABLES_GROUP);
    public static final Item PREDECESSOR_HORSE_ARMOR = register(new PredecessorHorseArmorItem(new Item.Properties().stacksTo(1)),
            "predecessor_horse_armor", FUNNY_ITEMS_GROUP);
    public static final Item WREATH = register(new WreathItem(ArmorMaterials.CHAIN, ArmorItem.Type.HELMET,
                    (new Item.Properties()).durability(60)), "wreath", EQUIPMENT_GROUP, SANITY_GROUP);
    public static final Item CHOCOLATE = register(new ChocolateItem(new Item.Properties().stacksTo(64)),
            "chocolate", SANITY_GROUP);
    public static final Item CALMING_TEA = register(new CalmingTeaItem(new Item.Properties().stacksTo(64)),
            "calming_tea", SANITY_GROUP);
    public static final Item TALISMAN = register(new TalismanItem(new Item.Properties().stacksTo(1)), "talisman", SANITY_GROUP);
    public static final Item ENERGIZING_COFFEE = register(new EnergizingCoffeeItem(new Item.Properties().stacksTo(64)),
            "energizing_coffee", SANITY_GROUP);
    public static final Item WRITTEN_NOTE = register(new WrittenNoteItem(new Item.Properties().stacksTo(1)),
            "written_note", ROLE_ITEMS_GROUP);
    public static final Item GIANT_NOTE = register(new GiantNoteItem(new Item.Properties().stacksTo(1)),
            "giant_note", ROLE_ITEMS_GROUP);
    public static final Item BOMB = register(new BombItem(new Item.Properties().stacksTo(1)), "bomb", ROLE_ITEMS_GROUP);
    public static final Item WHEELCHAIR = register(new WheelchairItem(), "wheelchair", ROLE_ITEMS_GROUP);
    public static final Item WIZARD_STAFF = register(
            new org.agmas.noellesroles.content.item.WizardStaffItem(new Item.Properties().stacksTo(1)),
            "wizard_staff", ROLE_ITEMS_GROUP);
    public static final Item WIZARD_POTION = register(
            new org.agmas.noellesroles.content.item.WizardPotionItem(new Item.Properties().stacksTo(16)),
            "wizard_potion", ROLE_ITEMS_GROUP);
    public static final Item CRYSTAL_BALL = register(
            new org.agmas.noellesroles.content.item.CrystalBallItem(new Item.Properties().stacksTo(1)),
            "crystal_ball", ROLE_ITEMS_GROUP);
    public static final Item SHORT_SHOTGUN = register(new org.agmas.noellesroles.content.item.ShortShotgunItem(
                    new Item.Properties().stacksTo(1).durability(1)), "short_shotgun", WEAPONS_GROUP);
    public static final Item RIOT_SHIELD = register(new org.agmas.noellesroles.content.item.RiotShieldItem(
                    new Item.Properties().stacksTo(1).durability(1)), "riot_shield", WEAPONS_GROUP);
    public static final Item BATON = register(new org.agmas.noellesroles.content.item.BatonItem(
                    new Item.Properties().stacksTo(1).durability(4)), "baton", WEAPONS_GROUP);
    public static final Item BONE_STAFF = register(new org.agmas.noellesroles.content.item.BoneStaffItem(
                    new Item.Properties().stacksTo(1).durability(5)), "bone_staff", WEAPONS_GROUP);
    public static final Item GROSELL_TRAVELOG = register(new org.agmas.noellesroles.content.item.GrosellTravelogItem(
                    new Item.Properties().stacksTo(1)), "grosell_travelog", ROLE_ITEMS_GROUP);
    public static final Item LEON_BLUE_HERB = register(new org.agmas.noellesroles.content.item.LeonBlueHerbItem(
                    new Item.Properties().stacksTo(1)), "leon_blue_herb", ROLE_ITEMS_GROUP);
    public static final Item LEON_RED_HERB = register(new org.agmas.noellesroles.content.item.LeonRedHerbItem(
                    new Item.Properties().stacksTo(1)), "leon_red_herb", ROLE_ITEMS_GROUP);
    public static final Item RADIO = register(
            new org.agmas.noellesroles.content.item.RadioItem(new Item.Properties().stacksTo(1)), "radio", TOOLS_GROUP);
    public static final Item MONITORING_TERMINAL = register(new org.agmas.noellesroles.content.item.MonitoringTerminalItem(
                    new Item.Properties().stacksTo(1)), "monitoring_terminal", TOOLS_GROUP);
    public static final Item DEALER_PACKAGE = register(new DealerPackageItem(new Item.Properties().stacksTo(1)),
            "dealer_package", ROLE_ITEMS_GROUP);
    public static final Item LOCK_ITEM = register(new LockItem(6, 0.1f, new Item.Properties().stacksTo(1)),
            "lock", ROLE_ITEMS_GROUP);
    public static final Item POCKET_WATCH = register(new PocketWatchItem(new Item.Properties().stacksTo(1)),
            "pocket_watch", TOOLS_GROUP);
    public static final Item ADRENALINE = register(new AdrenalineItem(new Item.Properties().stacksTo(1)),
            "adrenaline", CONSUMABLES_GROUP);
    public static final Item ANTIBIOTIC = register(new AntibioticItem(new Item.Properties().stacksTo(1)),
            "antibiotic", CONSUMABLES_GROUP);
    public static final Item HEDINGHONG = register(new HedinghongItem(new Item.Properties().stacksTo(1)),
            "hedinghong", CONSUMABLES_GROUP);
    public static final Item DOGSKIN_PLASTER = register(new DogskinPlasterItem(new Item.Properties().stacksTo(1)),
            "dogskin_plaster", SANITY_GROUP);
    public static final Item ALCHEMIST_BUFF_POTION = register(new AlchemistBuffPotionItem(new Item.Properties().stacksTo(1)),
            "alchemist_buff_potion", CONSUMABLES_GROUP);
    public static final Item FIRE_AXE = register(new FireAxeItem(new Item.Properties().stacksTo(1).durability(3)),
            "fire_axe", WEAPONS_GROUP);
    public static final Item THROWING_KNIFE = register(new ThrowingKnife((new Item.Properties()).stacksTo(1)), "throwing_knife",
            WEAPONS_GROUP);
    public static final Item THROWING_AXE = register(new ThrowingAxeItem((new Item.Properties()).stacksTo(1)), "throwing_axe",
            WEAPONS_GROUP);
    public static final Item REIMU_GOHEI = register(new GoheiItem((new Item.Properties()).stacksTo(1)), "reimu_gohei",
            WEAPONS_GROUP);
    public static final Item DANMUKU = register(new DanmukuItem((new Item.Properties()).stacksTo(8)), "danmuku", WEAPONS_GROUP);
    public static final Item MINI_BAGUALU = register(
            new MinibagualuItem((new Item.Properties()).stacksTo(1).durability(1)), "mini_bagualu", WEAPONS_GROUP);
    public static final Item DREAM_AXE = register(new org.agmas.noellesroles.content.item.DreamAxeItem(
                    new Item.Properties().stacksTo(1).durability(12)
                            .attributes(AxeItem.createAttributes(Tiers.IRON, 0.0F, -3.1F))),
            "dream_axe", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item DREAM_DIAMOND_SWORD = register(new org.agmas.noellesroles.content.item.DreamDiamondSwordItem(
                    new Item.Properties().stacksTo(1).durability(12)
                            .attributes(SwordItem.createAttributes(Tiers.DIAMOND, 3, -2.4F))),
            "dream_diamond_sword", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item DREAM_MACE = register(new org.agmas.noellesroles.content.item.DreamMaceItem(
                    new Item.Properties().stacksTo(1).durability(12).attributes(MaceItem.createAttributes())),
            "dream_mace", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final Item DREAM_MASK = register(
            new org.agmas.noellesroles.content.item.DreamMaskItem(new Item.Properties().stacksTo(1)),
            "dream_mask", ROLE_ITEMS_GROUP);
    public static final Item DREAM_PICKAXE = register(
            new org.agmas.noellesroles.content.item.DreamPickaxeItem(new Item.Properties().stacksTo(1)),
            "dream_pickaxe", ROLE_ITEMS_GROUP, TOOLS_GROUP);
    public static final Item DREAM_BOAT = register(
            new org.agmas.noellesroles.content.item.DreamBoatItem(new Item.Properties().stacksTo(1)),
            "dream_boat", ROLE_ITEMS_GROUP);
    public static final Item DREAM_BLACKOUT = register(
            new org.agmas.noellesroles.content.item.DreamBlackoutItem(new Item.Properties().stacksTo(1)),
            "dream_blackout", ROLE_ITEMS_GROUP);
    public static final Item DREAM_WINE = register(
            new org.agmas.noellesroles.content.item.DreamWineItem(new Item.Properties().stacksTo(1)),
            "dream_wine", ROLE_ITEMS_GROUP, CONSUMABLES_GROUP);
    public static final Item TRAPPER_NET_GUN = register(
            new org.agmas.noellesroles.content.item.TrapperNetGunItem(new Item.Properties().stacksTo(1)),
            "trapper_net_gun", ROLE_ITEMS_GROUP);
    public static final Item ROPE = register(new RopeItem(new Item.Properties().stacksTo(1).durability(2)), "rope", TOOLS_GROUP);
    public static final Item CAMERA_SHEARS = register(new CameraShearsItem(new Item.Properties().stacksTo(1).durability(3)),
            "camera_shears", TOOLS_GROUP);
    public static final Item EXTINGUISHER = register(new ExtinguisherItem(new Item.Properties().stacksTo(1).durability(5)),
            "extinguisher");
    public static final Item PASSBOOK = register(new PassbookItem(new Item.Properties().stacksTo(1)), "passbook", TOOLS_GROUP);
    public static final Item ALCHEMY_MATERIAL = register(new AlchemyMaterialItem(new Item.Properties().stacksTo(64)),
            "alchemy_material", ROLE_ITEMS_GROUP);
    public static final Item SIGNATURE_PAPER = register(new SignaturePaperItem(new Item.Properties().stacksTo(1)),
            "signature_paper", ROLE_ITEMS_GROUP);
    public static final Item LIFE_AND_DEATH_SHAPE = register(new SignedPaperItem(new Item.Properties().stacksTo(1)),
            "life_and_death_shape", ROLE_ITEMS_GROUP);
    public static final Item SIGNED_PAPER = register(new SignedPaperItem(new Item.Properties().stacksTo(1)),
            "signed_paper", ROLE_ITEMS_GROUP);
    public static final Item MERCENARY_CONTRACT = register(new MercenaryContractItem(new Item.Properties().stacksTo(1)),
            "mercenary_contract", ROLE_ITEMS_GROUP);
    public static final Item COURIER_MAIL = register(
            new org.agmas.noellesroles.content.item.CourierMailItem(new Item.Properties().stacksTo(1)),
            "courier_mail", ROLE_ITEMS_GROUP);
    public static final Item RECEIVED_MAIL = register(
            new org.agmas.noellesroles.content.item.CourierMailItem(new Item.Properties().stacksTo(1)),
            "received_mail", ROLE_ITEMS_GROUP);
    public static final Item TIME_STOP_CLOCK = register(
            new TimeStopClock(new Item.Properties().stacksTo(1).durability(TimeStopClock.MAX_DURABILITY)
                    .component(DataComponents.CUSTOM_DATA, TimeStopClock.getDefaultCustomData())),
            "time_stop_clock", ROLE_ITEMS_GROUP);
    public static final Item EXECUTIONER_GUN = register(new org.agmas.noellesroles.game.roles.innocence.fool.ExecutionerGunItem(
                    new Item.Properties().stacksTo(1)), "executioner_gun", WEAPONS_GROUP);
    public static final Item ZERO_ONE_FIVE_GUN = register(new org.agmas.noellesroles.content.item.ZeroOneFiveGunItem(
                    new Item.Properties().stacksTo(1)), "zero_one_five_gun", WEAPONS_GROUP);
    public static final Item YOULU_ANCHOR = register(new org.agmas.noellesroles.content.item.YouluAnchorItem(
                    new Item.Properties().stacksTo(1)), "youlu_anchor", ROLE_ITEMS_GROUP);
    public static final Item YOULU_SMOKE = register(new org.agmas.noellesroles.content.item.YouluSmokeItem(
                    new Item.Properties().stacksTo(1)), "youlu_smoke", ROLE_ITEMS_GROUP);
    public static final Item HONORED_NOTE = register(new org.agmas.noellesroles.game.roles.innocence.fool.HonoredNoteItem(
                    new Item.Properties().stacksTo(16)), "honored_note", ROLE_ITEMS_GROUP);
    public static final Item SPIRIT_CLOAK = register(new org.agmas.noellesroles.game.roles.innocence.fool.SpiritCloakItem(
                    new Item.Properties().stacksTo(1)), "spirit_cloak", ROLE_ITEMS_GROUP);
    public static final Item SEALED_COIN_OF_ECHOES = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE),
                    SealedArtifactItem.Tier.FRAGMENT, "sealed_coin_of_echoes"), "sealed_coin_of_echoes", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_BLIND_LANTERN = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE),
                    SealedArtifactItem.Tier.FRAGMENT, "sealed_blind_lantern"), "sealed_blind_lantern", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_RUSTED_ANKLET = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE),
                    SealedArtifactItem.Tier.RELIC, "sealed_rusted_anklet"), "sealed_rusted_anklet", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_MIRROR_SHARD = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC),
                    SealedArtifactItem.Tier.RELIC, "sealed_mirror_shard"), "sealed_mirror_shard", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_BREATHLESS_BREAD = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC),
                    SealedArtifactItem.Tier.ANOMALY, "sealed_breathless_bread"),
            "sealed_breathless_bread", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_THUNDERBOLT_NAIL = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC),
                    SealedArtifactItem.Tier.ANOMALY, "sealed_thunderbolt_nail"),
            "sealed_thunderbolt_nail", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_VANISHING_CLOAK = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC),
                    SealedArtifactItem.Tier.CALAMITY, "sealed_vanishing_cloak"),
            "sealed_vanishing_cloak", SEALED_ARTIFACTS_GROUP);
    public static final Item SEALED_DOORLESS_KEY = register(
            new SealedArtifactItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC),
                    SealedArtifactItem.Tier.CALAMITY, "sealed_doorless_key"), "sealed_doorless_key", SEALED_ARTIFACTS_GROUP);
    public static final List<Item> SEALED_ARTIFACTS = List.of(SEALED_COIN_OF_ECHOES, SEALED_BLIND_LANTERN, SEALED_RUSTED_ANKLET,
            SEALED_MIRROR_SHARD, SEALED_BREATHLESS_BREAD, SEALED_THUNDERBOLT_NAIL, SEALED_VANISHING_CLOAK, SEALED_DOORLESS_KEY);
    public static final Item ZHANWEIFU1 = registrar.create("zhanweifu1", new Item(new Item.Properties().stacksTo(64)));
    public static final Item ZHANWEIFU2 = registrar.create("zhanweifu2", new Item(new Item.Properties().stacksTo(64)));
    public static final Item MAGNIFYING_GLASS = register(new Item(new Item.Properties().stacksTo(64)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("noellesroles.game.devil_roulette.tooltip.magnifying_glass")
                    .withStyle(ChatFormatting.GRAY));
        }
    }, "magnifying_glass", MISC_ITEMS_GROUP);
    public static final Item CHEWING = register(new Item(new Item.Properties().stacksTo(64)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("noellesroles.game.devil_roulette.tooltip.chewing")
                    .withStyle(ChatFormatting.GRAY));
        }
    }, "chewing", MISC_ITEMS_GROUP);
    public static final Item CLIP = register(new Item(new Item.Properties().stacksTo(64)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("noellesroles.game.devil_roulette.tooltip.clip").withStyle(ChatFormatting.GRAY));
        }
    }, "clip", MISC_ITEMS_GROUP);
    public static final Item STEEL_BALL = register(new Item(new Item.Properties().stacksTo(64)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("noellesroles.game.devil_roulette.tooltip.steel_ball")
                    .withStyle(ChatFormatting.GRAY));
        }
    }, "steel_ball", MISC_ITEMS_GROUP);
    public static final Item REVERSING_CARD = register(new Item(new Item.Properties().stacksTo(64)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("noellesroles.game.devil_roulette.tooltip.reversing_card")
                    .withStyle(ChatFormatting.GRAY));
        }
    }, "reversing_card", MISC_ITEMS_GROUP);
    public static final Item TELEPHONE = register(new Item(new Item.Properties().stacksTo(64)) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("noellesroles.game.devil_roulette.tooltip.telephone")
                    .withStyle(ChatFormatting.GRAY));
        }
    }, "telephone", MISC_ITEMS_GROUP);
    public static final Item C4 = register(new org.agmas.noellesroles.content.item.C4Item(new Item.Properties().stacksTo(16)),
            "c4", ROLE_ITEMS_GROUP);
    public static final Item C4_DETONATOR = register(
            new org.agmas.noellesroles.content.item.C4DetonatorItem(new Item.Properties().stacksTo(1)),
            "c4_detonator", ROLE_ITEMS_GROUP);
    public static final Item PLIERS = register(new org.agmas.noellesroles.content.item.PliersItem(
                    new Item.Properties().stacksTo(1).durability(3)), "pliers", TOOLS_GROUP);
    public static final Item LIGHTUP = register(new Item(new Item.Properties().stacksTo(1)), "lightup", MISC_ITEMS_GROUP);
    public static final Item MONITOR_RECOVERY = register(new Item(new Item.Properties().stacksTo(1)),
            "monitor_recovery", MISC_ITEMS_GROUP);
    public static final Item BULLET = register(
            new org.agmas.noellesroles.content.item.BulletItem(new Item.Properties().stacksTo(64)), "bullet", CONSUMABLES_GROUP);
    public static final Item MAGNET = register(new MagnetItem(new Item.Properties().stacksTo(1)), "magnet", TOOLS_GROUP);
    public static final Item TRANSPORT_PACKAGE = register(new Item(new Item.Properties().stacksTo(1)),
            "transport_package", MISC_ITEMS_GROUP);
    public static final Item SCARLET_PERCEPTION_SWORD = register(new ScarletPerceptionSwordItem(new Item.Properties().stacksTo(1)
                            .attributes(AxeItem.createAttributes(Tiers.WOOD, 0.0F, -3.0F))),
            "scarlet_perception_sword", ROLE_ITEMS_GROUP, WEAPONS_GROUP);
    public static final ItemStack ExamplerPsychoItemStack = TMMItems.PSYCHO_MODE.getDefaultInstance();
    public static Map<Item, Integer> ITEM_COOLDOWNS = new HashMap<>();
    static {
        var examplerPsychoLore = new ItemLore(List.of(Component.translatable("itemstack.exampler.psychoitem.item_lore.1"),
                        Component.translatable("itemstack.exampler.psychoitem.item_lore.2")));
        ExamplerPsychoItemStack.set(DataComponents.LORE, examplerPsychoLore);
        ExamplerPsychoItemStack.set(DataComponents.ITEM_NAME, Component.translatable("itemstack.exampler.psychoitem.item_name"));
        ChargeableItemRegistry.register(ANTIDOTE_REAGENT, new AntidoteReagentChargeItem());
        ChargeableItemRegistry.register(FunnyItems.BOWEN_BADGE, new BowenBadgeChargeItem());
        ChargeableItemRegistry.register(ModItems.STALKER_KNIFE, new StalkerKnifeChargeItem());
        ChargeableItemRegistry.register(ModItems.SILENCE_TOTEM, new SilenceTotemChargeItem());
        ChargeableItemRegistry.register(ModItems.STALKER_KNIFE_OFFHAND, new StalkerKnifeChargeItem());
        ChargeableItemRegistry.register(TOXIN, new ToxinChargeItem());
        ChargeableItemRegistry.register(ModItems.THROWING_KNIFE, new KnifeChargeableItem());
        ChargeableItemRegistry.register(ANTIDOTE, new AntidoteChargeItem());
    }
    public static final Item TAOMUDING = register(new Item(new Item.Properties().stacksTo(1)), "taomuding", ROLE_ITEMS_GROUP);
    public static Item register(Item item, String id, ResourceKey<CreativeModeTab>... extraGroups) {
        ResourceKey<CreativeModeTab>[] allGroups = java.util.Arrays.copyOf(extraGroups, extraGroups.length + 1);
        allGroups[extraGroups.length] = NOELLESROLES_ALL_GROUP;
        var registeredItem = registrar.create(id, item, allGroups);
        TMMDescItems.introItems.add(registeredItem);
        return registeredItem;
    }
    public static void init() {
        registrar.registerEntries();
        TMMItems.INVISIBLE_ITEMS.add(ModItems.PAN);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.GROSELL_TRAVELOG);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.SMOKE_GRENADE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.BLANK_CARTRIDGE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.ALARM_TRAP);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.HALLUCINATION_BOTTLE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.REINFORCEMENT);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.SCREWDRIVER);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.CONSPIRACY_PAGE);
        TMMItems.INVISIBLE_ITEMS.add(Items.BUNDLE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.DEDUCTION_BOOK);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.REASONER_COMPASS);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.CRYSTAL_BALL);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.LETTER_ITEM);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.DEFIBRILLATOR);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.BOMB);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.COURIER_MAIL);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.RECEIVED_MAIL);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.WRITTEN_NOTE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.FLASH_GRENADE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.DECOY_GRENADE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.SILENCE_TOTEM);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.PURIFY_BOMB);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.DEALER_PACKAGE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.HONORED_NOTE);
        TMMItems.INVISIBLE_ITEMS.add(ModItems.SPIRIT_CLOAK);
        TMMItems.INIT_ITEMS.LETTER = LETTER_ITEM;
        TMMItems.INIT_ITEMS.LETTER_UpdateItemFunc = (letter, serverPlayerEntity) -> {
        };
        ITEM_COOLDOWNS.put(ModItems.ANTIDOTE, getInTicks(1, 0));
        ITEM_COOLDOWNS.put(ModItems.TOXIN, getInTicks(0, 10));
        ITEM_COOLDOWNS.put(ModItems.BANDIT_REVOLVER, getInTicks(0, 40));
        ITEM_COOLDOWNS.put(ModItems.SHORT_SHOTGUN, getInTicks(30, 0));
        ITEM_COOLDOWNS.put(TMMItems.SCORPION, getInTicks(0, 35));
        ITEM_COOLDOWNS.put(ModItems.CATALYST, getInTicks(0, 75));
        DevItems.init();
    }
    public static ItemStack createPillStack(boolean poisonous) {
        ItemStack stack = PILL.getDefaultInstance();
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(PILL_POISONOUS_KEY, poisonous);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }
}

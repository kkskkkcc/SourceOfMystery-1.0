package com.sourceofmystery.item;

import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.block.ModBlocks;
import com.sourceofmystery.entity.ModEntities;
import com.sourceofmystery.guardian.GuardianAltarItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.BlockItem;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.MissingMappingsEvent;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;
import java.util.UUID;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, SourceOfMystery.MOD_ID);
    public static final RegistryObject<Item> GUIDE_BOOK = ITEMS.register("guide_book", StarterGuide::new);

    public static final RegistryObject<Item> DIMENSION_BREAKER_STAFF = ITEMS.register("dimension_breaker_staff", DimensionBreakerStaffItem::new);
    public static final RegistryObject<Item> ALCHEMIST_TABLE = ITEMS.register("alchemist_table",com.sourceofmystery.alchemy.AlchemistTableItem::new);
    public static final RegistryObject<Item> MYSTERY_ENCHANTER = ITEMS.register("mystery_enchanter",com.sourceofmystery.enchanter.MysteryEnchanterItem::new);

    // 秘源锭
    public static final RegistryObject<Item> MYSTERY_INGOT = ITEMS.register("mystery_ingot",
            () -> new Item(new Item.Properties().rarity(Rarity.EPIC).stacksTo(64)));

    public static final RegistryObject<Item> CHAOS_CORE = ITEMS.register("chaos_core",
            ChaosCoreItem::new);

    // 天道碎片
    public static final RegistryObject<Item> HEAVENLY_DAO_FRAGMENT = ITEMS.register("heavenly_dao_fragment",
            () -> new Item(new Item.Properties().rarity(Rarity.RARE).stacksTo(16)));

    // 方块物品 - 神秘源矿
    public static final RegistryObject<Item> MYSTERY_SOURCE_ORE = ITEMS.register("mystery_source_ore",
            () -> new BlockItem(ModBlocks.MYSTERY_SOURCE_ORE.get(), new Item.Properties()));

    // 方块物品 - 神秘祭坛
    public static final RegistryObject<Item> MYSTERY_ALTAR = ITEMS.register("mystery_altar",
            () -> new BlockItem(ModBlocks.MYSTERY_ALTAR.get(), new Item.Properties()));

    // 方块物品 - 守护祭坛（GeckoLib 模型）
    public static final RegistryObject<Item> GUARDIAN_ALTAR = ITEMS.register("guardian_altar",
            () -> new GuardianAltarItem(ModBlocks.GUARDIAN_ALTAR.get()));

    public static final RegistryObject<Item> OUTSIDER_SPAWN_EGG = spawnEgg(ModEntities.OUTSIDER, 0xD9C7B2, 0x3B304A);
    public static final List<RegistryObject<Item>> SPAWN_EGGS = List.of(
            OUTSIDER_SPAWN_EGG,
            spawnEgg(ModEntities.DRAGON_SOUL_BOSS, 0xD5C6EC, 0x6432A4),
            spawnEgg(ModEntities.BLACK_DRAGON, 0x201C29, 0xAF54FA),
            spawnEgg(ModEntities.GIANT_WITHER, 0x282A30, 0xB8BFCA),
            spawnEgg(ModEntities.WEEPING_DEATH_LORD, 0x3A2733, 0xDB3544),
            spawnEgg(ModEntities.DIVINE_HEAVENLY_DAO_BOSS, 0xFFF5D9, 0xD59C2B),
            spawnEgg(ModEntities.GUARDIAN_SPIRIT, 0xC0EBFF, 0x417BC0));

    private static <T extends Mob> RegistryObject<Item> spawnEgg(RegistryObject<EntityType<T>> type, int base, int spots) {
        return ITEMS.register(type.getId().getPath() + "_spawn_egg",
                () -> new ForgeSpawnEggItem(type, base, spots, new Item.Properties()));
    }

    // 唤魔者稀有掉落；用于在未激活的标准黑曜石门上开启域外魔导师出场仪式。
    public static final RegistryObject<Item> DARK_DIMENSIONAL_OFFERING = ITEMS.register("dark_dimensional_offering",
            () -> new DarkDimensionalOfferingItem(new Item.Properties().rarity(Rarity.EPIC).stacksTo(1).fireResistant()));

    // ==================== 武器 ====================
    // 武器伤害（物品栏显示值）= 玩家基础 1 + MysteryTier.attackDamageBonus + 构造参数 attackDamageBonus
    // 攻击速度 = 玩家基础 4.0 + 构造参数 attackSpeedBonus
    // MYSTERY:           1 + 4   + 3  = 8   伤害, 1.6 攻速
    // SPIRIT_SOURCE:     1 + 10  + 2  = 13  伤害, 1.8 攻速
    // DARK_SOURCE:       1 + 40  + 7  = 48  伤害, 2.0 攻速
    // ORIGIN_DRAGON:     1 + 90  + 7  = 98  伤害, 3.0 攻速
    // DIVINE_PUNISHMENT: 1 + 210 + 47 = 258 伤害, 3.0 攻速

    // 秘源剑 - 无特效
    public static final RegistryObject<Item> MYSTERY_SWORD = ITEMS.register("mystery_sword",
            () -> new MysterySwordItem(MysteryTier.MYSTERY, 3, -2.4f, Rarity.EPIC));

    // 灵源秘剑 - 燃烧10秒累计
    public static final RegistryObject<Item> SPIRIT_SOURCE_SWORD = ITEMS.register("spirit_source_sword",
            () -> new SpiritSourceSwordItem(MysteryTier.SPIRIT_SOURCE, 2, -2.2f));

    // 暗源之剑 - 燃烧+凋零10秒累计
    public static final RegistryObject<Item> DARK_SOURCE_SWORD = ITEMS.register("dark_source_sword",
            () -> new DarkSourceSwordItem(MysteryTier.DARK_SOURCE, 7, -2.0f));

    // 始源龙剑 - 燃烧+凋零+高亮+虚弱III
    public static final RegistryObject<Item> ORIGIN_DRAGON_SWORD = ITEMS.register("origin_dragon_sword",
            () -> new OriginDragonSwordItem(MysteryTier.ORIGIN_DRAGON, 7, -1.0f));

    // 神威天罚 - 全效果+真实伤害
    public static final RegistryObject<Item> DIVINE_PUNISHMENT_SWORD = ITEMS.register("divine_punishment_sword",
            () -> new DivinePunishmentSwordItem(MysteryTier.DIVINE_PUNISHMENT, 47, -1.0f));

    // 龙魂：每只末影龙死亡时掉落一个，用于合成始源龙剑 / 始源龙甲（替代原先的龙蛋）
    public static final RegistryObject<Item> DRAGON_SOUL = ITEMS.register("dragon_soul",
            () -> new Item(new Item.Properties().rarity(Rarity.EPIC).stacksTo(16).fireResistant()));

    // 五行之源：召唤神威天道时与龙魂一起献祭（获取方式见 loot_modifiers 和 ElementSourceEvents）
    public static final RegistryObject<Item> WOOD_SOURCE = elementSource("wood_source");
    public static final RegistryObject<Item> GOLD_SOURCE = elementSource("gold_source");
    public static final RegistryObject<Item> WATER_SOURCE = elementSource("water_source");
    public static final RegistryObject<Item> FIRE_SOURCE = elementSource("fire_source");
    public static final RegistryObject<Item> EARTH_SOURCE = elementSource("earth_source");

    private static RegistryObject<Item> elementSource(String name) {
        return ITEMS.register(name, () -> new Item(new Item.Properties().rarity(Rarity.RARE).stacksTo(64)));
    }

    // ==================== 胸甲 ====================
    // 护甲值由 MysteryArmorMaterial 定义（超出原版上限的部分由 combat.ArmorLimits 生效），套装效果见 ChestplateEffectHandler
    // 秘源甲: 10 护甲
    public static final RegistryObject<Item> MYSTERY_CHESTPLATE = ITEMS.register("mystery_chestplate",
            () -> new MysteryChestplateItem(MysteryArmorMaterial.MYSTERY,
                    new Item.Properties().rarity(Rarity.EPIC).durability(600), false));

    // 灵源秘甲: 20 护甲 + 火焰免疫 + 水下呼吸
    public static final RegistryObject<Item> SPIRIT_SOURCE_CHESTPLATE = ITEMS.register("spirit_source_chestplate",
            () -> new MysteryChestplateItem(MysteryArmorMaterial.SPIRIT_SOURCE,
                    new Item.Properties().rarity(Rarity.RARE).durability(1000), false));

    // 暗源之甲: 60 护甲 + 穿戴时生命上限 +50 + 增益效果 + 火焰/凋零免疫 + 耐久无限
    public static final RegistryObject<Item> DARK_SOURCE_CHESTPLATE = ITEMS.register("dark_source_chestplate",
            () -> new MysteryChestplateItem(MysteryArmorMaterial.DARK_SOURCE,
                    new Item.Properties().rarity(Rarity.EPIC), true,
                    UUID.fromString("e9f46f8b-8c8f-4da0-9205-cba45a5e7e76"), 50.0));

    // 始源龙甲: 100 护甲 + 生命加成100 + 飞行 + 全免疫 + 耐久无限
    public static final RegistryObject<Item> ORIGIN_DRAGON_CHESTPLATE = ITEMS.register("origin_dragon_chestplate",
            () -> new MysteryChestplateItem(MysteryArmorMaterial.ORIGIN_DRAGON,
                    new Item.Properties().rarity(Rarity.EPIC), true,
                    UUID.fromString("38a68d64-6005-4e1a-bcd1-2def1414a157"), 100.0));

    // 神威天佑: 300 护甲 + 生命加成200 + 飞行 + 全免疫 + 伤害抵消 + 耐久无限
    public static final RegistryObject<Item> DIVINE_BLESSING_CHESTPLATE = ITEMS.register("divine_blessing_chestplate",
            () -> new DivineBlessingChestplateItem(new Item.Properties().rarity(Rarity.EPIC)));

    /** Worlds saved with the separate test item load it as the Mystery Sword. */
    public static void migrateLegacyTangDao(MissingMappingsEvent event) {
        for (var mapping : event.getMappings(Registries.ITEM, SourceOfMystery.MOD_ID)) {
            if (mapping.getKey().getPath().equals("tang_dao")) {
                mapping.remap(MYSTERY_SWORD.get());
            }
        }
    }
}

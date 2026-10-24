/*
 *    MCreator note: This file will be REGENERATED on each build.
 */
package mcr.murmol.init;

import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;

import mcr.murmol.item.*;
import mcr.murmol.MurmolMod;

public class MurmolModItems {
	public static final DeferredRegister.Items REGISTRY = DeferredRegister.createItems(MurmolMod.MODID);
	public static final DeferredItem<Item> MAOCRY_BLESSING;
	public static final DeferredItem<Item> XIAOHUI;
	public static final DeferredItem<Item> MAGIC_CRYSTAL;
	public static final DeferredItem<Item> MAGIC_CRYSTAL_CLUSTER;
	public static final DeferredItem<Item> SPIRIT_TABLE;
	public static final DeferredItem<Item> BANZA;
	public static final DeferredItem<Item> CURSED_STONE;
	public static final DeferredItem<Item> CAGE;
	public static final DeferredItem<Item> ASTRAL_SAPLING;
	public static final DeferredItem<Item> ASTRAL_DIRT;
	public static final DeferredItem<Item> ASTRAL_STONE;
	public static final DeferredItem<Item> COBBLED_ASTRAL_STONE;
	public static final DeferredItem<Item> ASTRAL_ORE;
	public static final DeferredItem<Item> ASTRAL_ORE_SHARD;
	public static final DeferredItem<Item> ASTRAL_INGOT;
	public static final DeferredItem<Item> ASTRAL_PICKAXE;
	public static final DeferredItem<Item> ASTRAL_SHOVEL;
	public static final DeferredItem<Item> ASTRAL_AXE;
	public static final DeferredItem<Item> ASTRAL_CODEX;
	public static final DeferredItem<Item> ASTRAL_LOG;
	public static final DeferredItem<Item> ASTRAL_PLANKS;
	public static final DeferredItem<Item> ASTRAL_LEAF;
	public static final DeferredItem<Item> MURMOL_SOUL;
	public static final DeferredItem<Item> BEAST_SOUL;
	public static final DeferredItem<Item> THE_ASTRAL_TOME;
	public static final DeferredItem<Item> ASTRAL_COMPASS;
	public static final DeferredItem<Item> SOUL_BOTTLE;
	public static final DeferredItem<Item> ANCIENT_KNOWLEDGE_SCRAP;
	public static final DeferredItem<Item> ASTRAL_ARMOR_HELMET;
	public static final DeferredItem<Item> ASTRAL_ARMOR_CHESTPLATE;
	public static final DeferredItem<Item> ASTRAL_ARMOR_LEGGINGS;
	public static final DeferredItem<Item> ASTRAL_ARMOR_BOOTS;
	public static final DeferredItem<Item> BLOOMING_BLADE;
	public static final DeferredItem<Item> PETAL;
	public static final DeferredItem<Item> BLOOMING_BLADE_FULL;
	public static final DeferredItem<Item> FIRE_BLADE_CLAW;
	public static final DeferredItem<Item> FORM_SOUL;
	public static final DeferredItem<Item> MAGIC_SHARD;
	public static final DeferredItem<Item> TOTEMOF_FALLEN;
	public static final DeferredItem<Item> MANGO;
	public static final DeferredItem<Item> MANGO_BUSH_STAGE0;
	public static final DeferredItem<Item> MANGO_BUSH_STAGE1;
	public static final DeferredItem<Item> MANGO_BUSH_STAGE2;
	public static final DeferredItem<Item> MANGO_BUSH_STAGE3;
	public static final DeferredItem<Item> MANGO_ASTRAL;
	public static final DeferredItem<Item> MANGO_GOLDEN;
	public static final DeferredItem<Item> ALFAR_SPAWN_EGG;
	public static final DeferredItem<Item> ALFAR_SHRINE;
	public static final DeferredItem<Item> ALFAR_SPIT;
	public static final DeferredItem<Item> ASTRAL_DRAKE_SPAWN_EGG;
	public static final DeferredItem<Item> ASTRAL_BLOCK;
	public static final DeferredItem<Item> ASTRAL_MATRIX;
	public static final DeferredItem<Item> ASTRAL_CORE;
	public static final DeferredItem<Item> TREE_HEART;
	public static final DeferredItem<BlockItem> TWO_PRINCIPLES;
	public static final DeferredItem<Item> FRAGRANT_CORSAGE;
	public static final DeferredItem<Item> MURMOL;
	public static final DeferredItem<Item> MANGO_GOLDEN_ENCHANT;
	// 星辉火把/灯笼已移除
	// public static final DeferredItem<Item> ASTRAL_TORCH;
	// public static final DeferredItem<Item> ASTRAL_LANTERN;
	public static final DeferredItem<Item> ASTRAL_PLANKS_SLAB;
	public static final DeferredItem<Item> ASTRAL_PLANKS_STAIRS;
	public static final DeferredItem<Item> STRIPPED_ASTRAL_LOG;
	public static final DeferredItem<Item> MURMOL_NPC_SPAWN_EGG;
	public static final DeferredItem<Item> FISH_BUBBLE;
	public static final DeferredItem<Item> RESHAPE_VOW;
	public static final DeferredItem<Item> PLANETARIUM;
	public static final DeferredItem<Item> STRANGE_LETTER;
	static {
		MAOCRY_BLESSING = REGISTRY.register("maocry_blessing", MaocryBlessingItem::new);
		XIAOHUI = REGISTRY.register("xiaohui", XiaohuiItem::new);
		MAGIC_CRYSTAL = REGISTRY.register("magic_crystal", MagicCrystalItem::new);
		MAGIC_CRYSTAL_CLUSTER = block(MurmolModBlocks.MAGIC_CRYSTAL_CLUSTER, new Item.Properties().rarity(Rarity.UNCOMMON));
		SPIRIT_TABLE = block(MurmolModBlocks.SPIRIT_TABLE);
		BANZA = block(MurmolModBlocks.BANZA);
		CURSED_STONE = block(MurmolModBlocks.CURSED_STONE);
		CAGE = block(MurmolModBlocks.CAGE);
		ASTRAL_SAPLING = block(MurmolModBlocks.ASTRAL_SAPLING);
		ASTRAL_DIRT = block(MurmolModBlocks.ASTRAL_DIRT);
		ASTRAL_STONE = block(MurmolModBlocks.ASTRAL_STONE);
		COBBLED_ASTRAL_STONE = block(MurmolModBlocks.COBBLED_ASTRAL_STONE);
		ASTRAL_ORE = block(MurmolModBlocks.ASTRAL_ORE, new Item.Properties().rarity(Rarity.RARE).fireResistant());
		ASTRAL_ORE_SHARD = REGISTRY.register("astral_ore_shard", AstralOreShardItem::new);
		ASTRAL_INGOT = REGISTRY.register("astral_ingot", AstralIngotItem::new);
		ASTRAL_PICKAXE = REGISTRY.register("astral_pickaxe", AstralToolItem.Pickaxe::new);
		ASTRAL_SHOVEL = REGISTRY.register("astral_shovel", AstralToolItem.Shovel::new);
		ASTRAL_AXE = REGISTRY.register("astral_axe", AstralToolItem.Axe::new);
		ASTRAL_CODEX = REGISTRY.register("astral_codex", AstralCodexItem::new);
		ASTRAL_LOG = block(MurmolModBlocks.ASTRAL_LOG);
		ASTRAL_PLANKS = block(MurmolModBlocks.ASTRAL_PLANKS);
		ASTRAL_LEAF = block(MurmolModBlocks.ASTRAL_LEAF);
		MURMOL_SOUL = REGISTRY.register("lost_remnant_soul", MurmolSoulItem::new);
		BEAST_SOUL = REGISTRY.register("beast_soul", mcr.murmol.item.BeastSoulItem::new);
		THE_ASTRAL_TOME = REGISTRY.register("the_astral_tome", TheAstralTomeItem::new);
		ASTRAL_COMPASS = REGISTRY.register("astral_compass", AstralCompassItem::new);
		SOUL_BOTTLE = REGISTRY.register("soul_bottle", SoulBottleItem::new);
		ANCIENT_KNOWLEDGE_SCRAP = REGISTRY.register("ancient_knowledge_scrap", AncientKnowledgeScrapItem::new);
		ASTRAL_ARMOR_HELMET = REGISTRY.register("astral_armor_helmet", AstralArmorItem.Helmet::new);
		ASTRAL_ARMOR_CHESTPLATE = REGISTRY.register("astral_armor_chestplate", AstralArmorItem.Chestplate::new);
		ASTRAL_ARMOR_LEGGINGS = REGISTRY.register("astral_armor_leggings", AstralArmorItem.Leggings::new);
		ASTRAL_ARMOR_BOOTS = REGISTRY.register("astral_armor_boots", AstralArmorItem.Boots::new);
		BLOOMING_BLADE = REGISTRY.register("blooming_blade", BloomingBladeItem::new);
		PETAL = REGISTRY.register("petal", PetalItem::new);
		BLOOMING_BLADE_FULL = REGISTRY.register("blooming_blade_full", BloomingBladeFullItem::new);
		FIRE_BLADE_CLAW = REGISTRY.register("fire_blade_claw", FireBladeClawItem::new);
		FORM_SOUL = REGISTRY.register("form_soul", FormSoulItem::new);
		MAGIC_SHARD = REGISTRY.register("magic_shard", MagicShardItem::new);
		TOTEMOF_FALLEN = REGISTRY.register("truth_mirror", TruthMirrorItem::new);
		MANGO = REGISTRY.register("mango", MangoItem::new);
		MANGO_BUSH_STAGE0 = REGISTRY.register("mango_bush_stage0", () -> new MangoBushStageItem(0));
		MANGO_BUSH_STAGE1 = REGISTRY.register("mango_bush_stage1", () -> new MangoBushStageItem(1));
		MANGO_BUSH_STAGE2 = REGISTRY.register("mango_bush_stage2", () -> new MangoBushStageItem(2));
		MANGO_BUSH_STAGE3 = REGISTRY.register("mango_bush_stage3", () -> new MangoBushStageItem(3));
		MANGO_ASTRAL = REGISTRY.register("mango_astral", MangoAstralItem::new);
		MANGO_GOLDEN = REGISTRY.register("mango_golden", MangoGoldenItem::new);
		ALFAR_SPAWN_EGG = REGISTRY.register("alfar_spawn_egg", () -> new DeferredSpawnEggItem(MurmolModEntities.ALFAR, -6737152, -13421824, new Item.Properties()));
		ALFAR_SHRINE = block(MurmolModBlocks.ALFAR_SHRINE, new Item.Properties().rarity(Rarity.EPIC));
		ALFAR_SPIT = REGISTRY.register("alfar_spit", AlfarSpitItem::new);
		ASTRAL_DRAKE_SPAWN_EGG = REGISTRY.register("astral_drake_spawn_egg", () -> new DeferredSpawnEggItem(MurmolModEntities.ASTRAL_DRAKE, -13408513, -16724788, new Item.Properties()));
		ASTRAL_BLOCK = block(MurmolModBlocks.ASTRAL_BLOCK, new Item.Properties().rarity(Rarity.RARE).fireResistant());
		ASTRAL_MATRIX = REGISTRY.register("astral_matrix", AstralMatrixItem::new);
		ASTRAL_CORE = REGISTRY.register("astral_core", AstralCoreItem::new);
		TREE_HEART = REGISTRY.register("tree_heart", TreeHeartItem::new);
		FRAGRANT_CORSAGE = REGISTRY.register("fragrant_corsage", FragrantCorsageItem::new);
		MURMOL = REGISTRY.register("murmol", MurmolItem::new);
		MANGO_GOLDEN_ENCHANT = REGISTRY.register("mango_golden_enchant", MangoGoldenEnchantItem::new);
		TWO_PRINCIPLES = REGISTRY.registerSimpleBlockItem("two_principles", MurmolModBlocks.TWO_PRINCIPLES);
		// 星辉火把/灯笼已移除
		// ASTRAL_TORCH = REGISTRY.register("astral_torch", ...
		// ASTRAL_LANTERN = block(MurmolModBlocks.ASTRAL_LANTERN);
		MURMOL_NPC_SPAWN_EGG = REGISTRY.register("murmol_npc_spawn_egg", () -> new DeferredSpawnEggItem(MurmolModEntities.MURMOL_NPC, 9062847, 15257586, new Item.Properties()));
		ASTRAL_PLANKS_SLAB = block(MurmolModBlocks.ASTRAL_PLANKS_SLAB);
		ASTRAL_PLANKS_STAIRS = block(MurmolModBlocks.ASTRAL_PLANKS_STAIRS);
		STRIPPED_ASTRAL_LOG = block(MurmolModBlocks.STRIPPED_ASTRAL_LOG);
		FISH_BUBBLE = REGISTRY.register("fish_bubble", WaterBubbleHelmetItem::new);
		RESHAPE_VOW = REGISTRY.register("reshape_vow", ReshapeVowItem::new);
		PLANETARIUM = REGISTRY.register("planetarium", () -> new mcr.murmol.planetarium.PlanetariumItem(new Item.Properties().rarity(Rarity.UNCOMMON)));
		STRANGE_LETTER = REGISTRY.register("strange_letter", () -> new mcr.murmol.item.StrangeLetterItem(new Item.Properties().rarity(Rarity.UNCOMMON)));
	}

	// Start of user code block custom items
	// End of user code block custom items

	private static DeferredItem<Item> block(DeferredHolder<Block, Block> block) {
		return block(block, new Item.Properties());
	}

	private static DeferredItem<Item> block(DeferredHolder<Block, Block> block, Item.Properties properties) {
		return REGISTRY.register(block.getId().getPath(), () -> new BlockItem(block.get(), properties));
	}
}
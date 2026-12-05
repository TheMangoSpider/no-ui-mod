package com.matheus.nouimod.registry;

import com.matheus.nouimod.NoUiMod;
import com.matheus.nouimod.anvil.AnvilBlockEntity;
import com.matheus.nouimod.cartography.CartographyTableBlockEntity;
import com.matheus.nouimod.grindstone.GrindstoneBlockEntity;
import com.matheus.nouimod.loom.LoomBlockEntity;
import com.matheus.nouimod.fletching.FletchingTableBlockEntity;
import com.matheus.nouimod.stonecutter.StonecutterBlockEntity;
import com.matheus.nouimod.block.CraftingStationBlock;
import com.matheus.nouimod.block.entity.CraftingStationBlockEntity;
import com.matheus.nouimod.block.FurnaceStationBlock;
import com.matheus.nouimod.block.SmithingStationBlock;
import com.matheus.nouimod.block.entity.SmithingStationBlockEntity;
import com.matheus.nouimod.block.entity.FurnaceStationBlockEntity;
import java.util.Set;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;

/** Registers the mod's blocks, their items and their block entity types. */
public final class ModBlocks {
	private static final ResourceKey<net.minecraft.world.level.block.Block> CRAFTING_STATION_KEY =
		ResourceKey.create(Registries.BLOCK, NoUiMod.id("crafting_station"));
	private static final ResourceKey<Item> CRAFTING_STATION_ITEM_KEY =
		ResourceKey.create(Registries.ITEM, NoUiMod.id("crafting_station"));

	// Same feel as the vanilla crafting table: wood, 2.5 hardness, burns in lava.
	public static final CraftingStationBlock CRAFTING_STATION = Registry.register(
		BuiltInRegistries.BLOCK,
		CRAFTING_STATION_KEY,
		new CraftingStationBlock(BlockBehaviour.Properties.of()
			.setId(CRAFTING_STATION_KEY)
			.mapColor(MapColor.WOOD)
			.instrument(NoteBlockInstrument.BASS)
			.strength(2.5F)
			.sound(SoundType.WOOD)
			.ignitedByLava())
	);

	public static final Item CRAFTING_STATION_ITEM = Registry.register(
		BuiltInRegistries.ITEM,
		CRAFTING_STATION_ITEM_KEY,
		new BlockItem(CRAFTING_STATION, new Item.Properties().setId(CRAFTING_STATION_ITEM_KEY).useBlockDescriptionPrefix())
	);

	public static final BlockEntityType<CraftingStationBlockEntity> CRAFTING_STATION_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE,
		NoUiMod.id("crafting_station"),
		new BlockEntityType<>(CraftingStationBlockEntity::new, Set.of(CRAFTING_STATION))
	);

	public static final FurnaceStationBlock FURNACE_STATION = registerFurnaceStation("furnace_station", FurnaceStationBlock.Kind.FURNACE);
	public static final FurnaceStationBlock BLAST_FURNACE_STATION = registerFurnaceStation("blast_furnace_station", FurnaceStationBlock.Kind.BLAST_FURNACE);
	public static final FurnaceStationBlock SMOKER_STATION = registerFurnaceStation("smoker_station", FurnaceStationBlock.Kind.SMOKER);

	public static final Item FURNACE_STATION_ITEM = registerBlockItem("furnace_station", FURNACE_STATION);
	public static final Item BLAST_FURNACE_STATION_ITEM = registerBlockItem("blast_furnace_station", BLAST_FURNACE_STATION);
	public static final Item SMOKER_STATION_ITEM = registerBlockItem("smoker_station", SMOKER_STATION);

	private static final ResourceKey<net.minecraft.world.level.block.Block> SMITHING_STATION_KEY =
		ResourceKey.create(Registries.BLOCK, NoUiMod.id("smithing_station"));

	// Same feel as the vanilla smithing table: wood, 2.5 hardness, burns in lava.
	public static final SmithingStationBlock SMITHING_STATION = Registry.register(
		BuiltInRegistries.BLOCK,
		SMITHING_STATION_KEY,
		new SmithingStationBlock(BlockBehaviour.Properties.of()
			.setId(SMITHING_STATION_KEY)
			.mapColor(MapColor.WOOD)
			.instrument(NoteBlockInstrument.BASS)
			.strength(2.5F)
			.sound(SoundType.WOOD)
			.ignitedByLava())
	);

	public static final Item SMITHING_STATION_ITEM = registerBlockItem("smithing_station", SMITHING_STATION);

	public static final BlockEntityType<SmithingStationBlockEntity> SMITHING_STATION_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE,
		NoUiMod.id("smithing_station"),
		new BlockEntityType<>(SmithingStationBlockEntity::new, Set.of(SMITHING_STATION))
	);

	/** Vanilla anvils (all three wear stages) get one of these to hold the items lying on them. */
	public static final BlockEntityType<AnvilBlockEntity> ANVIL_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE,
		NoUiMod.id("anvil"),
		new BlockEntityType<>(AnvilBlockEntity::new, Set.of(Blocks.ANVIL, Blocks.CHIPPED_ANVIL, Blocks.DAMAGED_ANVIL))
	);

	/** Vanilla grindstones get one of these to hold the items on them. */
	public static final BlockEntityType<GrindstoneBlockEntity> GRINDSTONE_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE,
		NoUiMod.id("grindstone"),
		new BlockEntityType<>(GrindstoneBlockEntity::new, Set.of(Blocks.GRINDSTONE))
	);

	/** Vanilla stonecutters get one of these to hold the stack on the blade. */
	public static final BlockEntityType<StonecutterBlockEntity> STONECUTTER_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE,
		NoUiMod.id("stonecutter"),
		new BlockEntityType<>(StonecutterBlockEntity::new, Set.of(Blocks.STONECUTTER))
	);

	/** Vanilla cartography tables get one of these to hold the map laid on top. */
	public static final BlockEntityType<CartographyTableBlockEntity> CARTOGRAPHY_TABLE_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE,
		NoUiMod.id("cartography_table"),
		new BlockEntityType<>(CartographyTableBlockEntity::new, Set.of(Blocks.CARTOGRAPHY_TABLE))
	);

	/** Vanilla looms get one of these to hold the banner laid on top. */
	public static final BlockEntityType<LoomBlockEntity> LOOM_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE,
		NoUiMod.id("loom"),
		new BlockEntityType<>(LoomBlockEntity::new, Set.of(Blocks.LOOM))
	);

	/** The fletching table (which vanilla now creates as our own class) holds arrows. */
	public static final BlockEntityType<FletchingTableBlockEntity> FLETCHING_TABLE_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE,
		NoUiMod.id("fletching_table"),
		new BlockEntityType<>(FletchingTableBlockEntity::new, Set.of(Blocks.FLETCHING_TABLE))
	);

	/** One block entity type for all three: they only differ in their block's {@link FurnaceStationBlock.Kind}. */
	public static final BlockEntityType<FurnaceStationBlockEntity> FURNACE_STATION_ENTITY = Registry.register(
		BuiltInRegistries.BLOCK_ENTITY_TYPE,
		NoUiMod.id("furnace_station"),
		new BlockEntityType<>(FurnaceStationBlockEntity::new, Set.of(FURNACE_STATION, BLAST_FURNACE_STATION, SMOKER_STATION))
	);

	/** Same feel as the vanilla furnace, blast furnace and smoker: stone, needs a pickaxe, glows while burning. */
	private static FurnaceStationBlock registerFurnaceStation(final String name, final FurnaceStationBlock.Kind kind) {
		ResourceKey<net.minecraft.world.level.block.Block> key = ResourceKey.create(Registries.BLOCK, NoUiMod.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, new FurnaceStationBlock(kind, BlockBehaviour.Properties.of()
			.setId(key)
			.mapColor(MapColor.STONE)
			.instrument(NoteBlockInstrument.BASEDRUM)
			.requiresCorrectToolForDrops()
			.strength(3.5F)
			.lightLevel((BlockState state) -> state.getValue(FurnaceStationBlock.LIT) ? 13 : 0)));
	}

	private static Item registerBlockItem(final String name, final net.minecraft.world.level.block.Block block) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, NoUiMod.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, new BlockItem(block, new Item.Properties().setId(key).useBlockDescriptionPrefix()));
	}

	private ModBlocks() {
	}

	/** Called from the mod initializer; touching the class runs the registrations above. */
	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
			.register(output -> {
				output.insertAfter(Items.CRAFTING_TABLE, CRAFTING_STATION_ITEM);
				output.insertAfter(Items.FURNACE, FURNACE_STATION_ITEM);
				output.insertAfter(Items.BLAST_FURNACE, BLAST_FURNACE_STATION_ITEM);
				output.insertAfter(Items.SMOKER, SMOKER_STATION_ITEM);
				output.insertAfter(Items.SMITHING_TABLE, SMITHING_STATION_ITEM);
			});
	}
}

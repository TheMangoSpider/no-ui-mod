package com.matheus.nouimod.registry;

import com.matheus.nouimod.NoUiMod;
import com.matheus.nouimod.block.CraftingStationBlock;
import com.matheus.nouimod.block.entity.CraftingStationBlockEntity;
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
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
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

	private ModBlocks() {
	}

	/** Called from the mod initializer; touching the class runs the registrations above. */
	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS)
			.register(output -> output.insertAfter(Items.CRAFTING_TABLE, CRAFTING_STATION_ITEM));
	}
}

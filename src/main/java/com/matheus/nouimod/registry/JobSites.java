package com.matheus.nouimod.registry;

import com.matheus.nouimod.mixin.PoiTypesInvoker;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.Block;

/**
 * Makes our stations villager job sites, like the vanilla blocks whose recipes now make them:
 * blast furnace station for armorers, smoker station for butchers, smithing station for
 * toolsmiths. (The crafting station and furnace station replace blocks that aren't job sites.)
 */
public final class JobSites {
	private JobSites() {
	}

	/** Called once our blocks are registered. */
	public static void init() {
		add(PoiTypes.ARMORER, ModBlocks.BLAST_FURNACE_STATION);
		add(PoiTypes.BUTCHER, ModBlocks.SMOKER_STATION);
		add(PoiTypes.TOOLSMITH, ModBlocks.SMITHING_STATION);
	}

	/** Every state of the block (every direction, lit or not) counts as this job site. */
	private static void add(final ResourceKey<PoiType> type, final Block block) {
		PoiTypesInvoker.nouimod$registerBlockStates(
			BuiltInRegistries.POINT_OF_INTEREST_TYPE.getOrThrow(type), Set.copyOf(block.getStateDefinition().getPossibleStates())
		);
	}
}

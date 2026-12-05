package com.matheus.nouimod.client;

import com.matheus.nouimod.client.render.AnvilRenderer;
import com.matheus.nouimod.client.render.BeaconPowersRenderer;
import com.matheus.nouimod.client.render.BrewingStandRenderer;
import com.matheus.nouimod.client.render.CartographyTableRenderer;
import com.matheus.nouimod.client.render.CrafterItemsRenderer;
import com.matheus.nouimod.client.render.CraftingStationRenderer;
import com.matheus.nouimod.client.render.EnchantingTableRenderer;
import com.matheus.nouimod.client.render.FurnaceStationRenderer;
import com.matheus.nouimod.client.render.FletchingTableRenderer;
import com.matheus.nouimod.client.render.GrindstoneRenderer;
import com.matheus.nouimod.client.render.LoomRenderer;
import com.matheus.nouimod.client.render.SmithingStationRenderer;
import com.matheus.nouimod.client.render.StonecutterRenderer;
import com.matheus.nouimod.registry.ModBlocks;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.world.level.block.entity.BlockEntityTypes;

public class NoUiModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// Draws the grid items and the result hologram on every crafting station.
		BlockEntityRenderers.register(ModBlocks.CRAFTING_STATION_ENTITY, CraftingStationRenderer::new);
		// Draws the input, fuel and result on the front of every furnace station.
		BlockEntityRenderers.register(ModBlocks.FURNACE_STATION_ENTITY, FurnaceStationRenderer::new);
		// Draws the 3 items and the result hologram on every smithing station.
		BlockEntityRenderers.register(ModBlocks.SMITHING_STATION_ENTITY, SmithingStationRenderer::new);
		// Anvils' items and their readout (cost, durability, enchantments, name).
		BlockEntityRenderers.register(ModBlocks.ANVIL_ENTITY, AnvilRenderer::new);
		// Grindstones' items, on whichever part faces you.
		BlockEntityRenderers.register(ModBlocks.GRINDSTONE_ENTITY, GrindstoneRenderer::new);
		// Stonecutters' stack on the blade and the arc of results to pick from.
		BlockEntityRenderers.register(ModBlocks.STONECUTTER_ENTITY, StonecutterRenderer::new);
		// Enchanting tables: vanilla's book, plus the item on it, the lapis and the offers readout.
		BlockEntityRenderers.register(BlockEntityTypes.ENCHANTING_TABLE, EnchantingTableRenderer::new);
		// Cartography tables: the map laid out on top.
		BlockEntityRenderers.register(ModBlocks.CARTOGRAPHY_TABLE_ENTITY, CartographyTableRenderer::new);
		// Beacons: vanilla's beam, plus the payment on the side and the powers readout.
		BlockEntityRenderers.register(BlockEntityTypes.BEACON, BeaconPowersRenderer::new);
		// Brewing stands: fuel on the rod, stored blaze powder, the floating ingredient. (Vanilla has no renderer.)
		BlockEntityRenderers.register(BlockEntityTypes.BREWING_STAND, BrewingStandRenderer::new);
		// Looms: the banner on top, and pattern previews to pick from while holding a dye.
		BlockEntityRenderers.register(ModBlocks.LOOM_ENTITY, LoomRenderer::new);
		// Fletching tables: the arrows on top and how many.
		BlockEntityRenderers.register(ModBlocks.FLETCHING_TABLE_ENTITY, FletchingTableRenderer::new);
		// Crafters' grids, locked cells and result holograms. (Vanilla has no renderer for crafters.)
		BlockEntityRenderers.register(BlockEntityTypes.CRAFTER, CrafterItemsRenderer::new);
	}
}

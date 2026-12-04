package com.matheus.nouimod.client;

import com.matheus.nouimod.client.render.BarrelItemsRenderer;
import com.matheus.nouimod.client.render.ChestItemsRenderer;
import com.matheus.nouimod.client.render.CraftingStationRenderer;
import com.matheus.nouimod.client.render.FurnaceStationRenderer;
import com.matheus.nouimod.client.render.HopperItemsRenderer;
import com.matheus.nouimod.client.render.ShulkerItemsRenderer;
import com.matheus.nouimod.registry.ModBlocks;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;

public class NoUiModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// Draws the grid items and the result hologram on every crafting station.
		BlockEntityRenderers.register(ModBlocks.CRAFTING_STATION_ENTITY, CraftingStationRenderer::new);
		// Draws the input, fuel and result on the front of every furnace station.
		BlockEntityRenderers.register(ModBlocks.FURNACE_STATION_ENTITY, FurnaceStationRenderer::new);
		// Vanilla's chest renderer plus the items standing inside open chests. Replaces vanilla's
		// own registration for these types (copper chests use the normal chest type).
		BlockEntityRenderers.<ChestBlockEntity, net.minecraft.client.renderer.blockentity.state.ChestRenderState>register(BlockEntityTypes.CHEST, ChestItemsRenderer::new);
		BlockEntityRenderers.<ChestBlockEntity, net.minecraft.client.renderer.blockentity.state.ChestRenderState>register(BlockEntityTypes.TRAPPED_CHEST, ChestItemsRenderer::new);
		BlockEntityRenderers.<EnderChestBlockEntity, net.minecraft.client.renderer.blockentity.state.ChestRenderState>register(BlockEntityTypes.ENDER_CHEST, ChestItemsRenderer::new);
		// Vanilla's shulker box renderer plus the items standing inside open ones.
		BlockEntityRenderers.register(BlockEntityTypes.SHULKER_BOX, ShulkerItemsRenderer::new);
		// Hoppers' items, on whichever part of the bowl faces you. (Vanilla has no renderer for hoppers.)
		BlockEntityRenderers.register(BlockEntityTypes.HOPPER, HopperItemsRenderer::new);
		// Open barrels' items, standing out of the open end. (Vanilla has no renderer for barrels.)
		BlockEntityRenderers.register(BlockEntityTypes.BARREL, BarrelItemsRenderer::new);
		// Your own ender chest items, sent by the server, for drawing inside open ender chests.
		ClientEnderChest.init();
	}
}

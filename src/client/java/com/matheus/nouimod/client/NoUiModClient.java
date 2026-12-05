package com.matheus.nouimod.client;

import com.matheus.nouimod.chest.DispenserLayout;
import com.matheus.nouimod.chest.HopperLayout;
import com.matheus.nouimod.client.render.BarrelItemsRenderer;
import com.matheus.nouimod.client.render.ChestItemsRenderer;
import com.matheus.nouimod.client.render.CraftingStationRenderer;
import com.matheus.nouimod.client.render.FurnaceStationRenderer;
import com.matheus.nouimod.client.render.SpotItemsRenderer;
import com.matheus.nouimod.client.vehicle.ClientVehicleChests;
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
		// Hoppers', dispensers' and droppers' items, on whichever face points toward you.
		// (Vanilla has no renderer for these.)
		BlockEntityRenderers.register(BlockEntityTypes.HOPPER, context -> new SpotItemsRenderer<>(context, HopperLayout::spots));
		BlockEntityRenderers.register(BlockEntityTypes.DISPENSER, context -> new SpotItemsRenderer<>(context, DispenserLayout::spots));
		BlockEntityRenderers.register(BlockEntityTypes.DROPPER, context -> new SpotItemsRenderer<>(context, DispenserLayout::spots));
		// Open barrels' items, standing out of the open end. (Vanilla has no renderer for barrels.)
		BlockEntityRenderers.register(BlockEntityTypes.BARREL, BarrelItemsRenderer::new);
		// Your own ender chest items, sent by the server, for drawing inside open ender chests.
		ClientEnderChest.init();
		// Open chest boats' and chest minecarts' items, sent by the server, for drawing.
		ClientVehicleChests.init();
		// Hold right-click and sweep across items to grab each one.
		SlideToTake.init();
	}
}

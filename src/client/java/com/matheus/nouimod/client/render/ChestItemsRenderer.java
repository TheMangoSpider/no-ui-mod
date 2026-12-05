package com.matheus.nouimod.client.render;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.chest.NoUiChest;
import com.matheus.nouimod.client.ClientEnderChest;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.ChestRenderer;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Vanilla's chest renderer, plus the items standing inside while the lid is open (see
 * {@link StandingItems}). Replaces vanilla's renderer for normal, trapped, copper and ender
 * chests. An ender chest shows your own ender chest items.
 */
public class ChestItemsRenderer<T extends BlockEntity & LidBlockEntity> extends ChestRenderer<T> {
	private final ItemModelResolver itemModelResolver;
	private final Font font;

	public ChestItemsRenderer(final BlockEntityRendererProvider.Context context) {
		super(context);
		this.itemModelResolver = context.itemModelResolver();
		this.font = context.font();
	}

	@Override
	public ChestRenderState createRenderState() {
		return new ChestItemsRenderState();
	}

	@Override
	public void extractRenderState(
		final T chest, final ChestRenderState vanillaState, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		super.extractRenderState(chest, vanillaState, partialTicks, cameraPosition, breakProgress);
		ChestItemsRenderState state = (ChestItemsRenderState) vanillaState;
		Container items = contentsOf(chest);
		Level level = chest.getLevel();
		// Shown while the lid is at least partly open (including while it swings shut).
		Machine machine = chest instanceof EnderChestBlockEntity ? Machine.ENDER_CHEST : Machine.CHEST;
		boolean open = items != null && level != null && state.open > 0.0F && NoUiConfig.on(machine);
		if (!open) {
			state.standing.show = false;
			return;
		}
		// Only aim at items while it's really open, not while it's closing.
		boolean clickedOpen = chest instanceof NoUiChest lid && lid.nouimod$isLidOpen();
		state.standing.extract(
			chest, true, items, clickedOpen ? half -> contentsOf(level.getBlockEntity(half)) : half -> null, this.itemModelResolver, partialTicks
		);
	}

	/** Where a chest's items are: in the chest itself, or for an ender chest, this player's own. */
	private static @Nullable Container contentsOf(final @Nullable BlockEntity blockEntity) {
		if (blockEntity instanceof ChestBlockEntity chest) {
			return chest;
		}
		return blockEntity instanceof EnderChestBlockEntity ? ClientEnderChest.ITEMS : null;
	}

	@Override
	public void submit(final ChestRenderState vanillaState, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		super.submit(vanillaState, poseStack, collector, camera);
		((ChestItemsRenderState) vanillaState).standing.submit(poseStack, collector, this.font, vanillaState.lightCoords);
	}
}

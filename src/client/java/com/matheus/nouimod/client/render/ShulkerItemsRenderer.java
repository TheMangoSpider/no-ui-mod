package com.matheus.nouimod.client.render;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.matheus.nouimod.chest.NoUiChest;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.ShulkerBoxRenderer;
import net.minecraft.client.renderer.blockentity.state.ShulkerBoxRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Vanilla's shulker box renderer, plus the items standing on the base while the lid is up
 * (see {@link StandingItems}).
 */
public class ShulkerItemsRenderer extends ShulkerBoxRenderer {
	public static class State extends ShulkerBoxRenderState {
		public final StandingItems standing = new StandingItems();
		/** Light where the items are: in the gap under the lid, which for a closed box is inside it. */
		public int itemLight;
	}

	private final ItemModelResolver itemModelResolver;
	private final Font font;

	public ShulkerItemsRenderer(final BlockEntityRendererProvider.Context context) {
		super(context);
		this.itemModelResolver = context.itemModelResolver();
		this.font = context.font();
	}

	@Override
	public ShulkerBoxRenderState createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(
		final ShulkerBoxBlockEntity shulker, final ShulkerBoxRenderState vanillaState, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		super.extractRenderState(shulker, vanillaState, partialTicks, cameraPosition, breakProgress);
		State state = (State) vanillaState;
		Level level = shulker.getLevel();
		// Shown while the lid is at least partly up (including while it comes down).
		if (level == null || state.progress <= 0.0F || !NoUiConfig.on(Machine.SHULKER_BOX)) {
			state.standing.show = false;
			return;
		}
		state.itemLight = LightCoordsUtil.getLightCoords(level, shulker.getBlockPos().relative(shulker.getBlockState().getValue(ShulkerBoxBlock.FACING)));
		// Only aim at items while it's really open, not while it's closing.
		boolean clickedOpen = shulker instanceof NoUiChest lid && lid.nouimod$isLidOpen();
		state.standing.extract(
			shulker, true, shulker,
			clickedOpen ? half -> level.getBlockEntity(half) instanceof ShulkerBoxBlockEntity other ? other : null : half -> null,
			this.itemModelResolver, partialTicks
		);
	}

	@Override
	public void submit(final ShulkerBoxRenderState vanillaState, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		super.submit(vanillaState, poseStack, collector, camera);
		State state = (State) vanillaState;
		state.standing.submit(poseStack, collector, this.font, state.itemLight);
	}
}

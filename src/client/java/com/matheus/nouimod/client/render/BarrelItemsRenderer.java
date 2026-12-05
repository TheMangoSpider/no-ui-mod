package com.matheus.nouimod.client.render;

import com.matheus.nouimod.config.Machine;
import com.matheus.nouimod.config.NoUiConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Draws an open barrel's items standing out of its open end, facing you (see {@link StandingItems}).
 * Vanilla draws the barrel itself as a normal block; this only adds the items.
 */
public class BarrelItemsRenderer implements BlockEntityRenderer<BarrelBlockEntity, BarrelItemsRenderer.State> {
	public static class State extends BlockEntityRenderState {
		public final StandingItems standing = new StandingItems();
	}

	private final ItemModelResolver itemModelResolver;
	private final Font font;

	public BarrelItemsRenderer(final BlockEntityRendererProvider.Context context) {
		this.itemModelResolver = context.itemModelResolver();
		this.font = context.font();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(
		final BarrelBlockEntity barrel, final State state, final float partialTicks, final Vec3 cameraPosition,
		final ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress
	) {
		BlockEntityRenderer.super.extractRenderState(barrel, state, partialTicks, cameraPosition, breakProgress);
		Level level = barrel.getLevel();
		boolean open = level != null && barrel.getBlockState().getValue(BarrelBlock.OPEN) && NoUiConfig.on(Machine.BARREL);
		if (!open) {
			state.standing.show = false;
			return;
		}
		// The barrel is solid, so the light inside it is zero; use the light where the items are.
		state.lightCoords = LightCoordsUtil.getLightCoords(level, barrel.getBlockPos().relative(barrel.getBlockState().getValue(BarrelBlock.FACING)));
		state.standing.extract(
			barrel, true, barrel, half -> level.getBlockEntity(half) instanceof BarrelBlockEntity other ? other : null, this.itemModelResolver, partialTicks
		);
	}

	@Override
	public void submit(final State state, final PoseStack poseStack, final SubmitNodeCollector collector, final CameraRenderState camera) {
		state.standing.submit(poseStack, collector, this.font, state.lightCoords);
	}
}
